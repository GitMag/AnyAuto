package com.mag.anyauto;

import com.mag.anyauto.SmartFocus.Frame;
import com.mag.anyauto.SmartFocus.Status;

import java.util.List;

public class SmartFocusTest {
    private static final FocusTarget left = new FocusTarget(10, 20, 50, 60);
    private static final FocusTarget right = new FocusTarget(60, 20, 100, 60);
    private static final Frame page = new Frame(7, List.of(left, right));
    private static final Frame copy = new Frame(7, List.of(
            new FocusTarget(10, 20, 50, 60), new FocusTarget(60, 20, 100, 60)));

    public static void main(String[] args) {
        SmartFocus focus = new SmartFocus();
        assert !focus.canTap(page);
        assert focus.hold(page, 0) == null;
        assert focus.update(page, 32, 40, 0, 0) == left;
        assert focus.update(page, 32, 40, 1, 0) == right;
        assert focus.update(page, 80, 40, 1, 0) == right; // no wrap at edge
        assert focus.canTap(copy);

        SmartFocus.Confirmation held = focus.hold(copy, 10_000);
        assert held != null && held.valid(copy, 29_999);
        assert !held.valid(copy, 30_000);
        for (Frame changed : List.of(
                new Frame(8, page.boxes),
                new Frame(7, List.of(left)),
                new Frame(7, List.of(right, left)),
                new Frame(7, List.of(left, new FocusTarget(61, 20, 101, 60))),
                new Frame(7, List.of(left, new FocusTarget(60, 20, 100, 60, true))),
                new Frame(7, List.of(new FocusTarget(9, 20, 49, 60), right)),
                new Frame(7, List.of()), new Frame(Status.BLOCKED), new Frame(Status.MISSING),
                new Frame(Status.BUSY))) {
            assert !focus.canTap(changed);
            assert !held.valid(changed, 11_000);
            assert focus.hold(changed, 11_000) == null;
        }

        assert focus.update(page, 80, 40, -1, 0) == left;
        assert !held.valid(copy, 12_000);
        assert focus.retry(Status.BUSY) && focus.selected() == left;
        assert focus.retry(Status.EMPTY) && focus.selected() == left;
        assert !focus.retry(Status.EMPTY) && focus.selected() == null;
        assert !focus.canTap(copy);
        for (Status status : List.of(Status.MISSING, Status.BLOCKED)) {
            assert focus.update(page, 80, 40, 0, 0) == right;
            assert focus.retry(status) && focus.selected() == null;
            assert !focus.canTap(copy);
        }
        assert focus.update(page, 80, 40, 0, 0) == right;
        SmartFocus.Confirmation current = focus.hold(copy, 15_000);
        focus.clear();
        assert !current.valid(copy, 16_000);
        System.out.println("SmartFocus tests passed");
    }
}
