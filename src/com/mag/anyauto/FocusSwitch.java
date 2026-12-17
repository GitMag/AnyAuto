package com.mag.anyauto;

import java.util.ArrayList;
import java.util.List;

/** The secure setting is shared with other apps. Preserve every unrelated entry and its order. */
final class FocusSwitch {
    interface Store {
        String read();
        boolean write(String value);
        void settle();
    }

    static String withoutOwn(String enabled, String full, String abbreviated) {
        if (enabled == null || enabled.isEmpty()) return null;
        List<String> keep = new ArrayList<>();
        boolean found = false;
        for (String item : enabled.split(":", -1)) {
            if (item.equals(full) || item.equals(abbreviated)) found = true;
            else keep.add(item);
        }
        return found ? String.join(":", keep) : null;
    }

    static boolean cycle(Store store, String full, String abbreviated) {
        String before = store.read();
        String off = withoutOwn(before, full, abbreviated);
        if (off == null || !before.equals(store.read()) || !store.write(off)) return false;
        try {
            store.settle();
        } finally {
            // The settings client has no atomic compare-and-set. If a change is visible,
            // leave the new list alone, even if this means the user has to re-enable us.
            if (off.equals(store.read())) store.write(before);
        }
        return before.equals(store.read());
    }
}
