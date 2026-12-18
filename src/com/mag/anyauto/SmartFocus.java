package com.mag.anyauto;

import java.util.Collections;
import java.util.List;

/** Selection in virtual display coordinates. No accessibility nodes or text leave the scanner. */
final class SmartFocus {
    enum Status { READY, BUSY, MISSING, BLOCKED, EMPTY }

    static final class Frame {
        final int window;
        final List<FocusTarget> boxes;
        final Status status;

        Frame(int window, List<FocusTarget> boxes) {
            this.window = window;
            this.boxes = boxes;
            status = boxes.isEmpty() ? Status.EMPTY : Status.READY;
        }

        Frame(Status status) {
            this.status = status;
            window = -1;
            boxes = Collections.emptyList();
        }

        FocusTarget match(FocusTarget target) {
            for (FocusTarget t : boxes) if (t.sameBox(target)) return t;
            return null;
        }

        boolean sameLayout(Frame other) {
            if (status != Status.READY || window != other.window || boxes.size() != other.boxes.size())
                return false;
            for (int i = 0; i < boxes.size(); i++) {
                if (!boxes.get(i).sameBox(other.boxes.get(i))) return false;
            }
            return true;
        }
    }

    private int failures;
    private Frame frame;
    private FocusTarget selected;

    FocusTarget selected() { return selected; }

    void clear() {
        selected = null;
        frame = null;
        failures = 0;
    }

    boolean canTap(Frame fresh) {
        return selected != null && frame.sameLayout(fresh);
    }

    // The car may still deliver an action from a previous template.
    final class Confirmation {
        private final FocusTarget target = selected;
        private final long expires;

        private Confirmation(long now) {
            expires = now + 20_000;
        }

        boolean valid(Frame fresh, long now) {
            return now < expires && target == selected && canTap(fresh);
        }
    }

    Confirmation hold(Frame fresh, long now) {
        return canTap(fresh) ? new Confirmation(now) : null;
    }

    // Retain the outline during a brief read failure, never permission to tap old coordinates.
    boolean retry(Status status) {
        if (status == Status.BLOCKED || status == Status.MISSING) selected = null;
        if (++failures <= 2) return true;
        selected = null;
        return false;
    }

    static boolean searchShape(FocusTarget t, int width, int height) {
        int w = t.right - t.left, h = t.bottom - t.top;
        // Landscape Amap puts search in a side panel (370 of 800 px on the DHU).
        boolean panel = width > height && t.y() <= height / 3
                && w >= width / 3 && (t.left <= width / 8 || t.right >= width * 7 / 8);
        return t.y() <= height * 3 / 5 && (w >= width / 2 || panel)
                && w >= 4 * h && h <= height / 4;
    }

    FocusTarget update(Frame fresh, int x, int y, int dx, int dy) {
        if (fresh.status != Status.READY) throw new IllegalArgumentException("No controls");
        failures = 0;
        FocusTarget current = frame != null && frame.window == fresh.window ? fresh.match(selected) : null;
        if (current == null) {
            long distance = Long.MAX_VALUE;
            for (FocusTarget t : fresh.boxes) {
                long a = t.x() - x, b = t.y() - y;
                if (a * a + b * b < distance) {
                    distance = a * a + b * b;
                    current = t;
                }
            }
        }
        if (dx != 0 || dy != 0) {
            FocusTarget next = FocusTarget.next(fresh.boxes, current.x(), current.y(), dx, dy);
            if (next != null) current = next;
        }
        frame = fresh;
        selected = current;
        return selected;
    }
}
