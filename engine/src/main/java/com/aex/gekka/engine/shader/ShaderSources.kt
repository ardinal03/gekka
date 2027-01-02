package com.aex.gekka.engine.shader

/**
 * Single source of truth for Gekka OpenGL ES 3.00 / 3.2 color grading shaders.
 * Both live Camera2/Video (samplerExternalOES) and Photo/Gallery Editor (sampler2D)
 * compile against the exact same [GRADE_COMMON_GLSL] and multi-pass Halation math
 * for 100% WYSIWYG parity.
 */
internal object ShaderSources {

    const val VERTEX_SHADER_QUAD = """#version 300 es
layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aTexCoord;
uniform mat4 uTexMatrix;
out vec2 vTexCoord;
out vec2 vScreenUv;

void main() {
    gl_Position = vec4(aPosition, 0.0, 1.0);
    vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
    vScreenUv = aTexCoord;
}
"""

    fun buildHalationExtractShader(isExternalOes: Boolean): String {
        val header = if (isExternalOes) {
            """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES uInputTex;
"""
        } else {
            """#version 300 es
precision highp float;
uniform sampler2D uInputTex;
"""
        }
        return """$header
in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    vec3 c = texture(uInputTex, vTexCoord).rgb;
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float hi = smoothstep(0.66, 1.0, lum);
    // Soft-knee highlight energy preserving bright specular & lamp hues
    vec3 energy = c * (hi * hi);
    fragColor = vec4(energy, 1.0);
}
"""
    }

    const val HALATION_BLUR_FRAGMENT_SHADER = """#version 300 es
precision highp float;
uniform sampler2D uInputTex;
uniform vec2 uBlurDirection;
in vec2 vScreenUv;
out vec4 fragColor;

void main() {
    // 9-tap separable Gaussian using 5 hardware-bilinear fetches
    vec3 acc = texture(uInputTex, vScreenUv).rgb * 0.227027;
    vec2 o1 = uBlurDirection * 1.384615;
    vec2 o2 = uBlurDirection * 3.230769;
    acc += texture(uInputTex, clamp(vScreenUv + o1, 0.002, 0.998)).rgb * 0.316216;
    acc += texture(uInputTex, clamp(vScreenUv - o1, 0.002, 0.998)).rgb * 0.316216;
    acc += texture(uInputTex, clamp(vScreenUv + o2, 0.002, 0.998)).rgb * 0.070270;
    acc += texture(uInputTex, clamp(vScreenUv - o2, 0.002, 0.998)).rgb * 0.070270;
    fragColor = vec4(acc, 1.0);
}
"""

