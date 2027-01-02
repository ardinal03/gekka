package com.aex.gekka.engine.shader

/**
 * Single-source GLSL ES 3.00 shaders for Gekka's `RAW Organik` GPU ISP:
 * 1. Multi-frame ghost-rejected Bayer merge (`RAW_MERGE_FRAGMENT_SHADER`)
 * 2. Malvar-He-Cutler 5x5 Bayer demosaic + LSC + Camera2 color matrix + filmic roll-off (`RAW_DEVELOP_FRAGMENT_SHADER`)
 * 3. YCbCr chroma-only bilateral denoise (`CHROMA_DENOISE_FRAGMENT_SHADER`) preserving 100% organic luma texture
 */
internal object OrganicRawShaders {

    val FULLSCREEN_VERTEX_SHADER: String = """
        #version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;
        void main() {
            vTexCoord = aTexCoord;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """.trimIndent()

    val RAW_MERGE_FRAGMENT_SHADER: String = """
        #version 300 es
        precision highp float;
        precision highp int;
        uniform usampler2D uRefBayer;
        uniform usampler2D uFrameBayer;
        uniform sampler2D uAccumTex;
        uniform float uAccumWeight;
        uniform float uFrameWhite;
        uniform ivec2 uTexSize;
        in vec2 vTexCoord;
        out vec4 fragColor;

        float fetchNorm(usampler2D tex, ivec2 p) {
            ivec2 clamped = clamp(p, ivec2(0), uTexSize - ivec2(1));
            return float(texelFetch(tex, clamped, 0).r) / max(uFrameWhite, 1.0);
        }

        void main() {
            ivec2 px = clamp(ivec2(vTexCoord * vec2(uTexSize)), ivec2(0), uTexSize - ivec2(1));
            float refCenter = fetchNorm(uRefBayer, px);
            float candCenter = fetchNorm(uFrameBayer, px);

            // 3x3 same-parity neighborhood similarity for robust ghost rejection
            float sad = 0.0;
            for (int dy = -2; dy <= 2; dy += 2) {
                for (int dx = -2; dx <= 2; dx += 2) {
                    float r = fetchNorm(uRefBayer, px + ivec2(dx, dy));
                    float c = fetchNorm(uFrameBayer, px + ivec2(dx, dy));
                    sad += abs(r - c);
                }
            }
            float meanDiff = sad / 9.0;
            float threshold = 0.035 + 0.12 * refCenter;
            float diffRatio = meanDiff / max(threshold, 0.01);
            float ghostWeight = exp(-(diffRatio * diffRatio));

            float prevAccum = texelFetch(uAccumTex, px, 0).r;
            float nextSum = prevAccum + mix(refCenter, candCenter, ghostWeight);
            fragColor = vec4(nextSum, 0.0, 0.0, uAccumWeight + 1.0);
        }
    """.trimIndent()

