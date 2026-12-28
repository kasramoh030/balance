#!/usr/bin/env python3
"""Render Android bank-logo vectors to PNGs for visual audit (HabitGuard evidence).

Parses VectorDrawable XML (groups/transforms/paths, fills + strokes), flattens
path data (M/L/H/V/C/S/Q/T/A/Z, absolute+relative), rasterizes fills with a
scanline winding/even-odd rule at 3x supersampling, draws strokes with PIL,
composites in document order, and writes:
  - one PNG per drawable,
  - per-logo bbox/coverage statistics (JSON + stdout),
  - two contact sheets simulating the app's tile presentation
    (doc/evidence/logo_sheet_1.png, logo_sheet_2.png by default).

This exists because "the drawable compiled" was previously treated as proof a
logo looks right. Now every logo is rendered and looked at. Note: no bank
vector in this repo uses <clipPath>, so clips are ignored (verified by grep
when this tool was added); if a clip appears, this renderer must be extended.

Usage:
  python3 tools/render_bank_logos.py [--drawable-dir DIR] [--out-dir DIR]
      [--sheet-prefix doc/evidence/logo_sheet] [--size 192]
  python3 tools/render_bank_logos.py --extra label=path.xml [--extra ...]
"""
from __future__ import annotations

import argparse
import json
import math
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

import numpy as np
from PIL import Image, ImageDraw, ImageFont

NS = "{http://schemas.android.com/apk/res/android}"
TILE_BG = (238, 241, 245)          # ui_panel2 (light)
INK = (0x17, 0x21, 0x2B, 255)      # @color/bank_logo_ink (light)
SS = 3                              # supersampling factor for fills


def attr(el, name, default=None):
    return el.get(NS + name, default)


# ---------- 2D affine helpers: (a, b, c, d, e, f), x' = a*x + c*y + e ----------
def mat_mul(m1, m2):
    a1, b1, c1, d1, e1, f1 = m1
    a2, b2, c2, d2, e2, f2 = m2
    return (a1 * a2 + c1 * b2, b1 * a2 + d1 * b2,
            a1 * c2 + c1 * d2, b1 * c2 + d1 * d2,
            a1 * e2 + c1 * f2 + e1, b1 * e2 + d1 * f2 + f1)


def mat_translate(tx, ty):
    return (1.0, 0.0, 0.0, 1.0, tx, ty)


def group_matrix(el):
    tx = float(attr(el, "translateX", 0) or 0)
    ty = float(attr(el, "translateY", 0) or 0)
    sx = float(attr(el, "scaleX", 1) or 1)
    sy = float(attr(el, "scaleY", 1) or 1)
    rot = math.radians(float(attr(el, "rotation", 0) or 0))
    px = float(attr(el, "pivotX", 0) or 0)
    py = float(attr(el, "pivotY", 0) or 0)
    skew = math.tan(math.radians(float(attr(el, "skewX", 0) or 0)))
    cos_r, sin_r = math.cos(rot), math.sin(rot)
    m = mat_translate(tx, ty)
    m = mat_mul(m, mat_translate(px, py))
    m = mat_mul(m, (cos_r, sin_r, -sin_r, cos_r, 0.0, 0.0))
    m = mat_mul(m, (1.0, 0.0, skew, 1.0, 0.0, 0.0))
    m = mat_mul(m, (sx, 0.0, 0.0, sy, 0.0, 0.0))
    m = mat_mul(m, mat_translate(-px, -py))
    return m


def xform(m, x, y):
    a, b, c, d, e, f = m
    return (a * x + c * y + e, b * x + d * y + f)


