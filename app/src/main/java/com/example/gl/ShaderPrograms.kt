package com.example.gl

import android.opengl.GLES20
import android.util.Log

object ShaderPrograms {

    private const val TAG = "LuminaShaders"

    const val VERTEX_SHADER = """
        attribute vec4 aPosition;
        attribute vec4 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform vec2 uVertexScale;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = vec4(aPosition.x * uVertexScale.x, aPosition.y * uVertexScale.y, aPosition.z, aPosition.w);
            vTexCoord = (uTexMatrix * aTexCoord).xy;
        }
    """

    private const val SHARED_FRAGMENT_BODY = """
        uniform sampler2D uLutTexture;
        uniform float uLutSize;
        uniform float uLutEnabled;
        uniform float uLutIntensity;

        uniform vec2 uTexelSize;
        uniform float uContrast;
        uniform float uShadowLift;
        uniform float uHighlightRolloff;
        uniform float uSaturation;
        uniform float uSharpness;
        uniform float uVignette;
        uniform float uFilmGrain;
        uniform float uWarmTint;
        uniform float uTime;

        uniform float uPeakingEnabled;
        uniform float uPeakingSensitivity;
        uniform vec3 uPeakingColor;

        uniform float uZebraEnabled;
        uniform float uZebraThreshold;

        uniform float uFalseColorEnabled;
        uniform float uSkinToneWarmth;
        uniform float uSkinToneProtection;

        uniform float uFilterEnabled;
        uniform mat3 uFilterMatrix;
        uniform vec3 uFilterOffset;

        ${SoocColorShader.UNIFORMS_GLSL}

        float lumOf(vec3 c) {
            return dot(c, vec3(0.2126, 0.7152, 0.0722));
        }

        float hashNoise(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
        }

        ${SoocColorShader.FUNCTIONS_GLSL}

        vec3 sampleLut3D(vec3 color) {
            float size = uLutSize;
            float maxIndex = size - 1.0;
            float bSlice = clamp(color.b, 0.0, 1.0) * maxIndex;
            float b0 = floor(bSlice);
            float b1 = min(b0 + 1.0, maxIndex);
            float bFrac = bSlice - b0;

            float halfPixelX = 0.5 / (size * size);
            float halfPixelY = 0.5 / size;
            float sliceWidth = 1.0 / size;

            float u0 = b0 * sliceWidth + clamp(color.r, 0.0, 1.0) * (sliceWidth - 2.0 * halfPixelX) + halfPixelX;
            float u1 = b1 * sliceWidth + clamp(color.r, 0.0, 1.0) * (sliceWidth - 2.0 * halfPixelX) + halfPixelX;
            float v = clamp(color.g, 0.0, 1.0) * (1.0 - 2.0 * halfPixelY) + halfPixelY;

            vec3 c0 = texture2D(uLutTexture, vec2(u0, v)).rgb;
            vec3 c1 = texture2D(uLutTexture, vec2(u1, v)).rgb;
            return mix(c0, c1, bFrac);
        }

        vec3 applyColorGrade(vec3 base, vec2 uv, vec3 north, vec3 south, vec3 east, vec3 west) {
            vec3 color = base;
            vec3 blur = (north + south + east + west) * 0.25;

            // Optional ColorMatrix filter preset (matched to ImagePostProcessor step 4)
            if (uFilterEnabled > 0.5) {
                color = clamp(uFilterMatrix * color + uFilterOffset, 0.0, 1.0);
                blur = clamp(uFilterMatrix * blur + uFilterOffset, 0.0, 1.0);
            }

            // Subtle unsharp-mask sharpness (Lib Patcher + SOOC detail)
            float totalSharp = clamp(uSharpness, 0.0, 1.0);
            if (totalSharp > 0.005) {
                color = clamp(color + (color - blur) * (totalSharp * 1.4), 0.0, 1.0);
            }

            // Warm / cool tint shift
            if (abs(uWarmTint) > 0.005) {
                color.r += uWarmTint * 0.06;
                color.b -= uWarmTint * 0.06;
                color = clamp(color, 0.0, 1.0);
            }

            // Shadow Lift & Highlight Roll-off
            float l = lumOf(color);
            if (uShadowLift > 0.005) {
                float sw = pow(1.0 - l, 2.0);
                color = clamp(color + vec3(sw * uShadowLift * 0.24), 0.0, 1.0);
            }
            if (uHighlightRolloff > 0.005) {
                float hw = pow(l, 2.0);
                color = clamp(color - vec3(hw * uHighlightRolloff * 0.16), 0.0, 1.0);
            }

            // Contrast around midpoint 0.5
            if (abs(uContrast) > 0.005) {
                color = clamp((color - 0.5) * (1.0 + uContrast * 0.65) + 0.5, 0.0, 1.0);
            }

            // Saturation with optional skin-tone protection against oversaturation
            float skinMask = 0.0;
            {
                float maxC = max(color.r, max(color.g, color.b));
                float minC = min(color.r, min(color.g, color.b));
                float chroma = maxC - minC;
                float rOverG = smoothstep(-0.02, 0.14, color.r - color.g);
                float gOverB = smoothstep(-0.02, 0.14, color.g - color.b);
                float midLum = smoothstep(0.14, 0.30, l) * (1.0 - smoothstep(0.84, 0.98, l));
                skinMask = rOverG * gOverB * smoothstep(0.05, 0.18, chroma) * (1.0 - smoothstep(0.55, 0.85, chroma)) * midLum;
            }
            if (abs(uSaturation) > 0.005) {
                float nl = lumOf(color);
                float effectiveSat = uSaturation > 0.0
                    ? uSaturation * (1.0 - skinMask * clamp(uSkinToneProtection, 0.0, 1.0) * 0.72)
                    : uSaturation;
                color = clamp(mix(vec3(nl), color, 1.0 + effectiveSat * 0.85), 0.0, 1.0);
            }
            if (abs(uSkinToneWarmth) > 0.005 && skinMask > 0.01) {
                color.r = clamp(color.r + skinMask * uSkinToneWarmth * 0.06, 0.0, 1.0);
                color.g = clamp(color.g + skinMask * uSkinToneWarmth * 0.02, 0.0, 1.0);
                color.b = clamp(color.b - skinMask * uSkinToneWarmth * 0.04, 0.0, 1.0);
            }

            // SOOC Tone + 8-channel HSL + FX (Fade, Mist, Micro-Contrast, NR)
            color = applySoocGrade(color, blur);

            // 3D LUT blending
            if (uLutEnabled > 0.5 && uLutIntensity > 0.005 && uLutSize > 1.5) {
                vec3 lutColor = sampleLut3D(color);
                color = mix(color, lutColor, clamp(uLutIntensity, 0.0, 1.0));
            }

            // Vignette
            if (uVignette > 0.005) {
                float d = distance(uv, vec2(0.5, 0.5));
                float vig = smoothstep(0.32, 0.86, d);
                color *= (1.0 - vig * uVignette * 0.62);
            }

            // Film grain
            if (uFilmGrain > 0.005) {
                float noise = hashNoise(uv * 512.0 + vec2(uTime * 17.3, uTime * 9.7)) - 0.5;
                color = clamp(color + vec3(noise * uFilmGrain * 0.10), 0.0, 1.0);
            }

            return color;
        }
    """

