package com.ashkanrafiee.balance;

import android.graphics.Path;

/**
 * Minimal SVG path-data parser producing an {@link android.graphics.Path}. Supports the full
 * SVG 1.1 command set (M/L/H/V/C/S/Q/T/A/Z, absolute and relative, implicit repetition and
 * implicit lineto after moveto) including endpoint-to-center arc conversion. It exists so the
 * duotone icon family in {@link ProtoIcons} and the glyphs in {@link BankMarkView} can reuse the
 * web prototype's exact path data without taking an androidx dependency — the app is otherwise
 * dependency-free.
 */
final class SvgPath {
    private SvgPath() { }

    static Path parse(String data) {
        Parser p = new Parser(data);
        p.run();
        return p.path;
    }

    private static final class Parser {
        final Path path = new Path();
        private final String s;
        private int i;
        private double cx, cy;       // current point
        private double sx, sy;       // subpath start
        private double pcx, pcy;     // previous cubic second control point
        private double pqx, pqy;     // previous quadratic control point
        private boolean prevCubic, prevQuad;

        Parser(String s) {
            this.s = s;
        }

        void run() {
            char cmd = 0;
            boolean first = true;
            while (true) {
                skipSeparators();
                if (i >= s.length()) break;
                char c = s.charAt(i);
                if (isCommand(c)) {
                    cmd = c;
                    i++;
                } else if (cmd == 0) {
                    break;
                } else if (cmd == 'M' || cmd == 'm') {
                    cmd = c == 'M' ? 'L' : 'l'; // implicit lineto after first moveto pair
                }
                if (cmd == 'Z' || cmd == 'z') {
                    path.close();
                    cx = sx;
                    cy = sy;
                    prevCubic = prevQuad = false;
                    continue;
                }
                boolean rel = Character.isLowerCase(cmd);
                char up = Character.toUpperCase(cmd);
                switch (up) {
                    case 'M': {
                        double x = num(), y = num();
                        if (rel) { x += cx; y += cy; }
                        path.moveTo((float) x, (float) y);
                        cx = sx = x;
                        cy = sy = y;
                        prevCubic = prevQuad = false;
                        break;
                    }
                    case 'L': {
                        double x = num(), y = num();
                        if (rel) { x += cx; y += cy; }
                        path.lineTo((float) x, (float) y);
                        cx = x; cy = y;
                        prevCubic = prevQuad = false;
                        break;
                    }
                    case 'H': {
                        double x = num();
                        if (rel) x += cx;
                        path.lineTo((float) x, (float) cy);
                        cx = x;
                        prevCubic = prevQuad = false;
                        break;
                    }
                    case 'V': {
                        double y = num();
                        if (rel) y += cy;
                        path.lineTo((float) cx, (float) y);
                        cy = y;
                        prevCubic = prevQuad = false;
                        break;
                    }
                    case 'C': {
                        double x1 = num(), y1 = num(), x2 = num(), y2 = num(), x = num(), y = num();
                        if (rel) { x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy; }
                        path.cubicTo((float) x1, (float) y1, (float) x2, (float) y2, (float) x, (float) y);
                        pcx = x2; pcy = y2;
                        cx = x; cy = y;
                        prevCubic = true; prevQuad = false;
                        break;
                    }
                    case 'S': {
                        double x2 = num(), y2 = num(), x = num(), y = num();
                        if (rel) { x2 += cx; y2 += cy; x += cx; y += cy; }
                        double x1 = prevCubic ? 2 * cx - pcx : cx;
                        double y1 = prevCubic ? 2 * cy - pcy : cy;
                        path.cubicTo((float) x1, (float) y1, (float) x2, (float) y2, (float) x, (float) y);
                        pcx = x2; pcy = y2;
                        cx = x; cy = y;
                        prevCubic = true; prevQuad = false;
                        break;
                    }
                    case 'Q': {
                        double x1 = num(), y1 = num(), x = num(), y = num();
                        if (rel) { x1 += cx; y1 += cy; x += cx; y += cy; }
                        path.quadTo((float) x1, (float) y1, (float) x, (float) y);
                        pqx = x1; pqy = y1;
                        cx = x; cy = y;
                        prevQuad = true; prevCubic = false;
                        break;
                    }
                    case 'T': {
                        double x = num(), y = num();
                        if (rel) { x += cx; y += cy; }
                        double x1 = prevQuad ? 2 * cx - pqx : cx;
                        double y1 = prevQuad ? 2 * cy - pqy : cy;
                        path.quadTo((float) x1, (float) y1, (float) x, (float) y);
                        pqx = x1; pqy = y1;
                        cx = x; cy = y;
                        prevQuad = true; prevCubic = false;
                        break;
                    }
                    case 'A': {
                        double rx = num(), ry = num(), rot = num();
                        double large = num(), sweep = num(), x = num(), y = num();
                        if (rel) { x += cx; y += cy; }
                        arc(rx, ry, rot, large != 0, sweep != 0, x, y);
                        prevCubic = prevQuad = false;
                        break;
                    }
                    default:
                        return;
                }
                first = false;
            }
        }