    const val GRADE_COMMON_GLSL = """
uniform float uIntensity;
uniform float uExposure;
uniform float uContrast;
uniform float uHighlights;
uniform float uShadows;
uniform float uWarmth;
uniform float uTint;
uniform float uSaturation;
uniform float uVibrance;
uniform float uClarity;
uniform float uGrain;
uniform float uGrainChroma;
uniform float uHalation;
uniform vec3 uHalationTint;
uniform int uHasHalationTex;
uniform sampler2D uHalationTex;
uniform float uVignette;
uniform float uFadeBlack;
uniform float uTimeSec;
uniform vec2 uTexelSize;
uniform float uViewportAspect;
uniform float uBlurAmount;
uniform float uHighlightRollOff;
uniform float uSkinProtection;
uniform float uChromaticAberration;
uniform mat4 uTexMatrix;

uniform int uHasLut;
uniform float uLutSize;
uniform vec3 uLutDomainMin;
uniform vec3 uLutDomainMax;
uniform highp sampler3D uLutTex;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float skinToneMask(vec3 rgb) {
    // Universal perceptual skin-tone cluster in ITU-R BT.601 YCbCr space
    float y  = dot(rgb, vec3(0.299, 0.587, 0.114));
    float cb = 0.5 - 0.168736 * rgb.r - 0.331264 * rgb.g + 0.500000 * rgb.b;
    float cr = 0.5 + 0.500000 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
    float cbDist = (cb - 0.415) / 0.085;
    float crDist = (cr - 0.595) / 0.085;
    float ellipse = exp(-0.5 * (cbDist * cbDist + crDist * crDist));
    float lumaGate = smoothstep(0.08, 0.22, y) * (1.0 - smoothstep(0.84, 0.97, y));
    float warmGate = smoothstep(0.02, 0.10, rgb.r - rgb.b);
    return clamp(ellipse * lumaGate * warmGate, 0.0, 1.0);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

vec3 applyPresetGrade(vec3 originalRgb, vec3 neighborAvg, vec2 screenUv) {
    vec3 c = originalRgb;

    // 1. Clarity / Softness (negative softens ISP over-sharpening; positive adds micro-contrast)
    if (abs(uClarity) > 0.001) {
        vec3 detail = c - neighborAvg;
        c = clamp(c + detail * (uClarity * 0.65), 0.0, 1.0);
    }

    // 2. Exposure stops with gentle highlight shoulder
    if (abs(uExposure) > 0.001) {
        c *= exp2(uExposure * 0.85);
        c = c / (1.0 + max(c - 1.0, 0.0) * 0.5);
        c = clamp(c, 0.0, 1.0);
    }

    // 3. Perceptual White Balance (Warmth & Tint)
    if (abs(uWarmth) > 0.001 || abs(uTint) > 0.001) {
        vec3 wbShift = vec3(
            1.0 + uWarmth * 0.14 + uTint * 0.06,
            1.0 - uTint * 0.07,
            1.0 - uWarmth * 0.16 + uTint * 0.05
        );
        c = clamp(c * wbShift, 0.0, 1.0);
    }

    // 4. Highlights & Shadows tone shaping
    float lum = luma(c);
    if (abs(uHighlights) > 0.001) {
        float hiMask = smoothstep(0.50, 1.0, lum);
        c += hiMask * uHighlights * 0.28 * (1.0 - c * 0.35);
    }
    if (abs(uShadows) > 0.001) {
        float shMask = 1.0 - smoothstep(0.0, 0.55, lum);
        c += shMask * uShadows * 0.24 * (1.0 - lum);
    }
    c = clamp(c, 0.0, 1.0);

    // 5. Contrast around perceptual midpoint
    if (abs(uContrast - 1.0) > 0.001) {
        c = clamp((c - 0.5) * uContrast + 0.5, 0.0, 1.0);
    }

    // 6. Skin-protecting Vibrance (applied before 3D LUT)
    if (abs(uVibrance) > 0.001) {
        float lumSat = luma(c);
        float maxC = max(c.r, max(c.g, c.b));
        float minC = min(c.r, min(c.g, c.b));
        float satEst = maxC - minC;
        float skinMask = clamp((c.r - c.g) * 2.0, 0.0, 1.0) * clamp((c.g - c.b) * 2.0, 0.0, 1.0);
        float vibScale = uVibrance * (1.0 - satEst) * (1.0 - 0.55 * skinMask);
        c = clamp(mix(vec3(lumSat), c, 1.0 + vibScale), 0.0, 1.0);
    }

    // 6b. AgX-inspired Filmic Highlight Roll-Off (soft shoulder + natural highlight desaturation)
    if (uHighlightRollOff > 0.001) {
        float peak = max(c.r, max(c.g, c.b));
        float knee = 0.68;
        if (peak > knee) {
            float over = (peak - knee) / (1.0 - knee);
            float compressed = knee + (1.0 - knee) * (over / (1.0 + over * (0.45 * uHighlightRollOff)));
            vec3 rolled = c * (compressed / max(peak, 0.0001));
            float hiDesat = smoothstep(0.76, 1.0, peak) * 0.24 * uHighlightRollOff;
            c = clamp(mix(rolled, vec3(luma(rolled)), hiDesat), 0.0, 1.0);
        }
    }

    vec3 preLutRgb = c;

    // 7. 3D .cube LUT lookup with exact OpenGL half-texel center alignment
    // Runs before uSaturation so monochrome LUTs receive full RGB for channel-filtered B&W stocks
    if (uHasLut == 1 && uLutSize >= 2.0) {
        vec3 denom = max(uLutDomainMax - uLutDomainMin, vec3(0.0001));
        vec3 normalized = clamp((c - uLutDomainMin) / denom, 0.0, 1.0);
        float scale = (uLutSize - 1.0) / uLutSize;
        float offset = 0.5 / uLutSize;
        vec3 lutCoord = normalized * scale + vec3(offset);
        c = texture(uLutTex, lutCoord).rgb;
    }

    // 7a. Perceptual Post-LUT Skin-Tone Protection (preserves LUT luminance mood while keeping skin natural)
    if (uSkinProtection > 0.001 && uHasLut == 1) {
        float sMask = skinToneMask(preLutRgb) * (uSkinProtection * 0.65);
        if (sMask > 0.001) {
            float yPre = max(luma(preLutRgb), 0.001);
            float yPost = luma(c);
            vec3 naturalSkinAtLutLuma = clamp(preLutRgb * (yPost / yPre), 0.0, 1.0);
            c = mix(c, naturalSkinAtLutLuma, sMask);
        }
    }

    // 7b. Post-LUT Saturation (preserves pure monochrome on B&W stocks)
    if (abs(uSaturation - 1.0) > 0.001) {
        c = clamp(mix(vec3(luma(c)), c, uSaturation), 0.0, 1.0);
    }

    // 8. Multi-pass Optical Halation & Pro-Mist Glow (with fast single-pass thermal fallback)
    if (uHalation > 0.001) {
        if (uHasHalationTex == 1) {
            vec3 bloom = texture(uHalationTex, screenUv).rgb;
            vec3 tintedBloom = mix(bloom, vec3(luma(bloom)) * uHalationTint, 0.68);
            // Soft screen-like roll-off prevents harsh clipping while bleeding visibly around lamps
            c += tintedBloom * (uHalation * 1.15) * (1.0 - c * 0.42);
        } else {
            float bright = smoothstep(0.72, 1.0, luma(neighborAvg));
            c += uHalationTint * bright * (uHalation * 0.35);
        }
    }

    // 9. Matte film black fade
    if (uFadeBlack > 0.001) {
        c = mix(vec3(uFadeBlack), vec3(1.0), c);
    }

    // 10. Organic 2-octave Silver-Halide Film Grain (clumped emulsion + chroma-aware for color vs B&W)
    if (uGrain > 0.001) {
        float safeAspect = max(uViewportAspect, 0.25);
        vec2 grainRes = (safeAspect >= 1.0)
            ? vec2(1080.0 * safeAspect, 1080.0)
            : vec2(1080.0, 1080.0 / safeAspect);
        float frameSeed = mod(floor(uTimeSec * 24.0), 1024.0);
        vec2 seedOffset = vec2(frameSeed * 17.3, frameSeed * 31.7);

        // Octave 1: fine silver halide crystal; Octave 2: softly clumped organic grain
        vec2 fineCoord = floor(screenUv * grainRes) + seedOffset;
        vec2 clumpCoord = screenUv * (grainRes * 0.46) + seedOffset * 0.37;
        float fineN = hash12(fineCoord) - 0.5;
        float clumpN = valueNoise(clumpCoord) - 0.5;
        float lumaGrain = fineN * 0.58 + clumpN * 0.42;

        // Filmic bell response: rich in midtones, gentle in deep shadows & specular highlights
        float y = luma(c);
        float toneEnv = smoothstep(0.02, 0.24, y) * (1.0 - smoothstep(0.72, 0.99, y) * 0.68);
        float amp = uGrain * 0.24 * clamp(toneEnv, 0.22, 1.0);

        if (uGrainChroma > 0.001) {
            float chromaR = (valueNoise(clumpCoord + vec2(41.7, 13.1)) - 0.5) * uGrainChroma;
            float chromaB = (valueNoise(clumpCoord + vec2(19.3, 67.9)) - 0.5) * uGrainChroma;
            c += vec3(lumaGrain + chromaR, lumaGrain, lumaGrain + chromaB) * amp;
        } else {
            c += vec3(lumaGrain) * amp;
        }
    }

    // 11. Physical cos^4 optical lens illumination falloff (aspect-balanced across all crop ratios)
    if (uVignette > 0.001) {
        vec2 centered = (screenUv - 0.5) * 2.0;
        float safeAspect = max(uViewportAspect, 0.25);
        if (safeAspect >= 1.0) {
            centered.y /= safeAspect;
        } else {
            centered.x *= safeAspect;
        }
        float r2 = dot(centered, centered);
        float cos2 = 1.0 / (1.0 + r2 * (0.48 * uVignette + 0.12));
        float cos4 = cos2 * cos2;
        float vig = mix(1.0, cos4, clamp(uVignette * 1.45, 0.0, 1.0));
        c *= vig;
    }

    c = clamp(c, 0.0, 1.0);
    return mix(originalRgb, c, clamp(uIntensity, 0.0, 1.0));
}
"""

