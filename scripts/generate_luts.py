#!/usr/bin/env python3
"""Generate 8 color-science 33x33x33 3D LUT .cube files into app/src/main/assets/luts/.

Requires only numpy. Usage:
    python3 scripts/generate_luts.py
    python3 scripts/generate_luts.py --verify
"""

import argparse
from pathlib import Path
import sys
import numpy as np

LUT_SIZE = 33
EXPECTED_LINES = LUT_SIZE ** 3  # 35937
OUT_DIR = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "luts"


def build_identity_grid(size: int = LUT_SIZE) -> np.ndarray:
    """Return shape (size^3, 3) float64 grid with R varying fastest, then G, then B."""
    axis = np.linspace(0.0, 1.0, size, dtype=np.float64)
    # meshgrid indexing='ij' on (B, G, R) ensures R varies fastest when flattened in C order.
    b, g, r = np.meshgrid(axis, axis, axis, indexing="ij")
    return np.stack([r.ravel(), g.ravel(), b.ravel()], axis=-1)


def luma(rgb: np.ndarray) -> np.ndarray:
    return (0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2])[..., None]


def srgb_to_linear(c: np.ndarray) -> np.ndarray:
    return np.where(c <= 0.04045, c / 12.92, np.power(np.clip((c + 0.055) / 1.055, 0.0, 1.5), 2.4))


def linear_to_srgb(c: np.ndarray) -> np.ndarray:
    c = np.clip(c, 0.0, 1.0)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1.0 / 2.4) - 0.055)


def filmic_s_curve(x: np.ndarray, strength: float = 0.25, toe: float = 0.0, shoulder: float = 0.0) -> np.ndarray:
    """Smooth Hermite/rational filmic S-curve preserving black detail and rolling off highlights."""
    x = np.clip(x, 0.0, 1.0)
    smooth = x * x * (3.0 - 2.0 * x)
    y = x * (1.0 - strength) + smooth * strength
    if toe > 0.0:
        y = y + toe * np.power(1.0 - x, 2.2) * (1.0 - x * 0.5) * 0.14
    if shoulder > 0.0:
        hi = np.clip((x - 0.65) / 0.35, 0.0, 1.0)
        y = y - shoulder * (hi * hi) * 0.08
    return np.clip(y, 0.0, 1.0)


def apply_lift_gamma_gain(rgb: np.ndarray, lift: tuple, gamma: tuple, gain: tuple) -> np.ndarray:
    l_arr = np.array(lift, dtype=np.float64)
    g_arr = np.array(gamma, dtype=np.float64)
    gn_arr = np.array(gain, dtype=np.float64)
    # ASC-CDL-inspired smooth Lift/Gain/Gamma transform
    out = rgb * gn_arr + l_arr * (1.0 - rgb)
    out = np.clip(out, 0.0, 1.0)
    return np.power(out, 1.0 / np.clip(g_arr, 0.2, 5.0))


def apply_saturation(rgb: np.ndarray, amount: float) -> np.ndarray:
    y = luma(rgb)
    return np.clip(y + (rgb - y) * amount, 0.0, 1.0)


def apply_matrix_3x3(rgb: np.ndarray, mat: np.ndarray) -> np.ndarray:
    return np.clip(rgb @ mat.T, 0.0, 1.0)


def rgb_to_hue_sat(rgb: np.ndarray):
    cmax = np.max(rgb, axis=-1)
    cmin = np.min(rgb, axis=-1)
    delta = cmax - cmin
    safe_delta = np.where(delta > 1e-6, delta, 1.0)
    hue = np.zeros_like(cmax)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    mask_r = (cmax == r) & (delta > 1e-6)
    mask_g = (cmax == g) & (delta > 1e-6)
    mask_b = (cmax == b) & (delta > 1e-6)
    hue[mask_r] = ((g[mask_r] - b[mask_r]) / safe_delta[mask_r]) % 6.0
    hue[mask_g] = ((b[mask_g] - r[mask_g]) / safe_delta[mask_g]) + 2.0
    hue[mask_b] = ((r[mask_b] - g[mask_b]) / safe_delta[mask_b]) + 4.0
    hue *= 60.0
    sat = np.where(cmax > 1e-6, delta / np.maximum(cmax, 1e-6), 0.0)
    return hue, sat, cmax


