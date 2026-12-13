#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
GeneCinematic 32px 像素贴图生成器
=================================

所有粒子 / 光束 / 贴地印记 / 废铁贴图都是 32x32 一帧的像素画，横向排成图集（帧数 = 宽 / 32）。
贴图基本是白色 / 灰度 + 透明，颜色由场景 JSON 的 color 参数在渲染时染色，所以同一张图可以做红色光束、蓝白色炮弹拖尾。

用法（在仓库根目录）：
    python tools/gen_textures.py
输出到 GeneCinematic-Mod/src/main/resources/assets/gene_cinematic/textures/

美术要替换时：保持 32x32 一帧、帧数不变，直接覆盖同名 PNG 即可，不需要改代码。
"""
import math
import os
import random

import numpy as np
from PIL import Image

S = 32
OUT = os.path.join(os.path.dirname(__file__), "..", "GeneCinematic-Mod", "src", "main",
                   "resources", "assets", "gene_cinematic", "textures")


def blank(frames=1):
    return np.zeros((S, S * frames, 4), dtype=np.uint8)


def put(img, x, y, v, a=255, f=0):
    """在第 f 帧的 (x, y) 放一个灰度像素 v，透明度 a。越界忽略。取更亮的值（叠加不变暗）。"""
    x = int(x) + f * S
    y = int(y)
    if 0 <= y < S and f * S <= x < (f + 1) * S:
        px = img[y, x]
        if a >= px[3] or v > px[0]:
            img[y, x] = (v, v, v, max(a, px[3]))


def save(img, rel):
    path = os.path.join(OUT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(img, "RGBA").save(path)
    print("wrote", rel, img.shape[1] // S, "frame(s)")


def stepped_glow(img, cx, cy, r, f=0, peak=255, steps=5, alpha_peak=255):
    """台阶式像素光晕：按半径分 steps 档，不做平滑渐变，保持像素感。"""
    for y in range(S):
        for x in range(S):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy) / r
            if d < 1:
                k = math.floor((1 - d) * steps) / steps
                if k > 0:
                    put(img, x, y, int(peak * (0.55 + 0.45 * k)), int(alpha_peak * k), f)


# ---------------------------------------------------------------- 粒子
def gen_glow():
    img = blank(1)
    stepped_glow(img, 16, 16, 16, steps=6)
    save(img, "particle/glow.png")


def gen_ember():
    img = blank(4)
    sizes = [10, 8, 6, 4]
    for f, s in enumerate(sizes):
        c = 16
        stepped_glow(img, c, c, s * 1.3, f, steps=3, alpha_peak=150)
        h = s // 2
        for y in range(c - h, c + h):
            for x in range(c - h, c + h):
                edge = x in (c - h, c + h - 1) or y in (c - h, c + h - 1)
                put(img, x, y, 200 if edge else 255, 255, f)
    save(img, "particle/ember.png")


def gen_spark():
    """电火花：从中心向外的折线，4 帧不同形状。"""
    img = blank(4)
    rnd = random.Random(7)
    for f in range(4):
        for arm in range(3 + f % 2):
            ang = rnd.uniform(0, math.tau)
            x, y = 16.0, 16.0
            for step in range(12):
                ang += rnd.uniform(-0.9, 0.9)
                x += math.cos(ang) * 1.3
                y += math.sin(ang) * 1.3
                v = 255 if step < 6 else 210
                put(img, x, y, v, 255, f)
                if step < 4:
                    put(img, x + 1, y, 230, 200, f)
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                put(img, 16 + dx, 16 + dy, 255, 255, f)
    save(img, "particle/spark.png")


def gen_star():
    """四角闪光星，4 帧由小到大再缩。"""
    img = blank(4)
    for f, L in enumerate([5, 9, 13, 7]):
        for i in range(-L, L + 1):
            a = int(255 * (1 - abs(i) / (L + 1)))
            put(img, 16 + i, 16, 255, a, f)
            put(img, 16, 16 + i, 255, a, f)
        for i in range(-L // 3, L // 3 + 1):
            put(img, 16 + i, 16 + i, 220, 160, f)
            put(img, 16 + i, 16 - i, 220, 160, f)
        stepped_glow(img, 16, 16, 4, f, steps=2)
    save(img, "particle/star.png")


def gen_smoke():
    """烟团：8 帧，从浓到散，边缘抖动（dither）保持像素感。"""
    img = blank(8)
    rnd = random.Random(11)
    blobs = [(rnd.uniform(-6, 6), rnd.uniform(-6, 6), rnd.uniform(5, 9)) for _ in range(6)]
    for f in range(8):
        grow = 1 + f * 0.09
        fade = 1 - f / 8.5
        for y in range(S):
            for x in range(S):
                dens = 0.0
                for bx, by, br in blobs:
                    d = math.hypot(x + 0.5 - 16 - bx * grow, y + 0.5 - 16 - by * grow) / (br * grow)
                    dens = max(dens, 1 - d)
                if dens <= 0:
                    continue
                # 4x4 Bayer 抖动，越往后帧越稀
                bayer = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]][y % 4][x % 4] / 16
                if dens * fade * 1.6 < bayer:
                    continue
                shade = 200 + int(55 * min(1, dens * 1.4))
                a = int(255 * min(1, 0.35 + dens) * fade)
                put(img, x, y, shade, a, f)
    save(img, "particle/smoke.png")


def gen_dust():
    img = blank(4)
    rnd = random.Random(23)
    for f in range(4):
        n = 18 - f * 3
        for _ in range(n):
            ang = rnd.uniform(0, math.tau)
            r = rnd.uniform(0, 9 + f * 2)
            x, y = 16 + math.cos(ang) * r, 16 + math.sin(ang) * r * 0.7
            s = rnd.choice([1, 2, 2, 3])
            v = rnd.randint(170, 240)
            for dy in range(s):
                for dx in range(s):
                    put(img, x + dx, y + dy, v, 230 - f * 30, f)
    save(img, "particle/dust.png")


def gen_shard():
    """飞溅碎片（不透明金属，用 alpha 混合），4 帧不同多边形。"""
    img = blank(4)
    rnd = random.Random(31)
    for f in range(4):
        pts = []
        n = rnd.randint(4, 6)
        for i in range(n):
            ang = i / n * math.tau + rnd.uniform(-0.3, 0.3)
            r = rnd.uniform(6, 12)
            pts.append((16 + math.cos(ang) * r, 16 + math.sin(ang) * r))
        for y in range(S):
            for x in range(S):
                inside = False
                j = n - 1
                for i in range(n):
                    xi, yi = pts[i]
                    xj, yj = pts[j]
                    if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi + 1e-9) + xi:
                        inside = not inside
                    j = i
                if inside:
                    v = 120 + int(80 * ((x + y) % 7 == 0)) + rnd.randint(0, 40)
                    put(img, x, y, min(255, v), 255, f)
        for i in range(n):  # 亮边
            x0, y0 = pts[i]
            x1, y1 = pts[(i + 1) % n]
            for k in range(12):
                t = k / 11
                put(img, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 235, 255, f)
    save(img, "particle/shard.png")


def gen_bolt():
    """电弧带：横向可平铺，用于火花电弧和不稳定闪烁。"""
    img = blank(1)
    y = 16.0
    rnd = random.Random(5)
    for x in range(S):
        y += rnd.choice([-2, -1, 0, 1, 2])
        y = max(8, min(23, y))
        if x == S - 1:
            y = 16
        put(img, x, y, 255, 255)
        put(img, x, y + 1, 230, 220)
        put(img, x, y - 1, 200, 120)
    save(img, "particle/bolt.png")


# ---------------------------------------------------------------- 光束
def gen_beam():
    """
    energy_flow：U 方向（横向）是流动方向，V 方向是光束宽度。
    画成向右的像素箭头 + 中心亮带，UV 滚动时看起来像能量往一个方向流。
    """
    img = blank(1)
    for y in range(S):
        dy = abs(y + 0.5 - 16) / 16
        base = max(0.0, 1 - dy * 1.15)
        for x in range(S):
            v = base * 0.45
            # 两个像素箭头（>），保证横向无缝
            for cx in (4, 20):
                ax = (x - cx) % S
                if ax < 10 and abs(abs(y + 0.5 - 16) - (10 - ax) * 0.9) < 1.1 and dy < 0.7:
                    v = max(v, 1.0)
            if base > 0.75:
                v = max(v, 0.85)
            if v > 0.04:
                q = round(v * 4) / 4  # 4 档色阶
                put(img, x, y, int(150 + 105 * q), int(255 * min(1, q * 1.1)))
    save(img, "beam/energy_flow.png")

    core = blank(1)
    for y in range(S):
        dy = abs(y + 0.5 - 16) / 16
        q = 1.0 if dy < 0.22 else (0.6 if dy < 0.45 else (0.25 if dy < 0.7 else 0))
        if q:
            for x in range(S):
                put(core, x, y, 255, int(255 * q))
    save(core, "beam/energy_core.png")


# ---------------------------------------------------------------- 贴地印记
def ring_mask(x, y, r0, r1):
    d = math.hypot(x + 0.5 - 16, y + 0.5 - 16)
    return r0 <= d < r1, d


def gen_rune_ring():
    img = blank(1)
    for y in range(S):
        for x in range(S):
            ok, d = ring_mask(x, y, 13, 15.5)
            if ok:
                put(img, x, y, 255, 255)
            ok2, _ = ring_mask(x, y, 7.5, 8.6)
            if ok2:
                put(img, x, y, 220, 230)
    # 符文：在两圈之间沿圆周放 8 个 3x3 小符号
    glyphs = [
        [(0, 0), (1, 0), (2, 0), (1, 1), (1, 2)],
        [(0, 0), (0, 1), (0, 2), (1, 1), (2, 2)],
        [(0, 2), (1, 2), (2, 2), (1, 1), (1, 0)],
        [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)],
    ]
    for i in range(8):
        ang = i / 8 * math.tau
        cx = 16 + math.cos(ang) * 10.8 - 1
        cy = 16 + math.sin(ang) * 10.8 - 1
        for gx, gy in glyphs[i % 4]:
            put(img, cx + gx, cy + gy, 255, 255)
    # 内部十字星
    for i in range(-5, 6):
        put(img, 16 + i, 16, 200, 180)
        put(img, 16, 16 + i, 200, 180)
    save(img, "decal/rune_ring.png")


def gen_ring():
    img = blank(1)
    for y in range(S):
        for x in range(S):
            ok, d = ring_mask(x, y, 14, 16)
            if ok:
                put(img, x, y, 255, 255)
            ok, d = ring_mask(x, y, 12, 14)
            if ok:
                put(img, x, y, 220, 110)
    save(img, "decal/ring.png")


def gen_warning_seg():
    """预警圈的一段（沿圆周平铺）：斜条纹警示带，上下两条实线。V 方向是圈的宽度。"""
    img = blank(1)
    for y in range(S):
        for x in range(S):
            if y < 4 or y >= 28:
                put(img, x, y, 255, 255)
            elif 6 <= y < 26 and ((x + y) // 6) % 2 == 0:
                put(img, x, y, 255, 200)
            elif 4 <= y < 28:
                put(img, x, y, 180, 70)
    save(img, "decal/warning_seg.png")


def gen_scorch():
    img = blank(1)
    rnd = random.Random(41)
    for y in range(S):
        for x in range(S):
            d = math.hypot(x + 0.5 - 16, y + 0.5 - 16) / 16
            n = d + rnd.uniform(-0.18, 0.18)
            if n < 1:
                k = 1 - n
                q = round(k * 4) / 4
                v = int(20 + 40 * (1 - q))
                put(img, x, y, v, int(255 * min(1, q * 1.3)))
    # 放射裂纹
    for i in range(7):
        ang = rnd.uniform(0, math.tau)
        for r in range(4, 16):
            put(img, 16 + math.cos(ang) * r, 16 + math.sin(ang) * r, 10, 255)
    save(img, "decal/scorch.png")


def gen_shockwave():
    img = blank(1)
    for y in range(S):
        for x in range(S):
            d = math.hypot(x + 0.5 - 16, y + 0.5 - 16)
            if 11 <= d < 16:
                k = (d - 11) / 5
                q = round((1 - abs(k - 0.75) * 2.2) * 4) / 4
                if q > 0:
                    put(img, x, y, 255, int(255 * q))
    save(img, "decal/shockwave.png")


# ---------------------------------------------------------------- 废铁
def gen_scrap():
    """4 种废金属面板贴图（盒子 6 个面共用一帧），灰度，渲染时乘锈色。"""
    img = blank(4)
    rnd = random.Random(53)
    for f in range(4):
        for y in range(S):
            for x in range(S):
                v = 120 + rnd.randint(-14, 14)
                if f == 0 and (x % 16 in (0, 15) or y % 16 in (0, 15)):
                    v = 85
                if f == 1 and (y // 4) % 2 == 0:
                    v = 150
                if f == 2 and ((x + y) // 5) % 2 == 0:
                    v = 95
                if f == 3 and (x in (3, 28) or y in (3, 28)):
                    v = 160
                put(img, x, y, max(0, min(255, v)), 255, f)
        for _ in range(4):  # 铆钉
            rx, ry = rnd.randint(3, 27), rnd.randint(3, 27)
            put(img, rx, ry, 210, 255, f)
            put(img, rx + 1, ry + 1, 60, 255, f)
        for _ in range(3):  # 锈斑（偏暗，染色后发褐）
            cx, cy, r = rnd.randint(4, 27), rnd.randint(4, 27), rnd.randint(2, 5)
            for y in range(S):
                for x in range(S):
                    if math.hypot(x - cx, y - cy) < r and rnd.random() < 0.8:
                        g = 70 + rnd.randint(0, 20)
                        img[y, x + f * S] = (g, g, g, 255)
        # 边框暗边
        for i in range(S):
            for (x, y) in ((i, 0), (i, 31), (0, i), (31, i)):
                img[y, x + f * S] = (55, 55, 55, 255)
    save(img, "model/scrap.png")


def preview():
    """把所有贴图放大 4 倍拼成一张预览图（不进 jar）。"""
    files = []
    for root, _, names in os.walk(OUT):
        for n in sorted(names):
            if n.endswith(".png"):
                files.append(os.path.join(root, n))
    rows = []
    for p in files:
        im = Image.open(p).convert("RGBA")
        im = im.resize((im.width * 4, im.height * 4), Image.NEAREST)
        bg = Image.new("RGBA", im.size, (40, 10, 10, 255))
        bg.alpha_composite(im)
        rows.append(bg)
    W = max(r.width for r in rows)
    H = sum(r.height + 6 for r in rows)
    sheet = Image.new("RGBA", (W, H), (20, 20, 20, 255))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height + 6
    dest = os.path.join(os.path.dirname(__file__), "texture_preview.png")
    sheet.save(dest)
    print("preview ->", dest)


if __name__ == "__main__":
    gen_glow()
    gen_ember()
    gen_spark()
    gen_star()
    gen_smoke()
    gen_dust()
    gen_shard()
    gen_bolt()
    gen_beam()
    gen_rune_ring()
    gen_ring()
    gen_warning_seg()
    gen_scorch()
    gen_shockwave()
    gen_scrap()
    preview()
