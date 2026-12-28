#!/usr/bin/env python3
"""Convert a source SVG logo into an Android bank_*.xml vector drawable.

Used to adopt downloaded/original bank artwork as app assets (HabitGuard task):
the source SVG is parsed (paths/rects/circles/polygons, group transforms,
inherited fill/stroke presentation), every shape is flattened to points in
source coordinates, then uniformly normalized into a 48dp viewport
(artwork fitted to --target dp, centered) and emitted as filled (and, where
present, stroked) Android vector paths. Text elements and <use> are NOT
converted — they are counted as warnings; adopt a candidate only if its
rendered preview (tools/render_bank_logos.py) shows a complete emblem.

Usage:
  python3 tools/svg_to_bank_vector.py SRC.svg OUT.xml [--target 40]
The downloaded SRC files are deleted after adoption (user instruction);
this converter stays in the repo as the reproducible record of the conversion.
"""
from __future__ import annotations

import argparse
import math
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from render_bank_logos import flatten_path, mat_mul  # noqa: E402

IDENTITY = (1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
NAMED = {
    "black": (0, 0, 0), "white": (255, 255, 255), "red": (255, 0, 0),
    "green": (0, 128, 0), "blue": (0, 0, 255), "gray": (128, 128, 128),
    "grey": (128, 128, 128), "yellow": (255, 255, 0), "orange": (255, 165, 0),
}
WARNINGS: list[str] = []


def parse_color(value):
    """Returns (r, g, b, a) 0..255 ints, or None for 'none'. Alpha from color itself."""
    if value is None:
        return None
    v = value.strip().lower()
    if v in ("none", "transparent"):
        return None
    if v == "currentcolor":
        WARNINGS.append("currentColor treated as black")
        return (0, 0, 0, 255)
    if v in NAMED:
        r, g, b = NAMED[v]
        return (r, g, b, 255)
    if v.startswith("#"):
        h = v[1:]
        try:
            if len(h) == 3:
                return tuple(int(c * 2, 16) for c in h) + (255,)
            if len(h) == 4:
                return tuple(int(c * 2, 16) for c in h[:3]) + (int(h[3] * 2, 16),)
            if len(h) == 6:
                return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)
            if len(h) == 8:
                return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16))
        except ValueError:
            pass
        WARNINGS.append(f"unparsed color {value!r} -> magenta")
        return (255, 0, 255, 255)
    m = re.match(r"rgba?\(([^)]*)\)", v)
    if m:
        parts = [p.strip() for p in m.group(1).replace("/", ",").split(",") if p.strip()]
        try:
            rgb = []
            for p in parts[:3]:
                rgb.append(round(float(p[:-1]) * 2.55) if p.endswith("%") else int(float(p)))
            a = 255
            if len(parts) > 3:
                av = parts[3]
                a = round(float(av[:-1]) * 2.55) if av.endswith("%") else round(float(av) * 255)
            return (rgb[0], rgb[1], rgb[2], max(0, min(255, a)))
        except (ValueError, IndexError):
            pass
    WARNINGS.append(f"unparsed color {value!r} -> magenta")
    return (255, 0, 255, 255)


def parse_transform(s):
    if not s:
        return IDENTITY
    result = IDENTITY
    for fn, args_s in re.findall(r"(\w+)\(([^)]*)\)", s):
        vals = [float(x) for x in re.findall(r"-?\d+\.?\d*(?:[eE][-+]?\d+)?", args_s.replace(",", " "))]
        if fn == "matrix" and len(vals) == 6:
            m = tuple(vals)
        elif fn == "translate":
            m = (1.0, 0.0, 0.0, 1.0, vals[0], vals[1] if len(vals) > 1 else 0.0)
        elif fn == "scale":
            sy = vals[1] if len(vals) > 1 else vals[0]
            m = (vals[0], 0.0, 0.0, sy, 0.0, 0.0)
        elif fn == "rotate":
            rad = math.radians(vals[0])
            cos_r, sin_r = math.cos(rad), math.sin(rad)
            rot = (cos_r, sin_r, -sin_r, cos_r, 0.0, 0.0)
            if len(vals) > 2:
                cx, cy = vals[1], vals[2]
                m = mat_mul((1.0, 0.0, 0.0, 1.0, cx, cy),
                            mat_mul(rot, (1.0, 0.0, 0.0, 1.0, -cx, -cy)))
            else:
                m = rot
        elif fn == "skewX":
            m = (1.0, 0.0, math.tan(math.radians(vals[0])), 1.0, 0.0, 0.0)
        elif fn == "skewY":
            m = (1.0, math.tan(math.radians(vals[0])), 0.0, 1.0, 0.0, 0.0)
        else:
            WARNINGS.append(f"unsupported transform {fn}")
            continue
        result = mat_mul(result, m)
    return result


def local_name(tag):
    return tag.split("}")[-1]


def style_dict(el):
    raw = el.get("style", "")
    out = {}
    for part in raw.split(";"):
        if ":" in part:
            k, v = part.split(":", 1)
            out[k.strip()] = v.strip()
    return out


