package com.mag.anyauto;

import java.util.List;

public class FocusCandidatesTest {
    public static void main(String[] args) {
        assert !FocusCandidates.actionable(true, false, false, false);
        assert !FocusCandidates.actionable(false, true, false, false);
        assert !FocusCandidates.actionable(true, true, false, true);
        assert FocusCandidates.actionable(true, true, false, false);
        assert FocusCandidates.actionable(false, false, true, true);
        toolbar(false);
        toolbar(true);
        editor();
        stripsAndIcons();
        routePreview();
        System.out.println("Focus candidate tests passed");
    }

    private static void leaf(FocusCandidates c, FocusTarget box) {
        c.finish(c.begin(box, false), box);
    }

    private static void stripsAndIcons() {
        FocusCandidates c = new FocusCandidates(800, 400, 160, false);
        leaf(c, new FocusTarget(28, 385, 384, 400));
        leaf(c, new FocusTarget(12, 158, 400, 173));
        leaf(c, new FocusTarget(788, 50, 800, 170));
        assert c.boxes.isEmpty();
        FocusTarget button = new FocusTarget(161, 330, 201, 370);
        int start = c.begin(button, false);
        leaf(c, new FocusTarget(171, 331, 191, 351));
        c.finish(start, button);
        leaf(c, new FocusTarget(161, 330, 201, 370));
        assert c.boxes.size() == 1 && c.boxes.get(0).sameBox(button);
        FocusTarget small = new FocusTarget(28, 385, 384, 400);
        c.finish(c.begin(small, true), small);
        leaf(c, new FocusTarget(12, 158, 400, 173, true));
        assert c.boxes.size() == 3;
    }

    private static void routePreview() {
        FocusCandidates c = new FocusCandidates(800, 400, 160, false);
        FocusTarget nav = new FocusTarget(209, 326, 377, 374);
        leaf(c, nav);
        FocusTarget more = new FocusTarget(156, 325, 201, 374);
        int start = c.begin(more, false);
        leaf(c, new FocusTarget(156, 354, 201, 368));
        c.finish(start, more);
        leaf(c, new FocusTarget(28, 385, 384, 400));
        leaf(c, new FocusTarget(410, 345, 479, 381));
        SmartFocus focus = new SmartFocus();
        SmartFocus.Frame frame = new SmartFocus.Frame(1, c.boxes);
        assert focus.update(frame, nav.x(), nav.y(), 0, 1) == nav;
        assert focus.update(frame, nav.x(), nav.y(), -1, 0) == more;
        assert !focus.canTap(new SmartFocus.Frame(SmartFocus.Status.BUSY));
    }

    // DHU 800x400. Each button has several clickable wrappers. The bottom sheet's
    // underlying rows extend behind the fixed toolbar and into the strip below it.
    private static void toolbar(boolean amap) {
        FocusCandidates c = new FocusCandidates(800, 400, 160, amap);
        FocusTarget toolbar = new FocusTarget(29, 320, 383, 380);
        int bar = c.begin(toolbar, false);
        FocusTarget route = new FocusTarget(297, 330, 373, 370);
        FocusTarget nav = new FocusTarget(213, 330, 289, 370);
        FocusTarget pairBox = new FocusTarget(213, 330, 373, 370);
        int pair = c.begin(pairBox, false);
        for (FocusTarget button : List.of(route, nav)) {
            int start = c.begin(button, false);
            c.finish(start, button);
            c.finish(start, new FocusTarget(button.left, 330, button.right, 370));
            c.finish(start, new FocusTarget(button.left, 330, button.right, 370));
        }
        c.finish(pair, pairBox);
        FocusTarget groupBox = new FocusTarget(41, 330, 201, 370);
        int group = c.begin(groupBox, false);
        for (int x : new int[]{161, 121, 81, 41}) {
            FocusTarget button = new FocusTarget(x, 330, x + 40, 370);
            int start = c.begin(button, false);
            c.finish(start, new FocusTarget(x, 330, x + 40, 370));
            c.finish(start, new FocusTarget(x, 330, x + 40, 370));
        }
        c.finish(group, groupBox);
        c.finish(bar, toolbar);
        leaf(c, new FocusTarget(179, 319, 243, 360));
        leaf(c, new FocusTarget(263, 319, 295, 360));
        assert c.boxes.size() == 6;
        // Nearer diagonals would win the old scoring, even on the way back from Route.
        leaf(c, new FocusTarget(12, 360, 400, 400));
        leaf(c, new FocusTarget(257, 362, 384, 400));
        int[] centers = {61, 101, 141, 181, 251, 335};
        for (int i = 1; i < centers.length; i++) {
            FocusTarget a = FocusTarget.next(c.boxes, centers[i - 1], 350, 1, 0);
            FocusTarget b = FocusTarget.next(c.boxes, centers[i], 350, -1, 0);
            assert a.x() == centers[i] && a.y() == 350;
            assert b.x() == centers[i - 1] && b.y() == 350;
        }
        assert FocusTarget.next(c.boxes, 335, 350, -1, 0) == nav;
        assert FocusTarget.next(c.boxes, 251, 350, 1, 0) == route;
    }

    private static void editor() {
        FocusCandidates c = new FocusCandidates(800, 400, 160, true);
        FocusTarget mic = new FocusTarget(345, 65, 378, 96);
        FocusTarget search = new FocusTarget(20, 54, 390, 107);
        int start = c.begin(search, false);
        leaf(c, mic);
        c.finish(start, search);
        assert c.boxes.size() == 2 && c.boxes.contains(search) && c.boxes.contains(mic);
        assert FocusTarget.next(c.boxes, search.x(), search.y(), 1, 0) == mic;
        FocusTarget field = new FocusTarget(20, 150, 360, 200, true);
        start = c.begin(field, false);
        c.finish(start, field);
        c.finish(start, new FocusTarget(20, 150, 360, 200));
        assert c.boxes.size() == 3 && c.boxes.contains(field);
    }
}