def skin_protection_mask(rgb: np.ndarray) -> np.ndarray:
    """Smooth mask (0..1) isolating natural human skin hues (12°..46°) to guard against color casts."""
    hue, sat, val = rgb_to_hue_sat(rgb)
    # Angular distance from warm skin center (28 degrees)
    dist = np.abs(((hue - 28.0 + 180.0) % 360.0) - 180.0)
    hue_w = np.clip(1.0 - (dist - 10.0) / 18.0, 0.0, 1.0)
    sat_w = np.clip((sat - 0.12) / 0.14, 0.0, 1.0) * np.clip((0.72 - sat) / 0.25, 0.0, 1.0)
    val_w = np.clip((val - 0.18) / 0.15, 0.0, 1.0) * np.clip((0.98 - val) / 0.12, 0.0, 1.0)
    return (hue_w * sat_w * val_w)[..., None]


def split_tone(rgb: np.ndarray, shadow_rgb: tuple, hi_rgb: tuple, balance: float = 0.0) -> np.ndarray:
    y = np.clip(luma(rgb) + balance * 0.15, 0.0, 1.0)
    sw = np.power(1.0 - y, 2.0)
    hw = np.power(y, 1.8)
    s_arr = np.array(shadow_rgb, dtype=np.float64)
    h_arr = np.array(hi_rgb, dtype=np.float64)
    return np.clip(rgb + sw * s_arr + hw * h_arr, 0.0, 1.0)


def soft_clip(rgb: np.ndarray, knee: float = 0.84) -> np.ndarray:
    over = np.maximum(rgb - knee, 0.0)
    span = max(1.0 - knee, 1e-4)
    compressed = knee + span * (1.0 - np.exp(-over / span))
    return np.clip(np.where(rgb > knee, compressed, rgb), 0.0, 1.0)


def transform_rec709_clean(rgb: np.ndarray) -> np.ndarray:
    out = filmic_s_curve(rgb, strength=0.18, toe=0.05, shoulder=0.22)
    out = apply_saturation(out, 1.05)
    return soft_clip(out, knee=0.86)


def transform_arri_logc_look(rgb: np.ndarray) -> np.ndarray:
    lin = srgb_to_linear(rgb)
    # Gently lift shadows and compress highlight roll-off mimicking ARRI LogC -> 709 K1S1 character
    lin = lin * 0.94 + 0.008
    out = linear_to_srgb(lin)
    out = filmic_s_curve(out, strength=0.34, toe=0.16, shoulder=0.45)
    mat = np.array([
        [0.98, 0.03, -0.01],
        [-0.01, 1.00, 0.01],
        [0.01, 0.03, 0.96],
    ])
    skin = skin_protection_mask(rgb)
    graded = apply_matrix_3x3(out, mat)
    graded = apply_lift_gamma_gain(graded, (0.010, 0.012, 0.016), (1.01, 1.00, 0.99), (1.00, 0.99, 0.97))
    graded = apply_saturation(graded, 0.95)
    return soft_clip(graded * (1.0 - skin * 0.45) + out * (skin * 0.45), knee=0.82)


