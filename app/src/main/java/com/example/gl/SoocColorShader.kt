package com.example.gl

/**
 * GLSL snippet providing SOOC Tone controls (Exposure, Contrast, Highlights, Shadows,
 * Whites, Blacks, Vibrance, Temp/Tint), Fade, Mist/Halation, Micro-contrast, soft NR,
 * and 8-channel HSL grading with safe zero-division guards.
 */
object SoocColorShader {

    const val UNIFORMS_GLSL = """
        uniform float uSoocEnabled;
        uniform float uSoocExposure;
        uniform float uSoocContrast;
        uniform float uSoocHighlights;
        uniform float uSoocShadows;
        uniform float uSoocWhites;
        uniform float uSoocBlacks;
        uniform float uSoocVibrance;
        uniform float uSoocTemp;
        uniform float uSoocTint;
        uniform float uSoocFade;
        uniform float uSoocMist;
        uniform float uSoocMicroContrast;
        uniform float uSoocNoiseReduction;
        uniform float uHslHue[8];
        uniform float uHslSat[8];
        uniform float uHslLum[8];
    """

    const val FUNCTIONS_GLSL = """
        vec3 rgb2hslSafe(vec3 c) {
            float cmax = max(c.r, max(c.g, c.b));
            float cmin = min(c.r, min(c.g, c.b));
            float delta = cmax - cmin;
            float l = 0.5 * (cmax + cmin);
            float h = 0.0;
            float s = 0.0;
            if (delta > 0.0005) {
                float denom = max(1.0 - abs(2.0 * l - 1.0), 0.0005);
                s = clamp(delta / denom, 0.0, 1.0);
                if (cmax == c.r) {
                    h = mod((c.g - c.b) / delta, 6.0);
                } else if (cmax == c.g) {
                    h = (c.b - c.r) / delta + 2.0;
                } else {
                    h = (c.r - c.g) / delta + 4.0;
                }
                h = h * 60.0;
                if (h < 0.0) h += 360.0;
            }
            return vec3(h, s, l);
        }

        float hue2rgbSafe(float p, float q, float t) {
            float tt = t;
            if (tt < 0.0) tt += 1.0;
            if (tt > 1.0) tt -= 1.0;
            if (tt < 1.0 / 6.0) return p + (q - p) * 6.0 * tt;
            if (tt < 0.5) return q;
            if (tt < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - tt) * 6.0;
            return p;
        }

        vec3 hsl2rgbSafe(vec3 hsl) {
            float h = mod(hsl.x, 360.0) / 360.0;
            float s = clamp(hsl.y, 0.0, 1.0);
            float l = clamp(hsl.z, 0.0, 1.0);
            if (s < 0.0005) return vec3(l);
            float q = (l < 0.5) ? l * (1.0 + s) : (l + s - l * s);
            float p = 2.0 * l - q;
            return clamp(vec3(
                hue2rgbSafe(p, q, h + 1.0 / 3.0),
                hue2rgbSafe(p, q, h),
                hue2rgbSafe(p, q, h - 1.0 / 3.0)
            ), 0.0, 1.0);
        }

        float hueWeight(float h, float center, float width) {
            float d = abs(h - center);
            d = min(d, 360.0 - d);
            return clamp(1.0 - d / max(width, 1.0), 0.0, 1.0);
        }

        vec3 applyHsl8(vec3 c) {
            vec3 hsl = rgb2hslSafe(c);
            if (hsl.y < 0.02) return c;
            float h = hsl.x;
            float dh = 0.0;
            float ds = 0.0;
            float dl = 0.0;

            float w0 = hueWeight(h, 0.0, 34.0);
            float w1 = hueWeight(h, 30.0, 32.0);
            float w2 = hueWeight(h, 60.0, 36.0);
            float w3 = hueWeight(h, 120.0, 52.0);
            float w4 = hueWeight(h, 180.0, 40.0);
            float w5 = hueWeight(h, 225.0, 46.0);
            float w6 = hueWeight(h, 275.0, 42.0);
            float w7 = hueWeight(h, 325.0, 38.0);

            dh = w0 * uHslHue[0] + w1 * uHslHue[1] + w2 * uHslHue[2] + w3 * uHslHue[3]
               + w4 * uHslHue[4] + w5 * uHslHue[5] + w6 * uHslHue[6] + w7 * uHslHue[7];
            ds = w0 * uHslSat[0] + w1 * uHslSat[1] + w2 * uHslSat[2] + w3 * uHslSat[3]
               + w4 * uHslSat[4] + w5 * uHslSat[5] + w6 * uHslSat[6] + w7 * uHslSat[7];
            dl = w0 * uHslLum[0] + w1 * uHslLum[1] + w2 * uHslLum[2] + w3 * uHslLum[3]
               + w4 * uHslLum[4] + w5 * uHslLum[5] + w6 * uHslLum[6] + w7 * uHslLum[7];

            float wSum = w0 + w1 + w2 + w3 + w4 + w5 + w6 + w7;
            if (wSum > 0.001) {
                float norm = min(1.0, 1.0 / wSum);
                dh *= norm;
                ds *= norm;
                dl *= norm;
            }
            hsl.x = mod(hsl.x + dh * 28.0 + 360.0, 360.0);
            hsl.y = clamp(hsl.y * (1.0 + ds * 0.75), 0.0, 1.0);
            hsl.z = clamp(hsl.z + dl * 0.24 * hsl.y, 0.0, 1.0);
            return hsl2rgbSafe(hsl);
        }

        vec3 applySoocGrade(vec3 c, vec3 blurNeighbor) {
            if (uSoocEnabled < 0.5) return c;
            vec3 color = c;

            // Optional light noise reduction
            if (uSoocNoiseReduction > 0.01) {
                float diff = length(color - blurNeighbor);
                float nrMask = 1.0 - smoothstep(0.02, 0.14, diff);
                color = mix(color, blurNeighbor, nrMask * uSoocNoiseReduction * 0.55);
            }

            // Exposure (soft EV shift)
            if (abs(uSoocExposure) > 0.005) {
                color = clamp(color * pow(2.0, uSoocExposure * 1.15), 0.0, 1.0);
            }

            // White balance temp / tint
            if (abs(uSoocTemp) > 0.005 || abs(uSoocTint) > 0.005) {
                color.r += uSoocTemp * 0.075 + uSoocTint * 0.03;
                color.g -= uSoocTint * 0.045;
                color.b -= uSoocTemp * 0.075 - uSoocTint * 0.03;
                color = clamp(color, 0.0, 1.0);
            }

            // Tonal regions: blacks, shadows, highlights, whites
            float lum = lumOf(color);
            float blkMask = pow(1.0 - lum, 3.0);
            float shdMask = pow(1.0 - lum, 1.8) * (1.0 - blkMask * 0.35);
            float hltMask = pow(lum, 1.8);
            float whtMask = pow(lum, 3.2);
            color += vec3(
                uSoocBlacks * blkMask * 0.20 +
                uSoocShadows * shdMask * 0.22 +
                uSoocHighlights * hltMask * 0.20 +
                uSoocWhites * whtMask * 0.18
            );
            color = clamp(color, 0.0, 1.0);

            // Micro-contrast (local clarity)
            if (uSoocMicroContrast > 0.01) {
                color = clamp(color + (color - blurNeighbor) * (uSoocMicroContrast * 1.15), 0.0, 1.0);
            }

            // Contrast
            if (abs(uSoocContrast) > 0.005) {
                color = clamp((color - 0.5) * (1.0 + uSoocContrast * 0.55) + 0.5, 0.0, 1.0);
            }

            // Vibrance (protects skin & already saturated colors)
            if (abs(uSoocVibrance) > 0.005) {
                float avg = lumOf(color);
                float sat = max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b));
                float amt = uSoocVibrance * (1.0 - sat) * 0.85;
                color = clamp(mix(vec3(avg), color, 1.0 + amt), 0.0, 1.0);
            }

            // 8-channel HSL
            color = applyHsl8(color);

            // Mist / gentle halation bloom on bright neighbors
            if (uSoocMist > 0.01) {
                float bLum = lumOf(blurNeighbor);
                float bloom = smoothstep(0.55, 0.96, bLum);
                vec3 warmGlow = blurNeighbor * vec3(1.06, 0.99, 0.92);
                color = clamp(color + warmGlow * bloom * uSoocMist * 0.28, 0.0, 1.0);
            }

            // Fade (mat black lift)
            if (uSoocFade > 0.01) {
                float lift = uSoocFade * 0.11;
                color = mix(color, vec3(lift) + color * (1.0 - lift * 1.25), 0.85);
                color = clamp(color, 0.0, 1.0);
            }

            return color;
        }
    """
}
