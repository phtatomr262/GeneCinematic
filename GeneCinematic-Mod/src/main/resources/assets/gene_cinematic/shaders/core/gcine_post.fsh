#version 150

// GeneCinematic 全屏后处理：热浪扭曲 + 冲击波扭曲 + 色差
// 扭曲按 4 像素一格做量化，保持和 32px 像素粒子一致的像素感

uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float Chroma;
uniform float Time;
uniform vec4 Haze0;   // x, y（像素）, 半径（像素）, 强度
uniform vec4 Haze1;
uniform vec4 Haze2;
uniform vec4 Haze3;
uniform vec4 Shock;   // x, y, 当前半径（像素）, 强度

in vec2 texCoord;
out vec4 fragColor;

vec2 haze(vec2 px, vec4 h) {
    if (h.w <= 0.0 || h.z <= 0.0) return vec2(0.0);
    float d = distance(px, h.xy);
    if (d > h.z) return vec2(0.0);
    float k = 1.0 - d / h.z;
    vec2 cell = floor(px / 4.0);
    float wx = sin(cell.y * 0.9 + Time * 0.35);
    float wy = cos(cell.x * 0.7 + Time * 0.30);
    return vec2(wx * 6.0, wy * 3.0) * h.w * k;
}

void main() {
    vec2 px = texCoord * ScreenSize;
    vec2 off = haze(px, Haze0) + haze(px, Haze1) + haze(px, Haze2) + haze(px, Haze3);

    if (Shock.w > 0.0 && Shock.z > 0.0) {
        vec2 dir = px - Shock.xy;
        float d = length(dir);
        float width = 18.0 + Shock.z * 0.12;
        float band = 1.0 - clamp(abs(d - Shock.z) / width, 0.0, 1.0);
        if (d > 0.001) off += normalize(dir) * band * band * Shock.w * 22.0;
    }

    off = floor(off + 0.5);               // 整像素偏移
    vec2 uv = (px + off) / ScreenSize;

    vec2 c = texCoord - 0.5;
    vec2 ca = (c * 0.025 + vec2(3.0 / ScreenSize.x, 0.0)) * Chroma;

    float r = texture(Sampler0, uv + ca).r;
    float g = texture(Sampler0, uv).g;
    float b = texture(Sampler0, uv - ca).b;
    fragColor = vec4(r, g, b, 1.0);
}
