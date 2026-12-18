package com.mag.anyauto;

import java.util.List;

/** A visible hit box in virtual display pixels. No text or view references leave the scanner. */
final class FocusTarget {
    final int left, top, right, bottom;

    final boolean editor;

    FocusTarget(int l, int t, int r, int b) {
        this(l, t, r, b, false);
    }

    FocusTarget(int l, int t, int r, int b, boolean editor) {
        this.editor = editor;
        left = l;
        top = t;
        right = r;
        bottom = b;
    }

    int x() { return (left + right) / 2; }
    int y() { return (top + bottom) / 2; }

    boolean contains(int x, int y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    boolean sameBox(FocusTarget other) {
        return other != null && editor == other.editor && left == other.left && top == other.top
                && right == other.right && bottom == other.bottom;
    }

    // Prefer the current row/column. A wide search box directly above a button should be
    // reachable even if its centre is off to one side. Never wrap around a map edge.
    static FocusTarget next(List<FocusTarget> targets, int x, int y, int dx, int dy) {
        FocusTarget best = null;
        boolean aligned = false;
        double score = Double.POSITIVE_INFINITY;
        for (FocusTarget t : targets) {
            if (t.contains(x, y)) continue;
            int ahead = (t.x() - x) * dx + (t.y() - y) * dy;
            if (ahead <= 0) continue;
            int gap = dx != 0 ? Math.max(t.top - y, y - t.bottom + 1)
                    : Math.max(t.left - x, x - t.right);
            int offset = Math.abs(dx != 0 ? t.y() - y : t.x() - x);
            // A near diagonal in the row behind a toolbar must not beat its next button.
            // A wide row's centre may point into the gutter between two buttons.
            // Allow a small horizontal miss for vertical moves only, without
            // expanding the actual hit boxes or favouring a distant side column.
            int tolerance = dy == 0 ? 0 : Math.min(t.right - t.left, 2 * (t.bottom - t.top)) / 8;
            boolean inLine = gap <= tolerance;
            if (gap > ahead || (aligned && !inLine)) continue;
            double cost = ahead + 2.5 * Math.max(0, gap) + 0.25 * offset;
            if (best == null || (inLine && !aligned) || cost < score
                    || (dy != 0 && cost == score && t.left < best.left)) {
                best = t;
                aligned = inLine;
                score = cost;
            }
        }
        return best;
    }
}
