package com.mag.anyauto;

/** Persist names, not menu indices. A missing app preference follows the global mode. */
enum FocusMode {
    FREE, AUTO, SMART;

    static FocusMode resolve(String global, String override) {
        return read(override, read(global, FREE));
    }

    static FocusMode read(String name, FocusMode fallback) {
        if (name != null) for (FocusMode mode : values()) if (mode.name().equals(name)) return mode;
        return fallback;
    }

    boolean useFocus(boolean connected) {
        return this == SMART || (this == AUTO && connected);
    }

    // Only an identified application window with no usable controls permits a raw pointer.
    boolean allowFallback(SmartFocus.Status status) {
        return this == AUTO && status == SmartFocus.Status.EMPTY;
    }
}