def resolve_style(el, inherited):
    """Inherited presentation state updated by this element's attrs/style."""
    st = dict(inherited)
    sty = style_dict(el)

    def pick(key, attr_name=None, cast=None):
        attr_name = attr_name or key
        if key in sty:
            v = sty[key]
        elif el.get(attr_name) is not None:
            v = el.get(attr_name)
        else:
            return
        st[key] = cast(v) if cast else v

    pick("fill"); pick("fill-opacity", "fill-opacity", float)
    pick("stroke"); pick("stroke-width", "stroke-width", float)
    pick("stroke-opacity", "stroke-opacity", float)
    pick("fill-rule", "fill-rule")
    pick("opacity", "opacity", float)
    return st


def num(el, name, default=0.0):
    v = el.get(name)
    return float(v) if v not in (None, "") else default


def shape_path_data(el):
    """Local (untransformed) path string for primitive elements, or attr d for <path>."""
    tag = local_name(el.tag)
    if tag == "path":
        return el.get("d", "")
    if tag == "rect":
        x, y, w, h = num(el, "x"), num(el, "y"), num(el, "width"), num(el, "height")
        rx, ry = el.get("rx"), el.get("ry")
        if rx is None and ry is None:
            return f"M{x} {y} H{x + w} V{y + h} H{x} Z"
        rx = float(rx) if rx is not None else float(ry)
        ry = float(ry) if ry is not None else float(rx)
        rx = min(rx, w / 2); ry = min(ry, h / 2)
        return (f"M{x + rx} {y} H{x + w - rx} A{rx} {ry} 0 0 1 {rx} {ry} "
                f"V{y + h - ry} A{rx} {ry} 0 0 1 {-rx} {ry} H{x + rx} "
                f"A{rx} {ry} 0 0 1 {-rx} {-ry} V{y + ry} A{rx} {ry} 0 0 1 {rx} {-ry} Z")
    if tag == "circle":
        cx, cy, r = num(el, "cx"), num(el, "cy"), num(el, "r")
        return f"M{cx - r} {cy} A{r} {r} 0 1 0 {2 * r} 0 A{r} {r} 0 1 0 {-2 * r} 0 Z"
    if tag == "ellipse":
        cx, cy, rx, ry = num(el, "cx"), num(el, "cy"), num(el, "rx"), num(el, "ry")
        return f"M{cx - rx} {cy} A{rx} {ry} 0 1 0 {2 * rx} 0 A{rx} {ry} 0 1 0 {-2 * rx} 0 Z"
    if tag in ("polygon", "polyline"):
        pts = [float(x) for x in re.findall(r"-?\d+\.?\d*", el.get("points", ""))]
        pairs = list(zip(pts[0::2], pts[1::2]))
        if not pairs:
            return ""
        d = "M" + " L".join(f"{x} {y}" for x, y in pairs)
        return d + (" Z" if tag == "polygon" else "")
    if tag == "line":
        return f"M{num(el,'x1')} {num(el,'y1')} L{num(el,'x2')} {num(el,'y2')}"
    return None


SHAPE_TAGS = {"path", "rect", "circle", "ellipse", "polygon", "polyline", "line"}
SKIP_TAGS = {"defs", "clipPath", "mask", "style", "title", "desc", "metadata", "symbol"}


def collect(el, matrix, inherited, shapes):
    tag = local_name(el.tag)
    if tag in SKIP_TAGS:
        return
    st = resolve_style(el, inherited)
    matrix = mat_mul(matrix, parse_transform(el.get("transform")))
    if tag in ("text", "use", "image"):
        WARNINGS.append(f"unsupported <{tag}> skipped (convert manually or reject candidate)")
        return
    if tag in SHAPE_TAGS:
        d = shape_path_data(el)
        if not d:
            return
        subpaths, closed = flatten_path(d, matrix)
        subpaths = [sp for sp in subpaths if len(sp) >= 2]
        if not subpaths:
            return
        opacity = float(st.get("opacity", 1) or 1)
        scale_x = math.hypot(matrix[0], matrix[1]) or 1.0
        fill = parse_color(st.get("fill", "#000000"))
        fill_alpha = float(st.get("fill-opacity", 1) or 1) * opacity
        if fill is not None and fill_alpha > 0:
            shapes.append({
                "subs": subpaths, "closed": closed, "kind": "fill",
                "color": fill, "alpha": fill_alpha * (fill[3] / 255.0),
                "evenodd": str(st.get("fill-rule", "")).lower() == "evenodd",
            })
        stroke = parse_color(st.get("stroke")) if st.get("stroke") else None
        sw = float(st.get("stroke-width", 0) or 0)
        stroke_alpha = float(st.get("stroke-opacity", 1) or 1) * opacity
        if stroke is not None and sw > 0 and stroke_alpha > 0:
            shapes.append({
                "subs": subpaths, "closed": closed, "kind": "stroke",
                "color": stroke, "alpha": stroke_alpha * (stroke[3] / 255.0),
                "width_src": sw * scale_x,
            })
        return
    for child in el:
        collect(child, matrix, st, shapes)