        /** SVG endpoint-to-center arc conversion (spec F.6.5), emitted as cubic segments. */
        private void arc(double rx, double ry, double rotDeg, boolean largeArc, boolean sweep,
                double x2, double y2) {
            double x1 = cx, y1 = cy;
            if (rx == 0 || ry == 0 || (x1 == x2 && y1 == y2)) {
                path.lineTo((float) x2, (float) y2);
                cx = x2; cy = y2;
                return;
            }
            rx = Math.abs(rx);
            ry = Math.abs(ry);
            double phi = Math.toRadians(((rotDeg % 360) + 360) % 360);
            double cosPhi = Math.cos(phi), sinPhi = Math.sin(phi);
            double dx = (x1 - x2) / 2, dy = (y1 - y2) / 2;
            double x1p = cosPhi * dx + sinPhi * dy;
            double y1p = -sinPhi * dx + cosPhi * dy;
            double lam = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry);
            if (lam > 1) {
                double scale = Math.sqrt(lam);
                rx *= scale;
                ry *= scale;
            }
            double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
            double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
            double co = Math.sqrt(Math.max(0, num / den));
            if (largeArc == sweep) co = -co;
            double cxp = co * rx * y1p / ry;
            double cyp = -co * ry * x1p / rx;
            double ccx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2;
            double ccy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2;

            double start = angle(Math.cos(phi) * (x1p - cxp) + sinPhi * (y1p - cyp),
                    -sinPhi * (x1p - cxp) + cosPhi * (y1p - cyp), rx, ry);
            double end = angle(Math.cos(phi) * (-x1p - cxp) + sinPhi * (-y1p - cyp),
                    -sinPhi * (-x1p - cxp) + cosPhi * (-y1p - cyp), rx, ry);
            double delta = end - start;
            while (delta < 0) delta += 2 * Math.PI;
            while (delta > 2 * Math.PI) delta -= 2 * Math.PI;
            if (!sweep && delta > 0) delta -= 2 * Math.PI;
            if (sweep && delta < 0) delta += 2 * Math.PI;

            int segments = Math.max(1, (int) Math.ceil(Math.abs(delta) / (Math.PI / 2)));
            double step = delta / segments;
            double theta = start;
            for (int k = 0; k < segments; k++) {
                double t2 = theta + step;
                double alpha = Math.sin(step) * (Math.sqrt(4 + 3 * Math.tan(step / 2) * Math.tan(step / 2)) - 1) / 3;
                double cosT = Math.cos(theta), sinT = Math.sin(theta);
                double cosT2 = Math.cos(t2), sinT2 = Math.sin(t2);
                // Endpoint of this segment.
                double ex = ccx + rx * cosT2 * cosPhi - ry * sinT2 * sinPhi;
                double ey = ccy + rx * cosT2 * sinPhi + ry * sinT2 * cosPhi;
                // Control points via derivatives at theta / t2.
                double c1x = cx + alpha * (-rx * sinT * cosPhi - ry * cosT * sinPhi);
                double c1y = cy + alpha * (-rx * sinT * sinPhi + ry * cosT * cosPhi);
                double c2x = ex + alpha * (rx * sinT2 * cosPhi + ry * cosT2 * sinPhi);
                double c2y = ey + alpha * (rx * sinT2 * sinPhi - ry * cosT2 * cosPhi);
                path.cubicTo((float) c1x, (float) c1y, (float) c2x, (float) c2y, (float) ex, (float) ey);
                cx = ex; cy = ey;
                theta = t2;
            }
            cx = x2; cy = y2;
        }

        private double angle(double ux, double uy, double rx, double ry) {
            double ex = ux / rx, ey = uy / ry;
            double len = Math.hypot(ex, ey);
            double a = Math.acos(Math.max(-1, Math.min(1, ex / len)));
            if (ey < 0) a = -a;
            return a;
        }

        private boolean isCommand(char c) {
            return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
        }

        private void skipSeparators() {
            while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == ',' || s.charAt(i) == '\n'
                    || s.charAt(i) == '\t' || s.charAt(i) == '\r')) i++;
        }

        private double num() {
            skipSeparators();
            int start = i;
            if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
            boolean dotSeen = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') { i++; continue; }
                if (c == '.' && !dotSeen) { dotSeen = true; i++; continue; }
                break;
            }
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                int save = i;
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
                boolean any = false;
                while (i < s.length() && Character.isDigit(s.charAt(i))) { i++; any = true; }
                if (!any) i = save;
            }
            if (start == i) return 0;
            try {
                return Double.parseDouble(s.substring(start, i));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
    }
}
