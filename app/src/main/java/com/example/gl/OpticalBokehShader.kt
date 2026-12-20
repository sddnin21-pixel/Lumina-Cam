package com.example.gl

/**
 * GLSL snippet implementing optical-style disc bokeh with circular, octagonal, and
 * slight swirly kernels plus specular highlight boost driven by a grayscale depth mask.
 * Safe for OpenGL ES 2.0 devices.
 */
object OpticalBokehShader {

    const val UNIFORMS_GLSL = """
        uniform sampler2D uDepthMask;
        uniform float uBokehEnabled;
        uniform float uBokehRadius;
        uniform float uBokehShape; // 0 = circular, 1 = octagon, 2 = swirly
        uniform float uFocusDepth; // 0 = keep foreground sharp, 1 = keep background sharp
    """

    const val FUNCTIONS_GLSL = """
        vec3 applyOpticalBokeh(sampler2D srcTex, vec2 uv, vec3 baseColor, vec2 texelSize) {
            if (uBokehEnabled < 0.5 || uBokehRadius < 0.3) return baseColor;

            // Mask: 1.0 = subject (foreground), 0.0 = background
            float subj = texture2D(uDepthMask, uv).r;
            float coc = mix(1.0 - subj, subj, clamp(uFocusDepth, 0.0, 1.0));
            // Smooth transition edge so hair/shoulders blend cleanly
            float blurFactor = smoothstep(0.18, 0.88, coc);
            if (blurFactor < 0.02) return baseColor;

            float radius = uBokehRadius * blurFactor;
            vec2 stepSize = texelSize * radius;
            vec3 accum = baseColor;
            float totalW = 1.0;

            // 12-tap concentric ring approximation safe on ES 2.0 GPUs
            for (int i = 0; i < 12; i++) {
                float fi = float(i);
                float angle = fi * 0.52359877; // 30 deg
                float ringMod = 1.0;
                if (uBokehShape > 0.5 && uBokehShape < 1.5) {
                    // Octagon blade shaping
                    float sector = mod(angle, 0.78539816) - 0.39269908;
                    ringMod = 0.92 / max(cos(sector), 0.65);
                }
                vec2 dir = vec2(cos(angle), sin(angle)) * ringMod;
                if (uBokehShape >= 1.5) {
                    // Subtle Petzval swirl tangent toward frame edges
                    vec2 fromCenter = uv - vec2(0.5);
                    vec2 tangent = vec2(-fromCenter.y, fromCenter.x) * 0.65;
                    dir = normalize(dir + tangent * length(fromCenter) * 1.6);
                }

                // Inner ring
                vec2 uv1 = clamp(uv + dir * stepSize * 0.52, 0.0, 1.0);
                vec3 s1 = texture2D(srcTex, uv1).rgb;
                float l1 = lumOf(s1);
                float w1 = 1.0 + smoothstep(0.72, 0.98, l1) * 1.8;
                accum += s1 * w1;
                totalW += w1;

                // Outer ring
                vec2 uv2 = clamp(uv + dir * stepSize, 0.0, 1.0);
                vec3 s2 = texture2D(srcTex, uv2).rgb;
                float l2 = lumOf(s2);
                float w2 = 0.85 + smoothstep(0.70, 0.98, l2) * 2.2;
                accum += s2 * w2;
                totalW += w2;
            }
            return accum / max(totalW, 0.001);
        }
    """
}