    const val FRAGMENT_SHADER_OES = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 vTexCoord;
        uniform samplerExternalOES uCameraTexture;
        $SHARED_FRAGMENT_BODY
        void main() {
            vec2 uv = clamp(vTexCoord, 0.0, 1.0);
            vec3 base = texture2D(uCameraTexture, uv).rgb;
            vec3 n = texture2D(uCameraTexture, clamp(uv + vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
            vec3 s = texture2D(uCameraTexture, clamp(uv - vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
            vec3 e = texture2D(uCameraTexture, clamp(uv + vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
            vec3 w = texture2D(uCameraTexture, clamp(uv - vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;

            vec3 graded = applyColorGrade(base, uv, n, s, e, w);

            // Live-only Zebra stripes overexposure warning (never baked into saved captures)
            if (uZebraEnabled > 0.5) {
                float rawLum = lumOf(base);
                if (rawLum >= uZebraThreshold) {
                    float stripe = step(0.5, fract((gl_FragCoord.x + gl_FragCoord.y - uTime * 22.0) / 14.0));
                    graded = mix(graded, vec3(1.0, 0.96, 0.85), stripe * 0.58);
                }
            }

            // Live-only Focus Peaking Sobel-like edge detection
            if (uPeakingEnabled > 0.5) {
                float ln = lumOf(n);
                float ls = lumOf(s);
                float le = lumOf(e);
                float lw = lumOf(w);
                float edge = length(vec2(le - lw, ln - ls));
                float thresh = mix(0.28, 0.05, clamp(uPeakingSensitivity, 0.0, 1.0));
                if (edge > thresh) {
                    float mask = smoothstep(thresh, thresh + 0.12, edge);
                    graded = mix(graded, uPeakingColor, mask * 0.90);
                }
            }

            // Live-only False Color exposure monitoring (Blackmagic-style IRE palette)
            if (uFalseColorEnabled > 0.5) {
                float ire = lumOf(base);
                vec3 fc;
                if (ire < 0.05) {
                    fc = vec3(0.45, 0.05, 0.75); // Crushed blacks -> purple
                } else if (ire < 0.14) {
                    fc = vec3(0.10, 0.25, 0.95); // Deep shadows -> blue
                } else if (ire < 0.40) {
                    fc = vec3(0.18, 0.75, 0.82); // Low mids -> cyan
                } else if (ire < 0.48) {
                    fc = vec3(0.18, 0.82, 0.35); // Middle gray ~18% -> green
                } else if (ire < 0.62) {
                    fc = vec3(0.95, 0.55, 0.68); // Skin tones -> pink
                } else if (ire < 0.80) {
                    fc = vec3(ire, ire, ire); // Neutral high mids -> monochrome
                } else if (ire < 0.93) {
                    fc = vec3(0.98, 0.86, 0.12); // Near highlight clip -> yellow
                } else {
                    fc = vec3(0.98, 0.14, 0.14); // Clipped highlights -> red
                }
                graded = fc;
            }

            gl_FragColor = vec4(graded, 1.0);
        }
    """

    const val FRAGMENT_SHADER_2D = """
        precision mediump float;
        varying vec2 vTexCoord;
        uniform sampler2D uCameraTexture;
        $SHARED_FRAGMENT_BODY
        ${OpticalBokehShader.UNIFORMS_GLSL}
        ${OpticalBokehShader.FUNCTIONS_GLSL}
        void main() {
            vec2 uv = clamp(vTexCoord, 0.0, 1.0);
            vec3 rawBase = texture2D(uCameraTexture, uv).rgb;
            vec3 base = applyOpticalBokeh(uCameraTexture, uv, rawBase, uTexelSize);
            vec3 n = texture2D(uCameraTexture, clamp(uv + vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
            vec3 s = texture2D(uCameraTexture, clamp(uv - vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
            vec3 e = texture2D(uCameraTexture, clamp(uv + vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
            vec3 w = texture2D(uCameraTexture, clamp(uv - vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
            vec3 graded = applyColorGrade(base, uv, n, s, e, w);
            gl_FragColor = vec4(graded, 1.0);
        }
    """

    fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        if (vertexShader == 0) return 0
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (fragmentShader == 0) {
            GLES20.glDeleteShader(vertexShader)
            return 0
        }
        val program = GLES20.glCreateProgram()
        if (program == 0) {
            GLES20.glDeleteShader(vertexShader)
            GLES20.glDeleteShader(fragmentShader)
            return 0
        }
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        if (linkStatus[0] == 0) {
            val info = GLES20.glGetProgramInfoLog(program)
            Log.e(TAG, "Program link failed: $info")
            com.example.camera.AppCrashLogger.logError(TAG, "Program link failed: $info")
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES20.glGetShaderInfoLog(shader)
            Log.e(TAG, "Shader compile failed: $info")
            com.example.camera.AppCrashLogger.logError(TAG, "Shader compile failed (type=$type): $info")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
