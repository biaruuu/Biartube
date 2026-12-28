package com.biaruuu.biartube.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class EngineTest {
    static final class FakePhone implements Runner {
        final Map<String, String> settings = new HashMap<>();
        boolean readOnly;
        boolean uninstalled;

        @Override
        public Result run(String... a) {
            if (a[0].equals("settings")) {
                String k = a[2] + "/" + a[3];
                if (a[1].equals("get")) return new Result(0, settings.getOrDefault(k, "null"));
                if (readOnly) return new Result(0, "");
                if (a[1].equals("put")) settings.put(k, a[4]);
                else settings.remove(k);
                return new Result(0, "");
            }
            if (a[0].equals("pm")) {
                if (uninstalled) return new Result(1, "");
                return new Result(0, "Package " + a[4] + " new suspended state: " + a[1].equals("suspend"));
            }
            return new Result(0, "");
        }
    }

    static final class MapStore implements Store {
        final Map<String, String> map = new HashMap<>();

        public String get(String k) { return map.get(k); }
        public void put(String k, String v) { map.put(k, v); }
        public void remove(String k) { map.remove(k); }
        public Set<String> keys() { return map.keySet(); }
    }

    private final FakePhone phone = new FakePhone();
    private final MapStore store = new MapStore();
    private final Engine engine = new Engine(phone, store);

    private static Tweak tweak(String id) {
        List<Tweak> all = Tweak.all(120);
        for (Tweak t : all) if (t.id.equals(id)) return t;
        throw new AssertionError(id);
    }

    @Test
    public void disableRestoresOriginalValues() {
        phone.settings.put("global/window_animation_scale", "1.0");
        assertNull(engine.enable(tweak("anim")));
        assertTrue(engine.isOn(tweak("anim")));
        assertNull(engine.disable(tweak("anim")));
        assertEquals("1.0", phone.settings.get("global/window_animation_scale"));
        assertFalse(phone.settings.containsKey("global/animator_duration_scale"));
        assertTrue(store.map.isEmpty());
    }

    @Test
    public void enablingTwiceKeepsTheFirstOriginal() {
        phone.settings.put("global/heads_up_notifications_enabled", "1");
        engine.enable(tweak("headsup"));
        engine.enable(tweak("headsup"));
        engine.resetAll();
        assertEquals("1", phone.settings.get("global/heads_up_notifications_enabled"));
    }

    @Test
    public void rejectedSettingReportsAnError() {
        phone.readOnly = true;
        assertNotNull(engine.enable(tweak("blur")));
        assertFalse(engine.isOn(tweak("blur")));
    }

    @Test
    public void resetUndoesFreezeAndCommands() {
        assertNull(engine.freeze("com.example.app"));
        assertNull(engine.enable(tweak("thermal")));
        assertNull(engine.resetAll());
        assertFalse(engine.isFrozen("com.example.app"));
        assertTrue(store.map.isEmpty());
    }

    @Test
    public void resetForgetsUninstalledApps() {
        engine.freeze("com.example.app");
        phone.uninstalled = true;
        assertNull(engine.resetAll());
        assertTrue(store.map.isEmpty());
    }

    @Test
    public void refusesBadPackageNames() {
        assertNotNull(engine.freeze("a; reboot"));
        assertNotNull(engine.freeze("-r"));
        assertTrue(store.map.isEmpty());
    }

    @Test
    public void refreshTweakOnlyOnFastScreens() {
        assertFalse(Tweak.all(60).stream().anyMatch(t -> t.id.equals("refresh")));
        assertTrue(Tweak.all(90).stream().anyMatch(t -> t.id.equals("refresh")));
    }
}
