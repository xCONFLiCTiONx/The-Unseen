#version 300 es
precision highp float;

in vec2 vUv;
uniform sampler2D uUiTex;
out vec4 oFrag;

void main() {
    // Flip V because Android Canvas Bitmap origin is top-left while OpenGL is bottom-left
    vec4 c = texture(uUiTex, vec2(vUv.x, 1.0 - vUv.y));
    if (c.a < 0.01) discard;
    oFrag = c;
}
