#version 300 es
precision highp float;

layout(location = 0) in vec2 aWorldPos;

uniform mat4 uProj;
out vec2 vWorldPos;

void main() {
    vWorldPos = aWorldPos;
    gl_Position = uProj * vec4(aWorldPos, 0.0, 1.0);
}
