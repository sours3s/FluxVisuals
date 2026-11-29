#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D CurrentInput;

layout(std140) uniform HandBlurUniforms {
    vec2 TexelSize;
    float Offset;
    float AlphaMultiplier;
};

void main() {
    vec2 delta = TexelSize * Offset;
    vec4 color = vec4(0.0);
    color += texture(CurrentInput, texCoord + vec2(-delta.x, 0.0));
    color += texture(CurrentInput, texCoord + vec2(delta.x, 0.0));
    color += texture(CurrentInput, texCoord + vec2(0.0, -delta.y));
    color += texture(CurrentInput, texCoord + vec2(0.0, delta.y));
    color += texture(CurrentInput, texCoord + vec2(-delta.x, -delta.y)) * 2.0;
    color += texture(CurrentInput, texCoord + vec2(delta.x, -delta.y)) * 2.0;
    color += texture(CurrentInput, texCoord + vec2(-delta.x, delta.y)) * 2.0;
    color += texture(CurrentInput, texCoord + vec2(delta.x, delta.y)) * 2.0;
    color *= 1.0 / 12.0;
    fragColor = vec4(color.rgb, color.a * AlphaMultiplier);
}
