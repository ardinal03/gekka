package com.aex.noctis.engine.shader

/**
 * Single source of truth for Noctis OpenGL ES 3.00 / 3.2 color grading shaders.
 * Both live Camera2/Video (samplerExternalOES) and Photo/Gallery Editor (sampler2D)
 * compile against the exact same [GRADE_COMMON_GLSL] math for 100% WYSIWYG parity.
 */
object ShaderSources {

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
uniform float uHalation;
uniform float uVignette;
uniform float uFadeBlack;
uniform float uTimeSec;
uniform vec2 uTexelSize;
uniform float uViewportAspect;
uniform float uBlurAmount;

uniform int uHasLut;
uniform float uLutSize;
uniform vec3 uLutDomainMin;
uniform vec3 uLutDomainMax;
uniform highp sampler3D uLutTex;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 applyPresetGrade(vec3 originalRgb, vec3 neighborAvg, vec2 screenUv) {
    vec3 c = originalRgb;

    // 1. Clarity / Softness (negative softens Samsung over-sharpening; positive adds micro-contrast)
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

    // 6. Skin-protecting Vibrance + Saturation
    float lumSat = luma(c);
    if (abs(uVibrance) > 0.001) {
        float maxC = max(c.r, max(c.g, c.b));
        float minC = min(c.r, min(c.g, c.b));
        float satEst = maxC - minC;
        float skinMask = clamp((c.r - c.g) * 2.0, 0.0, 1.0) * clamp((c.g - c.b) * 2.0, 0.0, 1.0);
        float vibScale = uVibrance * (1.0 - satEst) * (1.0 - 0.55 * skinMask);
        c = mix(vec3(lumSat), c, 1.0 + vibScale);
    }
    if (abs(uSaturation - 1.0) > 0.001) {
        c = mix(vec3(luma(c)), c, uSaturation);
    }
    c = clamp(c, 0.0, 1.0);

    // 7. Optional 3D .cube LUT lookup with exact OpenGL half-texel center alignment
    if (uHasLut == 1 && uLutSize >= 2.0) {
        vec3 denom = max(uLutDomainMax - uLutDomainMin, vec3(0.0001));
        vec3 normalized = clamp((c - uLutDomainMin) / denom, 0.0, 1.0);
        float scale = (uLutSize - 1.0) / uLutSize;
        float offset = 0.5 / uLutSize;
        vec3 lutCoord = normalized * scale + vec3(offset);
        c = texture(uLutTex, lutCoord).rgb;
    }

    // 8. Warm highlight halation bloom
    if (uHalation > 0.001) {
        float bright = smoothstep(0.72, 1.0, luma(neighborAvg));
        c += vec3(1.0, 0.42, 0.18) * bright * (uHalation * 0.35);
    }

    // 9. Matte film black fade
    if (uFadeBlack > 0.001) {
        c = mix(vec3(uFadeBlack), vec3(1.0), c);
    }

    // 10. Aspect- & crop-aware film grain (square particles across 4:3, 3:2, 1:1, 16:9, Full & Editor)
    if (uGrain > 0.001) {
        float safeAspect = max(uViewportAspect, 0.25);
        vec2 grainRes = (safeAspect >= 1.0)
            ? vec2(1080.0 * safeAspect, 1080.0)
            : vec2(1080.0, 1080.0 / safeAspect);
        vec2 grainCell = floor(screenUv * grainRes);
        float frameSeed = floor(uTimeSec * 24.0);
        float n = hash12(grainCell + vec2(frameSeed * 17.3, frameSeed * 31.7)) - 0.5;
        float midWeight = 1.0 - abs(luma(c) - 0.5) * 1.4;
        c += n * uGrain * 0.22 * clamp(midWeight, 0.25, 1.0);
    }

    // 11. Smooth aspect-balanced radial vignette (stays circular across 19.5:9 viewfinder & 4:3 photos)
    if (uVignette > 0.001) {
        vec2 centered = screenUv - 0.5;
        float aspect = uTexelSize.y / max(uTexelSize.x, 0.00001);
        centered.x *= min(aspect, 1.0);
        centered.y *= min(1.0 / max(aspect, 0.00001), 1.0);
        float dist = dot(centered, centered) * 2.6;
        float vig = 1.0 - smoothstep(0.24, 1.15, dist) * uVignette;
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
    } else if (abs(uClarity) > 0.001 || uHalation > 0.001) {
        // Skip 4 extra texture fetches when neither clarity nor halation is active (saves GPU bandwidth at 4K60)
        vec2 stepUv = max(uTexelSize, vec2(0.0005)) * 1.5;
        vec3 n1 = texture(uInputTex, clamp(vTexCoord + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb;
        vec3 n2 = texture(uInputTex, clamp(vTexCoord - vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb;
        vec3 n3 = texture(uInputTex, clamp(vTexCoord + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb;
        vec3 n4 = texture(uInputTex, clamp(vTexCoord - vec2(0.0, stepUv.y), 0.0, 1.0)).rgb;
        neighborAvg = (n1 + n2 + n3 + n4) * 0.25;
    }

    vec3 graded = applyPresetGrade(baseRgb, neighborAvg, vScreenUv);
    fragColor = vec4(graded, center.a);
}
"""
    }
}
