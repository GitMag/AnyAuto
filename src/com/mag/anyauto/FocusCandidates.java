package com.mag.anyauto;

import java.util.ArrayList;
import java.util.List;

/** One scan, frontmost siblings first. Only geometry survives the accessibility traversal. */
final class FocusCandidates {
    final List<FocusTarget> boxes = new ArrayList<>();
    private final List<FocusTarget> covers = new ArrayList<>();
    private final int width, height, thin, compact;
    private final boolean amap;

    FocusCandidates(int width, int height, int dpi, boolean amap) {
        this.width = width;
        this.height = height;
        this.amap = amap;
        thin = Math.max(1, 18 * dpi / 160);
        compact = Math.max(1, 64 * dpi / 160);
    }

    static boolean actionable(boolean clickable, boolean clickAction, boolean editable,
                              boolean scrollable) {
        return editable || (clickable && clickAction && !scrollable);
    }

    // A clipped list row or a drag handle can report CLICK even when only a sliver is
    // visible. Don't apply this heuristic to editors or controls with a button role.
    private boolean strip(FocusTarget b) {
        int w = b.right - b.left, h = b.bottom - b.top;
        return !b.editor && ((h < thin && (w >= 6 * h || b.top == 0 || b.bottom == height))
                || (w < thin && (h >= 6 * w || b.left == 0 || b.right == width)));
    }

    // Each node records the number of frontmost controls before descending. Earlier
    // siblings can block its tap point, while its own children must not mask it yet.
    int begin(FocusTarget box, boolean button) {
        if (!button && strip(box)) return -1;
        for (FocusTarget cover : covers) {
            if (cover.contains(box.x(), box.y())) return -1;
        }
        return boxes.size();
    }

    // An actionable toolbar still shields the underlying list after its contents
    // replace the toolbar itself. Never synthesize taps by splitting a rectangle.
    void finish(int start, FocusTarget box) {
        if (start < 0) return;
        covers.add(box);
        int children = boxes.size() - start;
        if (children == 0) {
            boxes.add(box);
            return;
        }
        // A small button with a single centred icon or caption gets one full hit box.
        FocusTarget child = boxes.get(start);
        if (children == 1 && !child.editor && ((box.editor && child.contains(box.x(), box.y()))
                || compactButton(box, child))) {
            boxes.set(start, box);
            return;
        }
        // Keep a real input (or Amap's search surface) next to its edge buttons.
        if (!box.editor && !(amap && SmartFocus.searchShape(box, width, height))) return;
        for (int i = start; i < boxes.size(); i++) {
            FocusTarget t = boxes.get(i);
            if (t.editor || t.contains(box.x(), box.y())) return;
        }
        boxes.add(box);
    }

    private boolean compactButton(FocusTarget b, FocusTarget child) {
        int w = b.right - b.left, h = b.bottom - b.top;
        return w <= compact && h <= compact && child.left >= b.left && child.right <= b.right
                && child.top >= b.top && child.bottom <= b.bottom
                && Math.abs(b.x() - child.x()) * 4 <= w && Math.abs(b.y() - child.y()) * 3 <= h;
    }
}
