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
        String size = null;
        String density = null;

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
            if (a[0].equals("wm")) {
                boolean isSize = a[1].equals("size");
                if (a.length == 3) {
                    String v = a[2].equals("reset") ? null : a[2];
                    if (isSize) size = v; else density = v;
                    return new Result(0, "");
                }
                String out = isSize ? "Physical size: 1080x2400" : "Physical density: 420";
                String over = isSize ? size : density;
                if (over != null) out += "\nOverride " + a[1] + ": " + over;
                return new Result(0, out);
            }
            if (a[0].equals("pm") && a[1].equals("enable")) {
                return new Result(0, "Package " + a[4] + " new state: enabled");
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
    public void resolutionScalesFromThePanelAndRestores() {
        assertNull(engine.setResolution(75));
        assertEquals("810x1800", phone.size);
        assertEquals("315", phone.density);
        assertNull(engine.setResolution(85));
        assertEquals("918x2040", phone.size);
        assertNull(engine.resetAll());
        assertNull(phone.size);
        assertNull(phone.density);
        assertEquals(100, engine.resolutionPercent());
    }

    @Test
    public void resolutionKeepsTheUsersOwnOverride() {
        phone.size = "720x1600";
        engine.setResolution(75);
        engine.setResolution(100);
        assertEquals("720x1600", phone.size);
        assertNull(phone.density);
    }

    @Test
    public void sessionRestoresOnlyWhatItChanged() {
        phone.settings.put("global/window_animation_scale", "1.0");
        assertNull(engine.enable(tweak("blur")));
        java.util.List<Tweak> play = java.util.Arrays.asList(tweak("blur"), tweak("headsup"), tweak("anim"));
        assertNull(engine.freezeAll(java.util.Arrays.asList("com.example.one", "com.example.two")));
        assertNull(engine.startSession(play));
        assertNull(engine.startSession(play));
        assertEquals(2, engine.frozen().size());
        assertNull(engine.endSession(play));
        assertTrue(engine.frozen().isEmpty());
        assertFalse(engine.inSession());
        assertTrue("user's own tweak stays", engine.isOn(tweak("blur")));
        assertFalse(engine.isOn(tweak("headsup")));
        assertEquals("1.0", phone.settings.get("global/window_animation_scale"));
    }

    @Test
    public void endingASessionKeepsAValueTurnedOffByHand() {
        java.util.List<Tweak> play = java.util.Arrays.asList(tweak("headsup"));
        engine.startSession(play);
        engine.disable(tweak("headsup"));
        phone.settings.put("global/heads_up_notifications_enabled", "1");
        engine.endSession(play);
        assertEquals("1", phone.settings.get("global/heads_up_notifications_enabled"));
    }

    @Test
    public void knownGamesAreGames() {
        java.util.Set<String> none = java.util.Collections.emptySet();
        assertTrue(Games.isGame("com.mobile.legends", false, none));
        assertFalse(Games.isGame("com.facebook.katana", false, none));
    }

    @Test
    public void thawWorksWithoutAnyRecord() {
        assertNull(engine.thaw("com.example.app", true, false));
        assertNull(engine.thaw("com.example.app", false, true));
        assertNull(engine.thaw("com.example.app", true, true));
        assertNotNull(engine.thaw("a; reboot", true, false));
    }

    @Test
    public void detectsOnlyDisplayOverridesItDidNotMake() {
        assertFalse(engine.hasForeignDisplayOverride());
        phone.size = "720x1600";
        assertTrue(engine.hasForeignDisplayOverride());
        assertNull(engine.resetDisplay());
        assertNull(phone.size);
        engine.setResolution(75);
        assertFalse(engine.hasForeignDisplayOverride());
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
