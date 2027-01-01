#version 300 es
precision highp float;

in vec2 vUv;

uniform sampler2D uAlbedoTex;
uniform sampler2D uNormalTex;
uniform sampler2D uEmissiveTex;
uniform float uHasNormal;
uniform float uHasEmissive;
uniform float uEmissiveScale;
uniform float uFlipX;
uniform vec4 uTint;
uniform vec3 uEmissive;
uniform vec4 uOutline; // rgb = rim color, a = strength (0 = off)
uniform float uCamo;
uniform float uTime;

layout(location = 0) out vec4 oAlbedo;
layout(location = 1) out vec4 oNormal;
layout(location = 2) out vec4 oEmissive;

void main() {
    vec4 alb = texture(uAlbedoTex, vUv) * uTint;

    // Subtle crisp anti-aliased edge rim separation (keeps silhouettes readable in moody mist)
    float outlineMask = 0.0;
    if (uOutline.a > 0.01 && alb.a < 0.96) {
        vec2 texel = 1.0 / vec2(textureSize(uAlbedoTex, 0));
        float sum = 0.0;
        const float PI2 = 6.2831853;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * (PI2 / 8.0);
            vec2 dir = vec2(cos(a), sin(a));
            sum += texture(uAlbedoTex, vUv + dir * texel * 1.15).a;
            sum += texture(uAlbedoTex, vUv + dir * texel * 2.15).a * 0.45;
        }
        float blurA = clamp(sum / 6.5, 0.0, 1.0);
        outlineMask = smoothstep(0.08, 0.72, blurA) * (1.0 - smoothstep(0.20, 0.88, alb.a));
    }

    if (alb.a < 0.01 && outlineMask < 0.01) discard;

    if (alb.a < 0.02) {
        float gAlpha = outlineMask * uOutline.a;
        oAlbedo = vec4(uOutline.rgb * 0.30, gAlpha);
        oNormal = vec4(0.5, 0.5, 1.0, gAlpha);
        oEmissive = vec4(uOutline.rgb * 0.85, gAlpha);
        return;
    }

    vec3 n = vec3(0.0, 0.0, 1.0);
    if (uHasNormal > 0.5) {
        n = texture(uNormalTex, vUv).rgb * 2.0 - 1.0;
        n.x *= uFlipX;
        float len = length(n);
        n = (len > 0.001) ? (n / len) : vec3(0.0, 0.0, 1.0);
    }

    vec3 outAlb = alb.rgb;
    vec3 outEm = uEmissive;
    float outAlpha = alb.a;

    // Sample baked sprite emissive map (bio-nodes, visors, eyes, scanner beams, beacon LEDs!)
    if (uHasEmissive > 0.5) {
        vec3 emMap = texture(uEmissiveTex, vUv).rgb;
        outEm += emMap * uEmissiveScale;
    }

    if (outlineMask > 0.01) {
        float rim = outlineMask * uOutline.a;
        outEm += uOutline.rgb * rim * 0.75;
        outAlpha = max(outAlpha, rim);
    }

    // Chameleon Optical-Cloak & Iridescent Refraction Shimmer
    if (uCamo > 0.01) {
        float fresnel = pow(1.0 - clamp(abs(n.z), 0.0, 1.0), 1.55);
        float wave = 0.5 + 0.5 * sin(gl_FragCoord.y * 0.16 - uTime * 9.5 + gl_FragCoord.x * 0.06);
        float fineScan = 0.5 + 0.5 * sin(gl_FragCoord.y * 0.85 + uTime * 16.0);

        float cloakAlpha = mix(1.0, clamp(0.14 + fresnel * 0.65 + wave * 0.14, 0.12, 0.90), uCamo);
        outAlpha *= cloakAlpha;

        vec3 iridA = vec3(0.18, 0.95, 0.88);
        vec3 iridB = vec3(0.46, 0.36, 0.98);
        vec3 iridCol = mix(iridA, iridB, 0.5 + 0.5 * sin(uTime * 3.5 + gl_FragCoord.y * 0.04));

        outAlb = mix(outAlb, outAlb * 0.22 + iridCol * 0.28, uCamo);
        float rimGlow = (fresnel * 0.88 + wave * 0.24 + fineScan * 0.12) * uCamo;
        outEm += iridCol * rimGlow * 0.72;
        outEm *= mix(1.0, 0.35, uCamo);
    }

    oAlbedo = vec4(outAlb, outAlpha);
    oNormal = vec4(n * 0.5 + 0.5, outAlpha);
    oEmissive = vec4(outEm, outAlpha);
}