    val RAW_DEVELOP_FRAGMENT_SHADER: String = """
        #version 300 es
        precision highp float;
        uniform sampler2D uBayerTex;
        uniform sampler2D uLscTex;
        uniform vec4 uBlackLevel;
        uniform float uWhiteLevel;
        uniform float uNormalizerScale;
        uniform int uCfaPattern;
        uniform vec3 uWbGains;
        uniform mat3 uColorMatrix;
        uniform float uZoomCropFactor;
        uniform ivec2 uTexSize;
        in vec2 vTexCoord;
        out vec4 fragColor;

        int cfaColorAt(ivec2 p) {
            // Returns 0=R, 1=G(on R row), 2=G(on B row), 3=B
            int mx = p.x & 1;
            int my = p.y & 1;
            if (uCfaPattern == 0) { // RGGB
                return my == 0 ? (mx == 0 ? 0 : 1) : (mx == 0 ? 2 : 3);
            } else if (uCfaPattern == 1) { // GRBG
                return my == 0 ? (mx == 0 ? 1 : 0) : (mx == 0 ? 3 : 2);
            } else if (uCfaPattern == 2) { // GBRG
                return my == 0 ? (mx == 0 ? 2 : 3) : (mx == 0 ? 0 : 1);
            } else { // BGGR
                return my == 0 ? (mx == 0 ? 3 : 2) : (mx == 0 ? 1 : 0);
            }
        }

        float fetchRaw(ivec2 p, vec4 lsc) {
            ivec2 clamped = clamp(p, ivec2(0), uTexSize - ivec2(1));
            float rawVal = texelFetch(uBayerTex, clamped, 0).r * uNormalizerScale;
            int blIdx = (clamped.x & 1) + 2 * (clamped.y & 1);
            float black = (blIdx == 0) ? uBlackLevel.r : ((blIdx == 1) ? uBlackLevel.g : ((blIdx == 2) ? uBlackLevel.b : uBlackLevel.a));
            int c = cfaColorAt(clamped);
            float greenLsc = ((clamped.y & 1) == 0) ? lsc.g : lsc.b;
            float gain = (c == 0) ? lsc.r : ((c == 3) ? lsc.a : greenLsc);
            float norm = max(rawVal - black, 0.0) / max(uWhiteLevel - black, 1.0);
            return clamp(norm * gain, 0.0, 1.0);
        }

        float linearToSrgb(float c) {
            c = clamp(c, 0.0, 1.0);
            return (c <= 0.0031308) ? (12.92 * c) : (1.055 * pow(c, 1.0 / 2.4) - 0.055);
        }

        void main() {
            vec2 zoomedUv = (vTexCoord - 0.5) / max(uZoomCropFactor, 1.0) + 0.5;
            ivec2 p = clamp(ivec2(zoomedUv * vec2(uTexSize)), ivec2(2), uTexSize - ivec2(3));
            vec4 lsc = texture(uLscTex, zoomedUv);

            float c = fetchRaw(p, lsc);
            float n1 = fetchRaw(p + ivec2(0, -1), lsc);
            float s1 = fetchRaw(p + ivec2(0, 1), lsc);
            float w1 = fetchRaw(p + ivec2(-1, 0), lsc);
            float e1 = fetchRaw(p + ivec2(1, 0), lsc);
            float nw = fetchRaw(p + ivec2(-1, -1), lsc);
            float ne = fetchRaw(p + ivec2(1, -1), lsc);
            float sw = fetchRaw(p + ivec2(-1, 1), lsc);
            float se = fetchRaw(p + ivec2(1, 1), lsc);
            float n2 = fetchRaw(p + ivec2(0, -2), lsc);
            float s2 = fetchRaw(p + ivec2(0, 2), lsc);
            float w2 = fetchRaw(p + ivec2(-2, 0), lsc);
            float e2 = fetchRaw(p + ivec2(2, 0), lsc);

            int kind = cfaColorAt(p);
            float r, g, b;
            if (kind == 0) {
                r = c;
                g = (4.0 * c + 2.0 * (n1 + s1 + w1 + e1) - (n2 + s2 + w2 + e2)) / 8.0;
                b = (6.0 * c + 2.0 * (nw + ne + sw + se) - 1.5 * (n2 + s2 + w2 + e2)) / 8.0;
            } else if (kind == 3) {
                b = c;
                g = (4.0 * c + 2.0 * (n1 + s1 + w1 + e1) - (n2 + s2 + w2 + e2)) / 8.0;
                r = (6.0 * c + 2.0 * (nw + ne + sw + se) - 1.5 * (n2 + s2 + w2 + e2)) / 8.0;
            } else if (kind == 1) {
                g = c;
                r = (5.0 * c + 4.0 * (w1 + e1) - (w2 + e2 + nw + ne + sw + se) + 0.5 * (n2 + s2)) / 8.0;
                b = (5.0 * c + 4.0 * (n1 + s1) - (n2 + s2 + nw + ne + sw + se) + 0.5 * (w2 + e2)) / 8.0;
            } else {
                g = c;
                b = (5.0 * c + 4.0 * (w1 + e1) - (w2 + e2 + nw + ne + sw + se) + 0.5 * (n2 + s2)) / 8.0;
                r = (5.0 * c + 4.0 * (n1 + s1) - (n2 + s2 + nw + ne + sw + se) + 0.5 * (w2 + e2)) / 8.0;
            }

            vec3 camRgb = clamp(vec3(r, g, b), 0.0, 1.0) * uWbGains;
            vec3 linSrgb = max(uColorMatrix * camRgb, vec3(0.0));

            // Gentle filmic highlight roll-off (0% artificial sharpening)
            vec3 filmic = linSrgb / (linSrgb + vec3(0.18));
            filmic = filmic * (1.0 + 0.18);

            vec3 srgb = vec3(
                linearToSrgb(filmic.r),
                linearToSrgb(filmic.g),
                linearToSrgb(filmic.b)
            );
            fragColor = vec4(clamp(srgb, 0.0, 1.0), 1.0);
        }
    """.trimIndent()

    val CHROMA_DENOISE_FRAGMENT_SHADER: String = """
        #version 300 es
        precision highp float;
        uniform sampler2D uDevelopedTex;
        uniform ivec2 uTexSize;
        in vec2 vTexCoord;
        out vec4 fragColor;

        vec3 rgbToYCbCr(vec3 rgb) {
            float y = dot(rgb, vec3(0.299, 0.587, 0.114));
            float cb = (rgb.b - y) * 0.564;
            float cr = (rgb.r - y) * 0.713;
            return vec3(y, cb, cr);
        }

        vec3 yCbCrToRgb(vec3 ycc) {
            float r = ycc.x + 1.403 * ycc.z;
            float b = ycc.x + 1.773 * ycc.y;
            float g = (ycc.x - 0.299 * r - 0.114 * b) / 0.587;
            return clamp(vec3(r, g, b), 0.0, 1.0);
        }

        void main() {
            ivec2 p = clamp(ivec2(vTexCoord * vec2(uTexSize)), ivec2(0), uTexSize - ivec2(1));
            vec3 centerRgb = texelFetch(uDevelopedTex, p, 0).rgb;
            vec3 centerYcc = rgbToYCbCr(centerRgb);

            vec2 accumChroma = vec2(0.0);
            float totalW = 0.0;
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    ivec2 sp = clamp(p + ivec2(dx, dy), ivec2(0), uTexSize - ivec2(1));
                    vec3 sampleYcc = rgbToYCbCr(texelFetch(uDevelopedTex, sp, 0).rgb);
                    float spatialW = exp(-float(dx * dx + dy * dy) / 6.0);
                    float lumaDiff = abs(sampleYcc.x - centerYcc.x);
                    float rangeW = exp(-(lumaDiff * lumaDiff) / 0.008);
                    float w = spatialW * rangeW;
                    accumChroma += sampleYcc.yz * w;
                    totalW += w;
                }
            }
            vec2 cleanChroma = accumChroma / max(totalW, 1e-4);
            fragColor = vec4(yCbCrToRgb(vec3(centerYcc.x, cleanChroma)), 1.0);
        }
    """.trimIndent()
}