# ---------- path flattening ----------
TOKEN_RE = re.compile(r"[A-Za-z]|-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


def _arc_points(x1, y1, rx, ry, rot_deg, large, sweep, x2, y2, steps=24):
    if rx == 0 or ry == 0 or (x1 == x2 and y1 == y2):
        return [(x2, y2)]
    phi = math.radians(rot_deg % 360)
    cos_p, sin_p = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2.0, (y1 - y2) / 2.0
    x1p = cos_p * dx + sin_p * dy
    y1p = -sin_p * dx + cos_p * dy
    lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if lam > 1:
        s = math.sqrt(lam)
        rx *= s
        ry *= s
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    co = math.sqrt(max(0.0, num / den)) if den else 0.0
    if large == sweep:
        co = -co
    cxp = co * rx * y1p / ry
    cyp = -co * ry * x1p / rx
    cx = cos_p * cxp - sin_p * cyp + (x1 + x2) / 2.0
    cy = sin_p * cxp + cos_p * cyp + (y1 + y2) / 2.0

    def angle(ux, uy, vx, vy):
        dot = max(-1.0, min(1.0, (ux * vx + uy * vy) / (math.hypot(ux, uy) * math.hypot(vx, vy))))
        ang = math.acos(dot)
        if ux * vy - uy * vx < 0:
            ang = -ang
        return ang

    th1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dth = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dth > 0:
        dth -= 2 * math.pi
    elif sweep and dth < 0:
        dth += 2 * math.pi
    pts = []
    for i in range(1, steps + 1):
        t = th1 + dth * i / steps
        ex = rx * math.cos(t)
        ey = ry * math.sin(t)
        pts.append((cos_p * ex - sin_p * ey + cx, sin_p * ex + cos_p * ey + cy))
    return pts


def flatten_path(data, matrix):
    """Returns (subpaths, closed_flags): subpaths are point lists in device coords."""
    tokens = TOKEN_RE.findall(data or "")
    subpaths, closed = [], []
    cur = start = (0.0, 0.0)
    prev_c2 = prev_q = None
    prev_cmd = ""
    i = 0
    cmd = ""

    def nums(n):
        nonlocal i
        vals = [float(tokens[i + k]) for k in range(n)]
        i += n
        return vals

    def line_to(x, y, relative):
        nonlocal cur
        nx, ny = (cur[0] + x, cur[1] + y) if relative else (x, y)
        subpaths[-1].append(xform(matrix, nx, ny))
        cur = (nx, ny)

    while i < len(tokens):
        if tokens[i].isalpha():
            cmd = tokens[i]
            i += 1
            if cmd in "Zz":
                if subpaths and subpaths[-1]:
                    subpaths[-1].append(subpaths[-1][0])
                    closed[-1] = True
                cur = start
                prev_cmd = cmd
                continue
        if not cmd:
            break
        rel = cmd.islower()
        c = cmd.upper()
        if c == "M":
            x, y = nums(2)
            nx, ny = (cur[0] + x, cur[1] + y) if rel else (x, y)
            cur = start = (nx, ny)
            subpaths.append([xform(matrix, nx, ny)])
            closed.append(False)
            cmd = "L" if not rel else "l"
            prev_c2 = prev_q = None
        elif c == "L":
            x, y = nums(2)
            line_to(x, y, rel)
            prev_c2 = prev_q = None
        elif c == "H":
            (x,) = nums(1)
            line_to(x, cur[1], rel)
            prev_c2 = prev_q = None
        elif c == "V":
            (y,) = nums(1)
            line_to(cur[0], y, rel)
            prev_c2 = prev_q = None
        elif c == "C":
            x1, y1, x2, y2, x3, y3 = nums(6)
            base = cur if rel else (0.0, 0.0)
            p1 = (base[0] + x1, base[1] + y1)
            p2 = (base[0] + x2, base[1] + y2)
            p3 = (base[0] + x3, base[1] + y3)
            p0 = cur
            for k in range(1, 21):
                t = k / 20.0
                mt = 1 - t
                px = mt**3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t**3 * p3[0]
                py = mt**3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t**3 * p3[1]
                subpaths[-1].append(xform(matrix, px, py))
            cur = p3
            prev_c2, prev_q = p2, None
        elif c == "S":
            x2, y2, x3, y3 = nums(4)
            base = cur if rel else (0.0, 0.0)
            p2 = (base[0] + x2, base[1] + y2)
            p3 = (base[0] + x3, base[1] + y3)
            p1 = (2 * cur[0] - prev_c2[0], 2 * cur[1] - prev_c2[1]) if prev_c2 else cur
            p0 = cur
            for k in range(1, 21):
                t = k / 20.0
                mt = 1 - t
                px = mt**3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t**3 * p3[0]
                py = mt**3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t**3 * p3[1]
                subpaths[-1].append(xform(matrix, px, py))
            cur = p3
            prev_c2, prev_q = p2, None
        elif c == "Q":
            x1, y1, x2, y2 = nums(4)
            base = cur if rel else (0.0, 0.0)
            p1 = (base[0] + x1, base[1] + y1)
            p2 = (base[0] + x2, base[1] + y2)
            p0 = cur
            for k in range(1, 17):
                t = k / 16.0
                mt = 1 - t
                px = mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0]
                py = mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1]
                subpaths[-1].append(xform(matrix, px, py))
            cur = p2
            prev_q, prev_c2 = p1, None
        elif c == "T":
            x2, y2 = nums(2)
            base = cur if rel else (0.0, 0.0)
            p2 = (base[0] + x2, base[1] + y2)
            p1 = (2 * cur[0] - prev_q[0], 2 * cur[1] - prev_q[1]) if prev_q else cur
            p0 = cur
            for k in range(1, 17):
                t = k / 16.0
                mt = 1 - t
                px = mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0]
                py = mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1]
                subpaths[-1].append(xform(matrix, px, py))
            cur = p2
            prev_q, prev_c2 = p1, None
        elif c == "A":
            rx, ry, rot, large, sweep, x3, y3 = nums(7)
            end = (cur[0] + x3, cur[1] + y3) if rel else (x3, y3)
            for (px, py) in _arc_points(cur[0], cur[1], abs(rx), abs(ry), rot,
                                        int(large), int(sweep), end[0], end[1]):
                subpaths[-1].append(xform(matrix, px, py))
            cur = end
            prev_c2 = prev_q = None
        else:
            break
        prev_cmd = c
    return subpaths, closed


