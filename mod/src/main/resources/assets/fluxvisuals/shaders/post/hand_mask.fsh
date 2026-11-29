#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BeforeTexture;
uniform sampler2D AfterTexture;
uniform sampler2D BeforeDepth;
uniform sampler2D AfterDepth;

layout(std140) uniform HandMaskUniforms {
    vec2 TexelSize;
    vec2 GlowSides;
};

void main() {
    vec4 beforeColor = texture(BeforeTexture, texCoord);
    vec4 afterColor = texture(AfterTexture, texCoord);

    float colorDelta = length(afterColor.rgb - beforeColor.rgb);
    float alphaDelta = abs(afterColor.a - beforeColor.a);
    float beforeDepth = texture(BeforeDepth, texCoord).r;
    float afterDepth = texture(AfterDepth, texCoord).r;
    float depthDelta = abs(afterDepth - beforeDepth);

    float colorMask = smoothstep(0.012, 0.085, colorDelta + alphaDelta * 0.35);
    float depthMask = smoothstep(0.000001, 0.00012, depthDelta);
    float mask = max(colorMask, depthMask) * step(0.000001, TexelSize.x + TexelSize.y);

    fragColor = vec4(afterColor.rgb, mask);
}
