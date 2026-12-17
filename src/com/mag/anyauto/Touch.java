package com.mag.anyauto;

import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;

/**
 * Turns the car's surface gestures back into touch streams for the virtual display.
 *
 * <p>Android Auto does not pass raw touches to a navigation app: it runs its own gesture
 * detector and calls {@code SurfaceCallback} with a tap position, scroll <i>distances</i>
 * (previous minus current, as {@code GestureDetector}), a fling velocity and pinch steps, but no
 * finger position for drags. So:
 * <ul>
 * <li><b>tap</b>: down and up at the point, {@value #TAP_MS} ms apart;</li>
 * <li><b>scroll</b>: one finger put down at the centre of the visible area, first moved past the
 *     touch slop in the scroll direction (views subtract the slop, so no distance is lost), then
 *     by every distance; lifted {@value #DRAG_END_MS} ms after the last step, or at the edge of
 *     the display (the next step starts a new drag from the centre);</li>
 * <li><b>fling</b>: a few fast moves at the given velocity, then up, so the app's VelocityTracker
 *     sees the fling;</li>
 * <li><b>scale</b>: two fingers either side of the focus, never closer than {@value #PINCH_MIN_DP} dp
 *     (apps ignore a pinch narrower than 27 mm, which is 170 dp on a virtual display), first
 *     moved past the apps' span slop in the pinch's direction (Android's is 16 dp; nothing is
 *     zoomed by it), then apart or together by each factor. A pinch that spreads starts with the
 *     fingers close, one that closes starts with them up to {@value #PINCH_MAX_DP} dp apart (no
 *     wider, so both stay on what is under the focus: each finger goes to the view under it),
 *     along whichever line through the focus has the most room. Where they can't go further (the
 *     narrowest or widest gap, the edge of the display) they lift and grip again, as a hand
 *     would, and zoom on after {@value #PINCH_GRIP_MS} ms. A big step (a double tap's) is spread
 *     over a few frames. Scrolls and flings that come with a pinch are left out, since its focus
 *     already moves the fingers. Lifted {@value #PINCH_END_MS} ms after the last step.</li>
 * </ul>
 * Everything runs on the handler's thread, in order; each new gesture first ends the one before.
 */
public final class Touch {
    interface Sink {
        /** Takes the event (and recycles it). */
        void inject(MotionEvent e);
    }

    static final long TAP_MS = 40;
    static final long DRAG_END_MS = 150;
    static final long PINCH_END_MS = 200;
    private static final long FLING_STEP_MS = 8;
    private static final int FLING_STEPS = 4;

    static final int PINCH_MIN_DP = 200;
    // the fingers stay near the focus, on what is to be zoomed: past this, they grip again
    static final int PINCH_MAX_DP = 480;
    // the fingers stay this far inside the display, more at the top and bottom (toolbars, bars)
    private static final float PINCH_EDGE_X_DP = 24, PINCH_EDGE_Y_DP = 64;
    private static final float PINCH_SLOP_DP = 24;  // first move, past the apps' span slop
    private static final float PINCH_SLOP_PART = 0.06f; // or this part of the gap (Flutter: 5 %)
    private static final double PINCH_FRAME_STEP = Math.log(1.08); // most zoom per frame
    private static final long PINCH_FRAME_MS = 8;
    // a new grip's first move reaches the app in a frame of its own: the app's pinch starts with
    // the last move of that frame, so a zoom step in the same frame would be lost
    static final long PINCH_GRIP_MS = 50;
    // a display too small for the fingers: after this many grips without any zoom, the rest is dropped
    private static final int PINCH_DRY_GRIPS = 3;
    // a finger held still this long lifts without a fling (VelocityTracker forgets after 40 ms)
    private static final long HOLD_MS = 48;
    // the lines the pinch fingers can lie on: across, down, the two diagonals
    private static final float D = (float) Math.sqrt(0.5);
    private static final float[][] LINES = {{1, 0}, {0, 1}, {D, D}, {D, -D}};

    private static final int IDLE = 0, TAP = 1, DRAG = 2, PINCH = 3;

