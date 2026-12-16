#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }
    // Рельеф текстуры остаётся виден сквозь цвет
    float luma = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
    fragColor = vec4(vertexColor.rgb * (0.45 + 0.9 * luma), vertexColor.a) * ColorModulator;
}
