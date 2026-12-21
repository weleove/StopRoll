package dev.stoproll;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class Preferences {
    private static final String EXCLUDED = "excluded";
    private static final String ENABLED = "enabled";
    final SharedPreferences store;

    Preferences(Context context) {
        store = context.getSharedPreferences("protection", Context.MODE_PRIVATE);
    }

    boolean enabled() {
        return store.getBoolean(ENABLED, true);
    }

    void setEnabled(boolean value) {
        store.edit().putBoolean(ENABLED, value).apply();
    }

    Set<String> excluded() {
        return store.getStringSet(EXCLUDED, Scope.DEFAULT_EXCLUSIONS);
    }

    void exclude(String pkg, boolean exclude) {
        Set<String> copy = new HashSet<>(excluded());
        if (exclude) copy.add(pkg);
        else copy.remove(pkg);
        store.edit().putStringSet(EXCLUDED, copy).apply();
    }

    void reset() {
        store.edit().remove(EXCLUDED).apply();
    }
}
