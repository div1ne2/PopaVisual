#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) out vec2 texCoord;
layout(location = 1) flat out float offset;

// сила блюра передаётся через firstVertex = 3 * strength, без uniform-буферов
void main() {
    int local = gl_VertexIndex % 3;
    vec2 uv = vec2((local << 1) & 2, local & 2);
    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
    texCoord = uv;
    offset = 0.5 + float(gl_VertexIndex / 3) * 0.1;
}