    private final Handler h;
    private final Sink sink;
    private int width = 1, height = 1;
    private float dp = 1, slop = 10, cx, cy; // px per dp; slop in px; centre of the visible area
    private int mode = IDLE;
    private int gen; // gesture number, so stale fling steps stop
    private long downTime;
    private float x, y;     // the tap/drag finger
    // pinch: the fingers lie on the line (ux, uy) through the focus (fx, fy), moved by (ox, oy)
    // when the focus is too near a corner for them, gap apart
    private float fx, fy, ox, oy, ux = 1, uy, gap;
    private double pending; // log of the zoom not yet passed on
    private int dry;        // grips in a row that left the fingers no room to zoom
    private int dir = 1;    // the pinch's direction: 1 apart, -1 together
    private long lastScale = -PINCH_END_MS;
    private long holdUntil; // a drag finger stays still until then, then the pinch starts
    private long zoomAt;    // a new grip zooms from then on
    private final Runnable end = this::endNow;
    private final Runnable pump = this::pump;
    private final MotionEvent.PointerProperties[] props = {new MotionEvent.PointerProperties(),
            new MotionEvent.PointerProperties()};
    private final MotionEvent.PointerCoords[] coords = {new MotionEvent.PointerCoords(),
            new MotionEvent.PointerCoords()};

