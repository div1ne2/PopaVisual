#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec4 vertexColor;

// UV0 = настоящий UV (0..1) + 2 * (номер направления, ширина в 1/2000 NDC)
void main() {
    float dir = floor(UV0.x / 2.0);
    float width = floor(UV0.y / 2.0);

    // Копии контура уходят дальше от камеры (под оригинал), заливка - чуть ближе
    float push = width > 0.0 ? 1.06 : 0.999;
    vec4 clip = ProjMat * ModelViewMat * vec4(Position * push, 1.0);

    float angle = dir * 6.28318530718 / 16.0;
    float aspect = abs(ProjMat[1][1] / ProjMat[0][0]);
    clip.xy += vec2(cos(angle) / aspect, sin(angle)) * (width / 2000.0) * clip.w;

    gl_Position = clip;
    texCoord0 = UV0 - 2.0 * vec2(dir, width);
    vertexColor = Color;
}
