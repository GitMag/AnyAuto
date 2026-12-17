package com.mag.anyauto;

import com.mag.anyauto.SmartFocus.Status;

public class FocusModeTest {
    public static void main(String[] args) {
        assert FocusMode.resolve(null, null) == FocusMode.FREE;
        assert FocusMode.resolve("invalid", null) == FocusMode.FREE;
        assert FocusMode.resolve("AUTO", null) == FocusMode.AUTO;
        assert FocusMode.resolve("AUTO", "FREE") == FocusMode.FREE;
        assert FocusMode.resolve(null, "SMART") == FocusMode.SMART;
        assert FocusMode.resolve("SMART", "invalid") == FocusMode.SMART;
        assert FocusMode.read(null, FocusMode.AUTO) == FocusMode.AUTO;
        assert FocusMode.read(null, null) == null;
        assert FocusMode.read("invalid", FocusMode.FREE) == FocusMode.FREE;
        for (FocusMode mode : FocusMode.values()) {
            assert FocusMode.read(mode.name(), null) == mode;
            assert mode.useFocus(true) == (mode != FocusMode.FREE);
            assert mode.useFocus(false) == (mode == FocusMode.SMART);
            for (Status status : Status.values()) {
                assert mode.allowFallback(status) == (mode == FocusMode.AUTO && status == Status.EMPTY);
            }
        }
        System.out.println("FocusMode tests passed");
    }
}
