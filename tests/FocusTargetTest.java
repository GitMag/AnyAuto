package com.mag.anyauto;

import java.util.List;

public class FocusTargetTest {
    public static void main(String[] args) {
        FocusTarget search = new FocusTarget(20, 20, 320, 80);
        FocusTarget car = new FocusTarget(20, 100, 80, 150);
        FocusTarget bus = new FocusTarget(90, 100, 150, 150);
        FocusTarget train = new FocusTarget(20, 165, 80, 215);
        FocusTarget diagonal = new FocusTarget(105, 180, 155, 230);
        List<FocusTarget> all = List.of(search, car, bus, train, diagonal);
        assert FocusTarget.next(all, 50, 125, 1, 0) == bus;
        assert FocusTarget.next(all, 50, 125, 0, 1) == train;
        assert FocusTarget.next(all, 50, 125, 0, -1) == search;
        assert FocusTarget.next(all, 120, 125, -1, 0) == car;
        assert FocusTarget.next(all, 50, 125, -1, 0) == null;
        assert FocusTarget.next(all, 170, 50, 0, -1) == null;
        assert FocusTarget.next(List.of(), 10, 10, 1, 0) == null;
        assert FocusTarget.next(List.of(diagonal), 50, 125, 1, 0) == diagonal;
        assert !search.sameBox(bus) && search.sameBox(new FocusTarget(20, 20, 320, 80));
        System.out.println("FocusTarget tests passed");
    }
}
