#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;

uniform mat4 uProj;
uniform vec4 uRect;     // x, y, w, h in world space
uniform vec4 uUvRect;   // u0, v0, u1, v1
uniform float uFlipX;   // 1.0 or -1.0
uniform float uAngle;   // rotation around rect center in radians (0 = axis-aligned)

out vec2 vUv;

void main() {
    vec2 center = uRect.xy + uRect.zw * 0.5;
    vec2 local = (aPos - 0.5) * uRect.zw;
    if (abs(uAngle) > 0.0001) {
        float c = cos(uAngle);
        float s = sin(uAngle);
        local = vec2(local.x * c - local.y * s, local.x * s + local.y * c);
    }
    vec2 worldPos = center + local;
    gl_Position = uProj * vec4(worldPos, 0.0, 1.0);
    float u = (uFlipX > 0.0) ? mix(uUvRect.x, uUvRect.z, aUv.x) : mix(uUvRect.z, uUvRect.x, aUv.x);
    float v = mix(uUvRect.y, uUvRect.w, aUv.y);
    vUv = vec2(u, v);
}