    Touch(Handler h, Sink sink) {
        this.h = h;
        this.sink = sink;
        for (int i = 0; i < 2; i++) {
            props[i].id = i;
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i].pressure = 1;
            coords[i].size = 1;
        }
    }

    /** Display size and dpi, and the part of it the car does not cover with its own buttons. */
    void area(int w, int hgt, int dpi, Rect visible) {
        h.post(() -> {
            endNow();
            width = Math.max(1, w);
            height = Math.max(1, hgt);
            dp = dpi / 160f;
            slop = 10f * dp; // a bit over ViewConfiguration's 8 dp touch slop
            Rect r = visible != null && !visible.isEmpty() ? visible : new Rect(0, 0, width, height);
            cx = clampX(r.exactCenterX());
            cy = clampY(r.exactCenterY());
        });
    }

    public void click(float px, float py) {
        h.post(() -> {
            endNow();
            x = clampX(px);
            y = clampY(py);
            begin(TAP);
            h.postDelayed(end, TAP_MS);
        });
    }

    public void scroll(float dx, float dy) {
        h.post(() -> {
            // Android Auto can scroll by the focus of a pinch: the pinch already moves with it
            if (pinchSteps()) return;
            if (mode != DRAG) startDrag(-dx, -dy);
            h.removeCallbacks(end);
            if (moveBy(-dx, -dy)) endNow();
            else h.postDelayed(end, DRAG_END_MS);
        });
    }

    public void fling(float vx, float vy) {
        h.post(() -> {
            if (pinchSteps()) return; // the last finger leaving a pinch
            if (mode != DRAG) startDrag(vx, vy);
            h.removeCallbacks(end);
            flingStep(gen, vx, vy, 0);
        });
    }

    public void scale(float focusX, float focusY, float factor) {
        h.post(() -> {
            if (!(factor > 0) || Float.isInfinite(factor)) return;
            long now = SystemClock.uptimeMillis();
            if (mode != PINCH && now - lastScale > PINCH_END_MS) pending = 0; // a new pinch
            lastScale = now;
            fx = clampX(focusX);
            fy = clampY(focusY);
            pending += Math.log(factor);
            if (mode != PINCH && Math.abs(pending) < 1e-4) return; // no zoom yet: a drag goes on
            h.removeCallbacks(end);
            if (mode == DRAG) {
                // the two fingers' first moves came as scrolls: the drag finger stops (and any
                // fling steps with it), lifts once it has been still long enough, then the pinch
                if (holdUntil == 0) {
                    holdUntil = now + HOLD_MS;
                    gen++;
                }
            } else if (mode == TAP) {
                endNow();
            }
            pump();
        });
    }

    /**
     * One mouse-wheel event at (x, y): {@code v} notches vertically (positive scrolls up, as
     * {@code AXIS_VSCROLL}) and {@code h} horizontally (positive scrolls right). Views scroll by
     * their own wheel step, about 64 dp a notch. Unlike a drag, it can't turn into a tap.
     */
    static MotionEvent wheel(float x, float y, float v, float h) {
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties()};
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords()};
        pc[0].x = x;
        pc[0].y = y;
        pc[0].setAxisValue(MotionEvent.AXIS_VSCROLL, v);
        pc[0].setAxisValue(MotionEvent.AXIS_HSCROLL, h);
        long now = SystemClock.uptimeMillis();
        return MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, pp, pc, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0);
    }

    /** Lifts any finger now (e.g. when the surface goes away). */
    public void cancel() {
        h.post(this::endNow);
    }

    // ------------------------------------------------------------------ handler thread only

    /**
     * A pinch is down, or about to be (its first moves came as a drag, now held still), and the
     * car still sends steps for it. Once those stop, a scroll is a new finger: it ends the pinch,
     * even one with zoom left to pass on.
     */
    private boolean pinchSteps() {
        return (mode == PINCH || holdUntil != 0)
                && SystemClock.uptimeMillis() - lastScale < PINCH_END_MS;
    }

    private void startDrag(float dirX, float dirY) {
        endNow();
        x = cx;
        y = cy;
        begin(DRAG);
        float len = (float) Math.hypot(dirX, dirY);
        if (len > 0) moveBy(dirX / len * slop, dirY / len * slop);
    }

    private void flingStep(int g, float vx, float vy, int i) {
        if (g != gen || mode != DRAG) return;
        float dt = FLING_STEP_MS / 1000f;
        if (moveBy(vx * dt, vy * dt) || i + 1 >= FLING_STEPS) {
            endNow();
        } else {
            h.postDelayed(() -> flingStep(g, vx, vy, i + 1), FLING_STEP_MS);
        }
    }

    /** Moves the drag finger; true when it hit the display edge. */
    private boolean moveBy(float dx, float dy) {
        float nx = x + dx, ny = y + dy;
        x = clampX(nx);
        y = clampY(ny);
        emit1(MotionEvent.ACTION_MOVE);
        return x != nx || y != ny;
    }

    /** Passes on the zoom that is waiting, at most a frame's worth now and the rest frame by frame. */
    private void pump() {
        h.removeCallbacks(pump);
        if (holdUntil != 0) {
            if (SystemClock.uptimeMillis() < holdUntil) {
                h.postAtTime(pump, holdUntil);
                return;
            }
            holdUntil = 0;
            lift();
        }
        if (mode != PINCH) {
            if (Math.abs(pending) < 1e-4) return; // no zoom left, so no direction to grip for
            dir = pending > 0 ? 1 : -1;
            grip();
        }
        h.removeCallbacks(end);
        h.postDelayed(end, PINCH_END_MS);
        if (SystemClock.uptimeMillis() < zoomAt) {
            h.postAtTime(pump, zoomAt);
            return;
        }
        double step = Math.max(-PINCH_FRAME_STEP, Math.min(PINCH_FRAME_STEP, pending));
        pending -= step;
        zoom(step);
        if (Math.abs(pending) > 1e-6) h.postDelayed(pump, PINCH_FRAME_MS);
        else pending = 0;
    }

    /**
     * Moves the pinch fingers to the focus and changes their gap by e^step; where they can't go
     * that far, as far as they can, then they lift and grip again, and the rest waits for the
     * new grip.
     */
    private void zoom(double step) {
        float want = (float) (gap * Math.exp(step));
        float room = Math.min(maxGap(), room(fx + ox, fy + oy, ux, uy)), min = minGap();
        if (want >= min && want <= room) {
            gap = want;
            dry = 0;
            emit2(MotionEvent.ACTION_MOVE);
            return;
        }
        float edge = want > room ? room : min;
        if (want > room ? edge > gap : edge < gap) {
            step -= Math.log(edge / gap);
            gap = edge;
            dry = 0;
            emit2(MotionEvent.ACTION_MOVE);
        } else if (++dry >= PINCH_DRY_GRIPS) {
            dry = 0;
            pending = 0;
            return;
        }
        if (step > 0) dir = 1;
        else if (step < 0) dir = -1;
        lift();
        grip();
        pending += step;
    }

    /**
     * Puts two fingers down around the focus: close together for a pinch that spreads, wide apart
     * for one that closes, on the line with the most room (of those the display is long enough
     * for); then moves them past the apps' span slop, so the app's pinch starts there and every
     * step after {@link #zoomAt} zooms it.
     */
    private void grip() {
        float best = -1, max = maxGap(), min = minGap();
        // a line the display is too short for leaves the fingers no room to zoom: they would lift
        // and grip again for ever (across always has room: minGap is at most a third of it)
        float need = (min + Math.max(PINCH_SLOP_DP * dp, PINCH_SLOP_PART * min)) * 1.5f;
        for (float[] l : LINES) {
            if (best >= 0 && widest(l[0], l[1]) < need) continue;
            float r = Math.min(max, room(fx, fy, l[0], l[1]));
            if (r > best * 1.1f) { // across, unless another line has clearly more room
                best = r;
                ux = l[0];
                uy = l[1];
            }
        }
        float widest = widest(ux, uy);
        float down = dir > 0 ? min : Math.min(widest, Math.max(best, min * 1.5f));
        float pre = Math.max(PINCH_SLOP_DP * dp, PINCH_SLOP_PART * down);
        // room for the fingers to move: half as far again when spreading, down to the narrowest
        // gap when closing; near a corner, or over a bar at the top or bottom, the fingers'
        // middle moves inward to make it
        float reach = Math.min(widest, dir > 0 ? (down + pre) * 1.5f : down);
        float ex = PINCH_EDGE_X_DP * dp, ey = PINCH_EDGE_Y_DP * dp;
        float hx = Math.abs(ux) * reach / 2, hy = Math.abs(uy) * reach / 2;
        ox = fit(fx, ex + hx, width - 1 - ex - hx) - fx;
        oy = fit(fy, ey + hy, height - 1 - ey - hy) - fy;
        gen++;
        mode = PINCH;
        downTime = SystemClock.uptimeMillis();
        gap = down;
        place();
        send(MotionEvent.ACTION_DOWN, 1);
        emit2(MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT));
        gap = down + dir * pre;
        emit2(MotionEvent.ACTION_MOVE);
        zoomAt = downTime + PINCH_GRIP_MS;
    }

    /** The widest gap two fingers centred on (px, py) can have on the line (vx, vy). */
    private float room(float px, float py, float vx, float vy) {
        float ex = PINCH_EDGE_X_DP * dp, ey = PINCH_EDGE_Y_DP * dp, r = Float.MAX_VALUE;
        if (vx != 0) r = Math.min(r, Math.min(px - ex, width - 1 - ex - px) / Math.abs(vx));
        if (vy != 0) r = Math.min(r, Math.min(py - ey, height - 1 - ey - py) / Math.abs(vy));
        return Math.max(0, 2 * r);
    }

    /** The widest gap the display has on the line (vx, vy). */
    private float widest(float vx, float vy) {
        return room((width - 1) / 2f, (height - 1) / 2f, vx, vy);
    }

    /** The narrowest gap: apps' minimum scaling span with a margin (less on a tiny display). */
    private float minGap() {
        return Math.min(PINCH_MIN_DP * dp, widest(1, 0) / 3);
    }

    /** The widest gap a grip spreads to. */
    private float maxGap() {
        return Math.max(PINCH_MAX_DP * dp, minGap() * 2);
    }

    private static float fit(float v, float lo, float hi) {
        return lo > hi ? (lo + hi) / 2 : Math.max(lo, Math.min(hi, v));
    }

    private void begin(int m) {
        gen++;
        mode = m;
        downTime = SystemClock.uptimeMillis();
        emit1(MotionEvent.ACTION_DOWN);
    }

    /** Ends the gesture: lifts any finger, drops a zoom still waiting. */
    private void endNow() {
        h.removeCallbacks(end);
        h.removeCallbacks(pump);
        pending = 0;
        holdUntil = 0;
        lift();
    }

    private void lift() {
        if (mode == PINCH) {
            emit2(MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT));
            emit1(MotionEvent.ACTION_UP, coords[0].x, coords[0].y);
        } else if (mode != IDLE) {
            emit1(MotionEvent.ACTION_UP);
        }
        mode = IDLE;
        gen++;
    }

    private void emit1(int action) {
        emit1(action, x, y);
    }

    private void emit1(int action, float px, float py) {
        coords[0].x = clampX(px);
        coords[0].y = clampY(py);
        send(action, 1);
    }

    private void emit2(int action) {
        place();
        send(action, 2);
    }

    /** The pinch fingers' coordinates: gap apart on the line through the (moved) focus. */
    private void place() {
        float mx = fx + ox, my = fy + oy, hx = ux * gap / 2, hy = uy * gap / 2;
        coords[0].x = clampX(mx - hx);
        coords[0].y = clampY(my - hy);
        coords[1].x = clampX(mx + hx);
        coords[1].y = clampY(my + hy);
    }

    private void send(int action, int pointers) {
        MotionEvent e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, pointers,
                props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        sink.inject(e);
    }

    private float clampX(float v) {
        return Math.max(0, Math.min(width - 1, v));
    }

    private float clampY(float v) {
        return Math.max(0, Math.min(height - 1, v));
    }
}
