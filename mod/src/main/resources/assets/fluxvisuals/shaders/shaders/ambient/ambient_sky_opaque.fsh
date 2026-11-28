#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D SkySampler;

void main() {
    vec4 sky = texture(SkySampler, texCoord);
    // Исходный шейдер Ambient пишет premultiplied RGB. Возвращаем цвет к полной
    // яркости, чтобы ванильное небо больше не просвечивало сквозь шейдер.
    // Ветка Sky Stripes пишет альфу 0 и уже готовый цвет — трогать её не нужно.
    vec3 rgb = sky.a > 0.001 ? clamp(sky.rgb / sky.a, 0.0, 1.0) : sky.rgb;
    fragColor = vec4(rgb, 1.0);
}