# ---------- rasterization ----------
def parse_color(value):
    if value is None:
        return None
    v = value.strip()
    if v.startswith("@color/bank_logo_ink"):
        return INK
    if v.startswith("@"):
        return (255, 0, 255, 255)  # unknown reference: loud magenta, never silent
    v = v.lstrip("#")
    if len(v) == 8:
        a, r, g, b = (int(v[k:k + 2], 16) for k in (0, 2, 4, 6))
        return (r, g, b, a)
    if len(v) == 6:
        r, g, b = (int(v[k:k + 2], 16) for k in (0, 2, 4))
        return (r, g, b, 255)
    return (255, 0, 255, 255)


def rasterize_fill(subpaths, w, h, even_odd):
    """Scanline winding rasterizer at SS supersampling; returns coverage (h, w) float."""
    W, H = w * SS, h * SS
    xs0, ys0, xs1, ys1 = [], [], [], []
    for pts in subpaths:
        if len(pts) < 2:
            continue
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            xs0.append(x0 * SS); ys0.append(y0 * SS)
            xs1.append(x1 * SS); ys1.append(y1 * SS)
    if not xs0:
        return np.zeros((h, w), dtype=np.float32)
    x0 = np.array(xs0); y0 = np.array(ys0); x1 = np.array(xs1); y1 = np.array(ys1)
    winding = np.zeros((H, W), dtype=np.int32)
    for row in range(H):
        ry = row + 0.5
        cross = ((y0 <= ry) & (y1 > ry)) | ((y1 <= ry) & (y0 > ry))
        if not cross.any():
            continue
        xi = x0[cross] + (ry - y0[cross]) * (x1[cross] - x0[cross]) / (y1[cross] - y0[cross])
        signs = np.where(y1[cross] > y0[cross], 1, -1)
        wr = winding[row]
        for xv, s in zip(xi, signs):
            cut = int(min(max(xv, 0), W))
            if cut > 0:
                wr[:cut] += s
    if even_odd:
        mask = (winding % 2 != 0)
    else:
        mask = (winding != 0)
    mask = mask.reshape(h, SS, w, SS).mean(axis=(1, 3))
    return mask.astype(np.float32)


