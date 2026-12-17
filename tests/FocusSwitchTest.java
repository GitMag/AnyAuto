package com.mag.anyauto;

import java.util.ArrayList;
import java.util.List;

public class FocusSwitchTest {
    private static final String OWN = "com.mag.anyauto/com.mag.anyauto.SmartFocusService";
    private static final String SHORT = "com.mag.anyauto/.SmartFocusService";
    private static final String DEBUG = "com.mag.anyauto.debug/com.mag.anyauto.SmartFocusService";
    private static final String OTHER = "other/.Reader";

    private static class Store implements FocusSwitch.Store {
        String value;
        List<String> writes = new ArrayList<>();
        Store(String value) { this.value = value; }
        public String read() { return value; }
        public boolean write(String v) { writes.add(v); value = v; return true; }
        public void settle() { }
    }

    public static void main(String[] args) {
        for (String list : new String[]{null, "", "null", OTHER, DEBUG, OWN + "Extra", SHORT + "Extra"}) {
            Store off = new Store(list);
            assert !FocusSwitch.cycle(off, OWN, SHORT);
            assert off.writes.isEmpty();
        }
        Store single = new Store(OWN);
        assert FocusSwitch.cycle(single, OWN, SHORT);
        assert single.writes.equals(List.of("", OWN));
        Store shortened = new Store(SHORT + ":" + OTHER);
        assert FocusSwitch.cycle(shortened, OWN, SHORT);
        assert shortened.writes.equals(List.of(OTHER, SHORT + ":" + OTHER));
        String duplicates = SHORT + ":" + OTHER + ":" + OWN + ":" + DEBUG;
        Store both = new Store(duplicates);
        assert FocusSwitch.cycle(both, OWN, SHORT);
        assert both.writes.equals(List.of(OTHER + ":" + DEBUG, duplicates));

        String all = OTHER + ":" + OWN + ":" + DEBUG;
        Store enabled = new Store(all);
        assert FocusSwitch.cycle(enabled, OWN, SHORT);
        assert enabled.writes.equals(List.of(OTHER + ":" + DEBUG, all));
        assert OTHER.equals(FocusSwitch.withoutOwn(OTHER + ":app/.Service", "app/app.Service", "app/.Service"));
        Store turnedOff = new Store(all) {
            int reads;
            public String read() {
                if (++reads == 2) value = OTHER;
                return value;
            }
        };
        assert !FocusSwitch.cycle(turnedOff, OWN, SHORT);
        assert turnedOff.writes.isEmpty() && OTHER.equals(turnedOff.value);
        Store race = new Store(all) {
            public void settle() { value = DEBUG; }
        };
        assert !FocusSwitch.cycle(race, OWN, SHORT);
        assert race.value.equals(DEBUG) && race.writes.size() == 1;
        Store manual = new Store(all) {
            public void settle() { value = all; }
        };
        assert FocusSwitch.cycle(manual, OWN, SHORT);
        assert manual.writes.size() == 1; // already restored by the user
        Store readFailure = new Store(all) {
            public void settle() { value = null; }
        };
        assert !FocusSwitch.cycle(readFailure, OWN, SHORT);
        assert readFailure.writes.size() == 1;
        Store interrupted = new Store(all) {
            public void settle() { throw new IllegalStateException(); }
        };
        try {
            FocusSwitch.cycle(interrupted, OWN, SHORT);
            throw new AssertionError("Expected failure during settling");
        } catch (IllegalStateException expected) {
            assert interrupted.value.equals(all);
        }
        Store denied = new Store(all) {
            public boolean write(String v) { return false; }
        };
        assert !FocusSwitch.cycle(denied, OWN, SHORT) && all.equals(denied.value);
        Store restoreDenied = new Store(all) {
            public boolean write(String v) {
                if (all.equals(v)) { writes.add(v); return false; }
                return super.write(v);
            }
        };
        assert !FocusSwitch.cycle(restoreDenied, OWN, SHORT);
        assert restoreDenied.writes.equals(List.of(OTHER + ":" + DEBUG, all));
        assert restoreDenied.value.equals(OTHER + ":" + DEBUG);
        System.out.println("FocusSwitch tests passed");
    }
}
