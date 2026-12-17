package com.mag.anyauto;

import static com.mag.anyauto.SmartScreen.Action.*;
import static com.mag.anyauto.SmartScreen.Policy.*;

public class SmartScreenTest {
    private static SmartScreen dark() {
        SmartScreen s = new SmartScreen();
        assert s.step(0, false, true, false) == NONE;
        assert s.step(10, false, false, true) == NONE; // keyguard not yet secure
        assert s.step(100, true, false, true) == RELEASE;
        assert s.step(599, true, false, true) == NONE;
        assert s.step(600, true, false, true) == WAKE;
        assert s.step(1599, true, true, false) == NONE;
        assert s.step(1600, true, true, false) == BLANK;
        assert s.step(1700, true, true, true) == NONE;
        return s;
    }

    private static void keyboardPolicy() {
        for (boolean keyboardHere : new boolean[]{false, true}) {
            // Smart mode never forces the phone screen on, even with the phone keyboard.
            assert SmartScreen.policy(false, false, keyboardHere, true) == SMART;
            assert SmartScreen.policy(true, false, keyboardHere, true) == INDEPENDENT;
            for (boolean ownGroup : new boolean[]{false, true}) {
                assert SmartScreen.policy(ownGroup, true, keyboardHere, false) == LIT;
                assert SmartScreen.policy(ownGroup, false, false, false) == LIT;
            }
        }
        assert SmartScreen.policy(false, false, true, false) == DARK;
        assert SmartScreen.policy(true, false, true, false) == INDEPENDENT;
    }

    public static void main(String[] args) {
        keyboardPolicy();
        SmartScreen s = dark();
        assert s.step(2000, true, false, true) == RELEASE;
        assert s.step(2500, true, false, true) == WAKE;
        assert s.step(3500, true, true, false) == SHOW;
        assert s.step(5500, false, true, false) == RELEASE;
        assert s.step(30000, false, true, false) == NONE;
        assert s.step(30500, true, false, true) == RELEASE;
        assert s.step(31000, true, false, true) == WAKE;
        assert s.step(32000, true, true, false) == BLANK;

        s = dark();
        assert s.step(2000, true, true, false) == SHOW;
        assert s.step(16999, true, true, false) == NONE;
        assert s.step(17000, true, true, false) == BLANK;
        assert s.step(17500, false, true, true) == RELEASE;

        s = new SmartScreen();
        assert s.step(0, true, false, true) == RELEASE;
        assert s.step(600, true, false, true) == WAKE;
        assert s.step(800, false, true, false) == RELEASE;
        assert s.step(5000, false, true, false) == NONE;

        s = new SmartScreen();
        int wakes = 0;
        for (int t = 0; t < 60_000; t += 250) {
            if (s.step(t, true, false, true) == WAKE) wakes++;
        }
        assert wakes == 3;
        // Stop fighting a panel that keeps coming back on, until the next unlock.
        s = dark();
        assert s.step(2000, true, true, false) == SHOW;
        assert s.step(17000, true, true, false) == BLANK;
        assert s.step(18000, true, true, false) == SHOW;
        assert s.step(33000, true, true, false) == BLANK;
        assert s.step(34000, true, true, false) == RELEASE;
        assert s.step(35000, true, false, true) == NONE;
        assert s.step(36000, false, true, false) == RELEASE;
        assert s.step(37000, true, false, true) == RELEASE;
        assert s.step(37500, true, false, true) == WAKE;
        assert s.step(38500, false, true, false) == RELEASE;

        // No secure lock, or an unlock before the wake delay expires, leaves Android in control.
        s = new SmartScreen();
        assert s.step(0, false, false, true) == NONE;
        assert s.step(5000, false, false, true) == NONE;
        assert s.step(5100, true, false, true) == RELEASE;
        assert s.step(5400, false, true, false) == RELEASE;
        assert s.step(5600, false, true, false) == NONE;
        System.out.println("SmartScreen tests passed");
    }
}