    fun buildFragmentShader(isExternalOes: Boolean): String {
        val header = if (isExternalOes) {
            """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES uInputTex;
"""
        } else {
            """#version 300 es
precision highp float;
uniform sampler2D uInputTex;
"""
        }

        return """$header
in vec2 vTexCoord;
in vec2 vScreenUv;
out vec4 fragColor;
$GRADE_COMMON_GLSL
void main() {
    vec4 center = texture(uInputTex, vTexCoord);
    vec3 baseRgb = center.rgb;
    vec3 neighborAvg = center.rgb;

    if (uBlurAmount > 0.001) {
        // Creamy 25-tap Vogel-spiral Gaussian frosted glass blur (active strictly during camera flip)
        float maxR = uBlurAmount * 0.034;
        vec3 acc = baseRgb;
        float weightSum = 1.0;
        for (int i = 1; i <= 24; i++) {
            float fi = float(i) / 24.0;
            float rad = sqrt(fi) * maxR;
            float ang = float(i) * 2.3999632;
            float w = exp(-2.2 * fi);
            vec2 offset = vec2(cos(ang), sin(ang)) * rad;
            acc += texture(uInputTex, clamp(vTexCoord + offset, 0.002, 0.998)).rgb * w;
            weightSum += w;
        }
        baseRgb = acc / weightSum;
        neighborAvg = baseRgb;
    } else {
        // Whisper-subtle vintage lateral chromatic aberration strictly in the outer 25% corners
        if (uChromaticAberration > 0.0001) {
            vec2 rel = vScreenUv - 0.5;
            float r2 = dot(rel, rel) * 4.0;
            float caMask = smoothstep(0.35, 1.35, r2);
            if (caMask > 0.001) {
                vec2 texShift = (uTexMatrix * vec4(rel * (uChromaticAberration * caMask), 0.0, 0.0)).xy;
                baseRgb.r = texture(uInputTex, clamp(vTexCoord + texShift, 0.001, 0.999)).r;
                baseRgb.b = texture(uInputTex, clamp(vTexCoord - texShift, 0.001, 0.999)).b;
            }
        }
        if (abs(uClarity) > 0.001 || (uHalation > 0.001 && uHasHalationTex == 0)) {
            // Skip 4 extra texture fetches when neither clarity nor fallback halation needs them
            vec2 stepUv = max(uTexelSize, vec2(0.0005)) * 1.5;
            vec3 n1 = texture(uInputTex, clamp(vTexCoord + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb;
            vec3 n2 = texture(uInputTex, clamp(vTexCoord - vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb;
            vec3 n3 = texture(uInputTex, clamp(vTexCoord + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb;
            vec3 n4 = texture(uInputTex, clamp(vTexCoord - vec2(0.0, stepUv.y), 0.0, 1.0)).rgb;
            neighborAvg = (n1 + n2 + n3 + n4) * 0.25;
        }
    }

    vec3 graded = applyPresetGrade(baseRgb, neighborAvg, vScreenUv);
    fragColor = vec4(graded, center.a);
}
"""
    }
}