def composite_over(canvas, color_rgba, alpha_map):
    """canvas: (H, W, 4) float 0..1 non-premultiplied. alpha_map: (H, W) 0..1 extra alpha."""
    sr, sg, sb, sa = color_rgba[0] / 255.0, color_rgba[1] / 255.0, color_rgba[2] / 255.0, color_rgba[3] / 255.0
    sa_map = alpha_map * sa
    da = canvas[:, :, 3]
    out_a = sa_map + da * (1.0 - sa_map)
    eps = 1e-6
    for ch, sc in enumerate((sr, sg, sb)):
        canvas[:, :, ch] = (sc * sa_map + canvas[:, :, ch] * da * (1.0 - sa_map)) / np.maximum(out_a, eps)
    canvas[:, :, 3] = out_a
    canvas[:, :, :3][out_a <= eps] = 0.0


def render_drawable(path, size):
    root = ET.parse(path).getroot()
    vw = float(attr(root, "viewportWidth", 48) or 48)
    vh = float(attr(root, "viewportHeight", 48) or 48)
    scale = size / vw
    canvas = np.zeros((size, size, 4), dtype=np.float32)

    def walk(el, parent_matrix):
        tag = el.tag.split("}")[-1]
        if tag == "group":
            m = mat_mul(parent_matrix, group_matrix(el))
            for child in el:
                walk(child, m)
        elif tag not in ("path",):
            # <vector> root (and any wrapper): descend with the same matrix.
            for child in el:
                walk(child, parent_matrix)
        if tag == "path":
            data = attr(el, "pathData", "")
            m = mat_mul((scale, 0, 0, scale, 0, 0), parent_matrix)
            subpaths, _closed = flatten_path(data, m)
            fill = parse_color(attr(el, "fillColor"))
            if fill is not None:
                fa = float(attr(el, "fillAlpha", 1) or 1)
                even_odd = (attr(el, "fillType", "") or "").lower() == "evenodd"
                cov = rasterize_fill(subpaths, size, size, even_odd) * fa
                composite_over(canvas, fill, cov)
            stroke = parse_color(attr(el, "strokeColor"))
            sw = float(attr(el, "strokeWidth", 0) or 0)
            if stroke is not None and sw > 0:
                sa = float(attr(el, "strokeAlpha", 1) or 1)
                layer = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
                dr = ImageDraw.Draw(layer)
                width = max(1, int(round(sw * scale * SS)))
                for pts in subpaths:
                    if len(pts) < 2:
                        continue
                    spts = [(x * SS, y * SS) for x, y in pts]
                    dr.line(spts, fill=stroke, width=width, joint="curve")
                    dr.ellipse([spts[0][0] - width / 2, spts[0][1] - width / 2,
                                spts[0][0] + width / 2, spts[0][1] + width / 2], fill=stroke)
                    dr.ellipse([spts[-1][0] - width / 2, spts[-1][1] - width / 2,
                                spts[-1][0] + width / 2, spts[-1][1] + width / 2], fill=stroke)
                small = layer.resize((size, size), Image.BOX)
                arr = np.asarray(small).astype(np.float32) / 255.0
                shape = arr[:, :, 3] * sa
                srgb = np.asarray(small).astype(np.float32)[:, :, :3] / 255.0
                da = canvas[:, :, 3]
                out_a = shape + da * (1.0 - shape)
                for ch in range(3):
                    canvas[:, :, ch] = (srgb[:, :, ch] * shape +
                                         canvas[:, :, ch] * da * (1.0 - shape)) / np.maximum(out_a, 1e-6)
                canvas[:, :, 3] = out_a

    walk(root, (1.0, 0.0, 0.0, 1.0, 0.0, 0.0))
    img = Image.fromarray((np.clip(canvas, 0, 1) * 255).astype(np.uint8), "RGBA")
    stats = compute_stats(np.asarray(img)[:, :, 3], vw)
    return img, stats


