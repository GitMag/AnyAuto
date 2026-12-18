package com.mag.anyauto;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.mag.anyauto.SmartFocus.Frame;
import com.mag.anyauto.SmartFocus.Status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** On-demand hit testing for the active app on the virtual display. */
public final class SmartFocusService extends AccessibilityService {
    private static volatile SmartFocusService active;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private Future<Frame> pending;

    @Override protected void onServiceConnected() {
        active = this;
        Mirror.focusChanged();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        if (active == this) {
            active = null;
            Mirror.focusChanged();
        }
        reader.shutdownNow();
        super.onDestroy();
    }

    static SmartFocusService current() { return active; }

    // Called only from the pointer worker. Never block it indefinitely on another app, or
    // queue up obsolete queries when a view provider is unresponsive.
    synchronized Frame targets(String pkg, int id, int width, int height, int dpi) {
        if (pkg == null || id <= Display.DEFAULT_DISPLAY || Build.VERSION.SDK_INT < 30 || active != this
                || (pending != null && !pending.isDone())) return new Frame(Status.BUSY);
        try {
            pending = reader.submit(() -> scan(pkg, id, width, height, dpi));
            return pending.get(Scan.TIME_MS + 60, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException
                | java.util.concurrent.RejectedExecutionException ignored) {
            // The caller retries briefly without treating a timeout as a missing window.
        }
        return new Frame(Status.BUSY);
    }

    private Frame scan(String pkg, int id, int width, int height, int dpi) {
        android.util.SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
        List<AccessibilityWindowInfo> windows = all.get(id);
        if (windows == null) return new Frame(Status.MISSING);
        // Topmost application window only. Never select a button behind a dialog or keyboard.
        for (AccessibilityWindowInfo w : windows) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD
                    || w.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)
                return new Frame(Status.BLOCKED);
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null) return new Frame(Status.BUSY);
            if (!pkg.equals(String.valueOf(root.getPackageName())) || root.isPassword())
                return new Frame(Status.BLOCKED);
            Scan scan = new Scan(pkg, width, height, dpi);
            scan.visit(root, 0);
            if (scan.incomplete) return new Frame(Status.BUSY);
            if (scan.protectedContent) return new Frame(Status.BLOCKED);
            return new Frame(w.getId(), scan.targets.boxes);
        }
        return new Frame(Status.MISSING);
    }

    private static final class Scan {
        final String pkg;
        final int width, height, minSize;
        final FocusCandidates targets;
        static final int TIME_MS = 260;
        final long until = SystemClock.uptimeMillis() + TIME_MS;
        int remaining = 3200;
        boolean incomplete, protectedContent;

        Scan(String pkg, int width, int height, int dpi) {
            this.pkg = pkg;
            this.width = width;
            this.height = height;
            targets = new FocusCandidates(width, height, dpi, "com.autonavi.minimap".equals(pkg));
            minSize = Math.max(1, 12 * dpi / 160);
        }

        void visit(AccessibilityNodeInfo node, int depth) {
            if (node.isPassword() || !pkg.equals(String.valueOf(node.getPackageName()))) {
                protectedContent = true;
                return;
            }
            if (depth > 64) {
                incomplete = true;
                return;
            }
            FocusTarget box = null;
            if (node.isVisibleToUser() && node.isEnabled() && FocusCandidates.actionable(
                    node.isClickable(), node.getActionList().contains(
                            AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK),
                    node.isEditable(), node.isScrollable())) {
                Rect r = new Rect();
                node.getBoundsInScreen(r);
                if (r.intersect(0, 0, width, height) && r.width() >= minSize && r.height() >= minSize
                        && r.width() * (long) r.height() < width * (long) height / 3) {
                    box = new FocusTarget(r.left, r.top, r.right, r.bottom, node.isEditable());
                }
            }
            int count = node.getChildCount();
            String role = String.valueOf(node.getClassName());
            int start = box == null ? -1 : targets.begin(box, node.isCheckable()
                    || "android.widget.Button".equals(role)
                    || "android.widget.ImageButton".equals(role));
            if (count > 0) visitChildren(node, count, depth);
            if (start >= 0 && !incomplete) targets.finish(start, box);
        }

        private void visitChildren(AccessibilityNodeInfo node, int count, int depth) {
            List<AccessibilityNodeInfo> children = new ArrayList<>(Math.min(count, 32));
            for (int i = 0; i < count; i++) {
                if (--remaining < 0 || SystemClock.uptimeMillis() >= until) {
                    incomplete = true;
                    return;
                }
                AccessibilityNodeInfo child = Build.VERSION.SDK_INT >= 33
                        ? node.getChild(i, AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_HYBRID
                                | AccessibilityNodeInfo.FLAG_PREFETCH_UNINTERRUPTIBLE)
                        : node.getChild(i);
                if (child == null) {
                    incomplete = true;
                    return;
                }
                children.add(child);
            }
            // Higher drawing order is in front. On ties the last child is normally on top.
            if (count > 1) children.sort((a, b) -> Integer.compare(a.getDrawingOrder(), b.getDrawingOrder()));
            for (int i = count - 1; i >= 0; i--) {
                visit(children.get(i), depth + 1);
                if (incomplete) return;
            }
        }
    }
}
