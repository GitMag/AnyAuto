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
        // UCar on an 800x400 display: the centres of the search bar and the first
        // suggestion both point into the 8 px gap between Home and Work.
        FocusTarget bar = new FocusTarget(10, 10, 290, 72);
        FocusTarget home = new FocusTarget(22, 92, 146, 170);
        FocusTarget work = new FocusTarget(154, 92, 278, 170);
        FocusTarget place = new FocusTarget(22, 176, 278, 230);
        List<FocusTarget> ucar = List.of(place, work, home, bar);
        assert FocusTarget.next(ucar, bar.x(), bar.y(), 0, 1) == home;
        assert FocusTarget.next(ucar, place.x(), place.y(), 0, -1) == home;
        assert FocusTarget.next(ucar, home.x(), home.y(), 1, 0) == work;
        assert FocusTarget.next(ucar, work.x(), work.y(), -1, 0) == home;
        assert FocusTarget.next(ucar, work.x(), work.y(), 0, 1) == place;
        assert FocusTarget.next(ucar, home.x(), home.y(), 0, -1) == bar;
        // A genuine side column shouldn't intercept vertical movement.
        FocusTarget side = new FocusTarget(185, 92, 278, 170);
        assert FocusTarget.next(List.of(bar, side, place), bar.x(), bar.y(), 0, 1) == place;
        assert !search.sameBox(bus) && search.sameBox(new FocusTarget(20, 20, 320, 80));
        System.out.println("FocusTarget tests passed");
    }
}