def transform_kodak_2383_print(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    out = filmic_s_curve(rgb, strength=0.44, toe=0.10, shoulder=0.40)
    # Characteristic warm cream highlights and cool cyan-teal shadows of 2383 print stock
    mat = np.array([
        [1.04, -0.02, -0.02],
        [-0.01, 0.99, 0.02],
        [0.00, 0.05, 0.95],
    ])
    out = apply_matrix_3x3(out, mat)
    toned = split_tone(out, shadow_rgb=(-0.018, 0.008, 0.026), hi_rgb=(0.030, 0.012, -0.028))
    toned = apply_saturation(toned, 1.06)
    blended = toned * (1.0 - skin * 0.35) + apply_lift_gamma_gain(out, (0.005, 0.005, 0.005), (1.02, 1.00, 0.98), (1.01, 1.00, 0.98)) * (skin * 0.35)
    return soft_clip(blended, knee=0.82)


def transform_fuji_eterna_cinema(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    out = filmic_s_curve(rgb, strength=0.18, toe=0.28, shoulder=0.52)
    mat = np.array([
        [0.95, 0.04, 0.01],
        [0.01, 0.99, 0.00],
        [0.02, 0.05, 0.93],
    ])
    graded = apply_matrix_3x3(out, mat)
    graded = split_tone(graded, shadow_rgb=(-0.010, 0.010, 0.016), hi_rgb=(0.016, 0.008, -0.010))
    graded = apply_saturation(graded, 0.86)
    protected = graded * (1.0 - skin * 0.50) + out * (skin * 0.50)
    return soft_clip(protected, knee=0.80)


def transform_teal_orange_pro(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    out = filmic_s_curve(rgb, strength=0.38, toe=0.08, shoulder=0.34)
    # Controlled cinematic complementary split keeping skin natural warm amber
    toned = split_tone(out, shadow_rgb=(-0.036, 0.014, 0.042), hi_rgb=(0.038, 0.012, -0.034))
    toned = apply_saturation(toned, 1.08)
    skin_safe = apply_lift_gamma_gain(out, (0.005, 0.005, 0.005), (1.02, 1.00, 0.98), (1.02, 1.00, 0.96))
    return soft_clip(toned * (1.0 - skin * 0.55) + skin_safe * (skin * 0.55), knee=0.83)


def transform_bleach_bypass(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    y = luma(rgb)
    desat = y * 0.56 + rgb * 0.44
    out = filmic_s_curve(desat, strength=0.62, toe=0.04, shoulder=0.28)
    out = apply_lift_gamma_gain(out, (-0.010, -0.008, -0.002), (0.96, 0.97, 0.98), (1.04, 1.03, 1.02))
    out = out * (1.0 - skin * 0.28) + desat * (skin * 0.28)
    return soft_clip(out, knee=0.84)


def transform_tokyo_night_mood(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    out = filmic_s_curve(rgb, strength=0.34, toe=0.14, shoulder=0.58)
    mat = np.array([
        [0.98, 0.00, 0.02],
        [0.01, 0.96, 0.03],
        [0.04, 0.02, 0.94],
    ])
    graded = apply_matrix_3x3(out, mat)
    # Cool indigo/cyan shadows with tamed warm neon highlights
    graded = split_tone(graded, shadow_rgb=(-0.020, 0.004, 0.048), hi_rgb=(0.018, -0.006, 0.016), balance=0.1)
    graded = apply_saturation(graded, 1.05)
    return soft_clip(graded * (1.0 - skin * 0.45) + out * (skin * 0.45), knee=0.78)


def transform_vintage_16mm_warm(rgb: np.ndarray) -> np.ndarray:
    skin = skin_protection_mask(rgb)
    out = filmic_s_curve(rgb, strength=0.26, toe=0.36, shoulder=0.48)
    graded = apply_lift_gamma_gain(out, (0.024, 0.018, 0.008), (1.03, 1.00, 0.94), (1.02, 0.99, 0.93))
    graded = split_tone(graded, shadow_rgb=(0.006, 0.010, -0.004), hi_rgb=(0.032, 0.016, -0.026))
    graded = apply_saturation(graded, 0.91)
    return soft_clip(graded * (1.0 - skin * 0.35) + out * (skin * 0.35), knee=0.81)


LUTS = [
    ("Rec709_Clean.cube", "Rec709 Clean", transform_rec709_clean),
    ("ARRI_LogC_Look.cube", "ARRI LogC Look", transform_arri_logc_look),
    ("Kodak_2383_Print.cube", "Kodak 2383 Print", transform_kodak_2383_print),
    ("Fuji_Eterna_Cinema.cube", "Fuji Eterna Cinema", transform_fuji_eterna_cinema),
    ("Teal_Orange_Pro.cube", "Teal Orange Pro", transform_teal_orange_pro),
    ("Bleach_Bypass.cube", "Bleach Bypass", transform_bleach_bypass),
    ("Tokyo_Night_Mood.cube", "Tokyo Night Mood", transform_tokyo_night_mood),
    ("Vintage_16mm_Warm.cube", "Vintage 16mm Warm", transform_vintage_16mm_warm),
]


def write_cube_file(path: Path, title: str, data: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    header = [
        f'TITLE "{title}"',
        f"LUT_3D_SIZE {LUT_SIZE}",
        "DOMAIN_MIN 0.0 0.0 0.0",
        "DOMAIN_MAX 1.0 1.0 1.0",
    ]
    clipped = np.clip(data, 0.0, 1.0)
    with path.open("w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(header) + "\n")
        for r, g, b in clipped:
            f.write(f"{r:.6f} {g:.6f} {b:.6f}\n")


def trilinear_sample(grid_3d: np.ndarray, rgb: tuple) -> np.ndarray:
    r, g, b = np.clip(rgb, 0.0, 1.0) * (LUT_SIZE - 1)
    r0, g0, b0 = int(np.floor(r)), int(np.floor(g)), int(np.floor(b))
    r1, g1, b1 = min(r0 + 1, LUT_SIZE - 1), min(g0 + 1, LUT_SIZE - 1), min(b0 + 1, LUT_SIZE - 1)
    fr, fg, fb = r - r0, g - g0, b - b0

    c000 = grid_3d[b0, g0, r0]
    c001 = grid_3d[b0, g0, r1]
    c010 = grid_3d[b0, g1, r0]
    c011 = grid_3d[b0, g1, r1]
    c100 = grid_3d[b1, g0, r0]
    c101 = grid_3d[b1, g0, r1]
    c110 = grid_3d[b1, g1, r0]
    c111 = grid_3d[b1, g1, r1]

    c00 = c000 * (1 - fr) + c001 * fr
    c01 = c010 * (1 - fr) + c011 * fr
    c10 = c100 * (1 - fr) + c101 * fr
    c11 = c110 * (1 - fr) + c111 * fr
    c0 = c00 * (1 - fg) + c01 * fg
    c1 = c10 * (1 - fg) + c11 * fg
    return c0 * (1 - fb) + c1 * fb


def verify_cube_file(path: Path) -> bool:
    if not path.exists():
        print(f"[FAIL] Missing file: {path}")
        return False
    rows = []
    size_seen = None
    with path.open("r", encoding="utf-8") as f:
        for line in f:
            s = line.strip()
            if not s or s.startswith("#") or s.startswith("TITLE") or s.startswith("DOMAIN_"):
                continue
            if s.startswith("LUT_3D_SIZE"):
                size_seen = int(s.split()[1])
                continue
            parts = s.split()
            if len(parts) != 3:
                print(f"[FAIL] Invalid row in {path.name}: {s}")
                return False
            rows.append([float(parts[0]), float(parts[1]), float(parts[2])])

    if size_seen != LUT_SIZE or len(rows) != EXPECTED_LINES:
        print(f"[FAIL] {path.name}: size={size_seen}, rows={len(rows)} (expected {EXPECTED_LINES})")
        return False

    arr = np.array(rows, dtype=np.float64)
    if np.any(np.isnan(arr)) or np.min(arr) < 0.0 or np.max(arr) > 1.0:
        print(f"[FAIL] {path.name}: out-of-range or NaN values")
        return False

    grid_3d = arr.reshape((LUT_SIZE, LUT_SIZE, LUT_SIZE, 3))
    samples = [
        ("black", (0.0, 0.0, 0.0)),
        ("midgray", (0.5, 0.5, 0.5)),
        ("white", (1.0, 1.0, 1.0)),
        ("skin", (0.76, 0.56, 0.44)),
    ]
    summary = ", ".join(
        f"{name}=({v[0]:.3f},{v[1]:.3f},{v[2]:.3f})"
        for name, pt in samples
        for v in [trilinear_sample(grid_3d, pt)]
    )
    print(f"[OK] {path.name} ({len(rows)} rows) | {summary}")
    return True


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--verify", action="store_true", help="Verify generated .cube files")
    args = parser.parse_args()

    identity = build_identity_grid(LUT_SIZE)
    for filename, title, fn in LUTS:
        out_path = OUT_DIR / filename
        graded = fn(identity)
        write_cube_file(out_path, title, graded)
        if not args.verify:
            print(f"[GEN] {out_path}")

    if args.verify:
        all_ok = all(verify_cube_file(OUT_DIR / filename) for filename, _, _ in LUTS)
        return 0 if all_ok else 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
