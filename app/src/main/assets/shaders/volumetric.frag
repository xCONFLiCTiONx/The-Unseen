#version 300 es
precision highp float;

in vec2 vWorldPos;

uniform vec2 uLightPos;
uniform float uLightRange;
uniform float uLightAngle;
uniform float uLightHalfCone;
uniform float uLightIntensity;
uniform vec3 uLightColor;
uniform float uTime;

out vec4 oVol;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}

void main() {
    float dist = length(vWorldPos - uLightPos);
    if (dist > uLightRange) discard;

    float ang = atan(vWorldPos.y - uLightPos.y, vWorldPos.x - uLightPos.x);
    float diff = atan(sin(ang - uLightAngle), cos(ang - uLightAngle));
    float absDiff = abs(diff);
    if (absDiff > uLightHalfCone) discard;

    // Ultra-soft volumetric light shaft edges (no sharp triangular cutoff!)
    float angAtten = smoothstep(uLightHalfCone, uLightHalfCone * 0.14, absDiff);
    float distAtten = pow(max(0.0, 1.0 - dist / uLightRange), 1.50);
    // Gentle source aperture softness near fixture apex
    float nearFade = smoothstep(0.0, 26.0, dist);

    // Dual-layer swirling subterranean/storm mist inside light beams (stronger INSIDE-style density)
    float fog1 = fbm(vWorldPos * 0.010 + vec2(uTime * 0.13, -uTime * 0.05));
    float fog2 = fbm(vWorldPos * 0.022 + vec2(-uTime * 0.09, uTime * 0.06) + vec2(7.3, 19.1));
    float haze = 0.46 + 0.62 * (fog1 * 0.60 + fog2 * 0.40);

    // Suspended airborne dust glints catching the beam
    float sparkle = noise(vWorldPos * 0.17 + vec2(uTime * 0.42, -uTime * 0.28));
    float glint = smoothstep(0.80, 0.97, sparkle) * 0.62;

    float alpha = uLightIntensity * distAtten * angAtten * (0.36 + 0.64 * nearFade) * (haze * 0.30 + glint * 0.16);
    oVol = vec4(uLightColor * alpha, 1.0);
}
