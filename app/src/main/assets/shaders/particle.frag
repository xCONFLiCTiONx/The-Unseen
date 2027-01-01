#version 300 es
precision highp float;

in vec2 vUv;

uniform sampler2D uAlbedoTex;
uniform vec4 uTint;

out vec4 oVol;

void main() {
    vec4 tex = texture(uAlbedoTex, vUv);
    float a = tex.a * uTint.a;
    if (a < 0.004) discard;
    oVol = vec4(tex.rgb * uTint.rgb * a, a);
}