def compute_stats(alpha, viewport):
    mask = alpha > 10
    if not mask.any():
        return {"blank": True}
    ys, xs = np.nonzero(mask)
    size = alpha.shape[0]
    per_dp = size / viewport
    x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
    w_dp = (x1 - x0 + 1) / per_dp
    h_dp = (y1 - y0 + 1) / per_dp
    return {
        "blank": False,
        "bbox_dp": [round(x0 / per_dp, 1), round(y0 / per_dp, 1),
                    round(w_dp, 1), round(h_dp, 1)],
        "margins_dp": [round(x0 / per_dp, 1), round(y0 / per_dp, 1),
                       round((size - 1 - x1) / per_dp, 1), round((size - 1 - y1) / per_dp, 1)],
        "coverage_pct": round(float(mask.mean() * 100), 2),
        "center_offset_dp": [round(((x0 + x1 + 1) / 2 - size / 2) / per_dp, 1),
                             round(((y0 + y1 + 1) / 2 - size / 2) / per_dp, 1)],
    }


def make_sheet(items, out_path, cols=5):
    """items: list of (label, PIL RGBA image). Simulates app tile: panel2 rounded tile + padding."""
    cell_w, cell_h = 230, 262
    logo_px = 168
    rows = math.ceil(len(items) / cols)
    sheet = Image.new("RGB", (cols * cell_w, rows * cell_h), (250, 250, 250))
    draw = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.load_default(size=15)
    except TypeError:
        font = ImageFont.load_default()
    for idx, (label, img) in enumerate(items):
        cx, cy = (idx % cols) * cell_w, (idx // cols) * cell_h
        tile = [cx + 31, cy + 12, cx + 31 + logo_px, cy + 12 + logo_px]
        draw.rounded_rectangle(tile, radius=26, fill=TILE_BG, outline=(205, 212, 220), width=2)
        inner = img.resize((logo_px - 24, logo_px - 24), Image.LANCZOS)
        sheet.paste(inner, (cx + 31 + 12, cy + 12 + 12), inner)
        draw.text((cx + 12, cy + 12 + logo_px + 10), label, fill=(20, 25, 35), font=font)
    sheet.save(out_path)
    return out_path


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--drawable-dir", default="app/src/main/res/drawable")
    p.add_argument("--out-dir", default="doc/evidence/renders")
    p.add_argument("--sheet-prefix", default="doc/evidence/logo_sheet")
    p.add_argument("--size", type=int, default=192)
    p.add_argument("--extra", action="append", default=[],
                   help="label=path.xml rendered additionally (e.g. original karafarin, candidates)")
    args = p.parse_args(argv)

    ddir = pathlib.Path(args.drawable_dir)
    files = sorted(f for f in ddir.glob("bank_*.xml") if f.name != "bank_logo_tile.xml")
    items = [(f.stem, f) for f in files]
    for ex in args.extra:
        label, _, path = ex.partition("=")
        items.append((label, pathlib.Path(path)))

    out_dir = pathlib.Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    stats_all = {}
    rendered = []
    for label, path in items:
        img, stats = render_drawable(path, args.size)
        img.save(out_dir / f"{label}.png")
        stats_all[label] = stats
        rendered.append((label, img))
        if stats["blank"]:
            print(f"BLANK!! {label}")
        else:
            m = stats["margins_dp"]
            flag = ""
            if min(m) < 0.6:
                flag += " TOUCHES-EDGE"
            if max(stats["bbox_dp"][2], stats["bbox_dp"][3]) < 14:
                flag += " SMALL"
            print(f"{label:24s} bbox={stats['bbox_dp']} margins={m} "
                  f"cov={stats['coverage_pct']}% off={stats['center_offset_dp']}{flag}")

    half = (len(rendered) + 1) // 2
    s1 = make_sheet(rendered[:half], f"{args.sheet_prefix}_1.png")
    s2 = make_sheet(rendered[half:], f"{args.sheet_prefix}_2.png")
    stats_path = out_dir / "render_stats.json"
    stats_path.write_text(json.dumps(stats_all, indent=2, ensure_ascii=False))
    print(f"\nSheets: {s1}, {s2}\nStats: {stats_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
