#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in float offset;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 o = offset / vec2(textureSize(InSampler, 0));
    vec3 c = texture(InSampler, texCoord).rgb * 4.0;
    c += texture(InSampler, texCoord + vec2(-o.x, -o.y)).rgb;
    c += texture(InSampler, texCoord + vec2( o.x, -o.y)).rgb;
    c += texture(InSampler, texCoord + vec2(-o.x,  o.y)).rgb;
    c += texture(InSampler, texCoord + vec2( o.x,  o.y)).rgb;
    fragColor = vec4(c / 8.0, 1.0);
}