def argb(color, alpha):
    a = max(0, min(255, round(255 * alpha)))
    return f"#{a:02X}{color[0]:02X}{color[1]:02X}{color[2]:02X}"


def simplify(points, closed, eps=0.04):
    if len(points) < 3:
        return points
    out = [points[0]]
    for p in points[1:]:
        if (p[0] - out[-1][0]) ** 2 + (p[1] - out[-1][1]) ** 2 >= eps * eps:
            out.append(p)
    # drop collinear interior points (not endpoints of open subpaths)
    res = []
    n = len(out)
    limit = n if closed else n
    for i, p in enumerate(out):
        if closed:
            prev_p, next_p = out[i - 1], out[(i + 1) % n]
        else:
            if i in (0, n - 1):
                res.append(p)
                continue
            prev_p, next_p = out[i - 1], out[i + 1]
        cross = abs((p[0] - prev_p[0]) * (next_p[1] - p[1]) -
                    (p[1] - prev_p[1]) * (next_p[0] - p[0]))
        if cross > 1e-3:
            res.append(p)
    return res if res else out


def fmt(v):
    s = f"{v:.2f}"
    return s.rstrip("0").rstrip(".") if "." in s else s


def subpath_d(points, closed):
    if not points:
        return ""
    d = "M" + " L".join(f"{fmt(x)} {fmt(y)}" for x, y in points)
    return d + " Z" if closed else d


def convert(src_path, target=40.0):
    root = ET.parse(src_path).getroot()
    inherited = {"fill": "#000000", "fill-opacity": 1.0, "stroke": None,
                 "stroke-width": 0.0, "stroke-opacity": 1.0,
                 "opacity": 1.0, "fill-rule": "nonzero"}
    shapes: list[dict] = []
    collect(root, IDENTITY, inherited, shapes)
    if not shapes:
        raise ValueError("no convertible shapes found")
    xs = [p[0] for s in shapes for sp in s["subs"] for p in sp]
    ys = [p[1] for s in shapes for sp in s["subs"] for p in sp]
    minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
    bw, bh = maxx - minx, maxy - miny
    if bw <= 0 or bh <= 0:
        raise ValueError("degenerate bbox")
    scale = target / max(bw, bh)
    bcx, bcy = (minx + maxx) / 2, (miny + maxy) / 2

    def norm(p):
        return ((p[0] - bcx) * scale + 24.0, (p[1] - bcy) * scale + 24.0)

    fill_groups: dict = {}
    stroke_groups: dict = {}
    for s in shapes:
        norm_subs = []
        for sp, cl in zip(s["subs"], s["closed"]):
            pts = simplify([norm(p) for p in sp], cl)
            if len(pts) >= 2:
                norm_subs.append((pts, cl if s["kind"] == "fill" else False))
        if not norm_subs:
            continue
        if s["kind"] == "fill":
            key = (argb(s["color"], s["alpha"]), s["evenodd"])
            fill_groups.setdefault(key, []).extend(norm_subs)
        else:
            key = (argb(s["color"], s["alpha"]), round(s["width_src"] * scale, 2))
            stroke_groups.setdefault(key, []).extend(norm_subs)

    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f'<!-- Converted from {pathlib.Path(src_path).name} by tools/svg_to_bank_vector.py '
        f'(fit {target:g}dp, centered). Source file deleted after adoption per HabitGuard task. -->',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="48dp"',
        '    android:height="48dp"',
        '    android:viewportWidth="48"',
        '    android:viewportHeight="48">',
    ]
    for (color, evenodd), subs in fill_groups.items():
        d = " ".join(subpath_d(pts, cl) for pts, cl in subs)
        ft = '\n        android:fillType="evenOdd"' if evenodd else ""
        lines.append(f'    <path\n        android:fillColor="{color}"{ft}\n        android:pathData="{d}" />')
    for (color, width), subs in stroke_groups.items():
        d = " ".join(subpath_d(pts, cl) for pts, cl in subs)
        lines.append(
            '    <path\n'
            '        android:fillColor="#00000000"\n'
            f'        android:strokeColor="{color}"\n'
            f'        android:strokeWidth="{fmt(width)}"\n'
            '        android:strokeLineCap="round"\n'
            '        android:strokeLineJoin="round"\n'
            f'        android:pathData="{d}" />')
    lines.append('</vector>')
    info = {"shapes": len(shapes), "fill_groups": len(fill_groups),
            "stroke_groups": len(stroke_groups),
            "bbox_src": [round(minx, 1), round(miny, 1), round(bw, 1), round(bh, 1)],
            "scale": round(scale, 5)}
    return "\n".join(lines) + "\n", info


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("src")
    p.add_argument("out")
    p.add_argument("--target", type=float, default=40.0)
    args = p.parse_args(argv)
    WARNINGS.clear()
    xml, info = convert(args.src, args.target)
    out = pathlib.Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(xml)
    print(f"{args.src} -> {out}  {info}")
    for w in dict.fromkeys(WARNINGS):
        print(f"WARNING: {w}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
