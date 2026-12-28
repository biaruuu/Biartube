package com.biaruuu.biartube.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Applies tweaks and remembers the original values so everything can be undone.
 * Every method returns null on success, or a message describing the failure.
 */
public final class Engine {
    private static final Pattern PACKAGE =
            Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final String ABSENT = "null";
    private static final String ORIGINAL = "orig|";
    private static final String COMMAND = "cmd|";
    private static final String FROZEN = "frozen|";
    private static final String GAME = "game|";
    private static final String DISPLAY = "display|";
    private static final String SESSION = "session|";
    private static final Pattern SIZE = Pattern.compile("(Physical|Override) size: (\\d+)x(\\d+)");
    private static final Pattern DENSITY = Pattern.compile("(Physical|Override) density: (\\d+)");

    private final Runner runner;
    private final Store store;

    public Engine(Runner runner, Store store) {
        this.runner = runner;
        this.store = store;
    }

    public static boolean validPackage(String pkg) {
        return pkg != null && PACKAGE.matcher(pkg).matches();
    }

    private static String failure(Runner.Result r) {
        return r.out.isEmpty() ? "Command failed (exit " + r.code + ")" : r.out;
    }

    /** `cmd` tools often exit 0 while printing an error, so check the text too. */
    private static boolean rejected(Runner.Result r) {
        String o = r.out.toLowerCase(java.util.Locale.ROOT);
        return !r.ok() || o.contains("error") || o.contains("exception")
                || o.contains("unknown command") || o.contains("not supported");
    }

    public boolean isOn(Tweak t) {
        if (t.on != null) {
            return store.get(COMMAND + t.id) != null;
        }
        for (Tweak.Setting s : t.settings) {
            Runner.Result r = runner.run("settings", "get", s.namespace, s.key);
            if (!r.ok() || !r.out.equals(s.value)) {
                return false;
            }
        }
        return true;
    }

    public String enable(Tweak t) {
        if (t.on != null) {
            Runner.Result r = runner.run(t.on);
            if (rejected(r)) {
                return failure(r);
            }
            store.put(COMMAND + t.id, String.join("\n", t.off));
            return null;
        }
        // Save every original before changing anything.
        for (Tweak.Setting s : t.settings) {
            String key = ORIGINAL + s.namespace + "|" + s.key;
            if (store.get(key) == null) {
                Runner.Result r = runner.run("settings", "get", s.namespace, s.key);
                if (!r.ok()) {
                    return failure(r);
                }
                store.put(key, r.out);
            }
        }
        for (Tweak.Setting s : t.settings) {
            runner.run("settings", "put", s.namespace, s.key, s.value);
            Runner.Result check = runner.run("settings", "get", s.namespace, s.key);
            if (!check.out.equals(s.value)) {
                disable(t);
                return "This phone did not accept " + s.key;
            }
        }
        return null;
    }

    public String disable(Tweak t) {
        if (t.on != null) {
            Runner.Result r = runner.run(t.off);
            if (rejected(r)) {
                return failure(r);
            }
            store.remove(COMMAND + t.id);
            store.remove(SESSION + t.id);
            return null;
        }
        String error = null;
        for (Tweak.Setting s : t.settings) {
            String key = ORIGINAL + s.namespace + "|" + s.key;
            String original = store.get(key);
            // No snapshot means the value was set outside this app: fall back to the default.
            Runner.Result r = restore(s.namespace, s.key, original == null ? ABSENT : original);
            if (r.ok()) {
                store.remove(key);
            } else {
                error = failure(r);
            }
        }
        if (error == null) {
            store.remove(SESSION + t.id);
        }
        return error;
    }

    private Runner.Result restore(String namespace, String key, String value) {
        return value.equals(ABSENT)
                ? runner.run("settings", "delete", namespace, key)
                : runner.run("settings", "put", namespace, key, value);
    }

    public boolean isFrozen(String pkg) {
        return store.get(FROZEN + pkg) != null;
    }

    public String freeze(String pkg) {
        if (!validPackage(pkg)) {
            return "Invalid package name";
        }
        // Record first so an interrupted freeze is still undone by reset.
        store.put(FROZEN + pkg, "1");
        Runner.Result r = runner.run("pm", "suspend", "--user", "0", pkg);
        if (!r.ok() || !r.out.contains("new suspended state: true")) {
            store.remove(FROZEN + pkg);
            return failure(r);
        }
        runner.run("am", "force-stop", pkg);
        return null;
    }

    public String unfreeze(String pkg) {
        if (!validPackage(pkg)) {
            return "Invalid package name";
        }
        Runner.Result r = runner.run("pm", "unsuspend", "--user", "0", pkg);
        if (!r.ok() || !r.out.contains("new suspended state: false")) {
            // An app that was uninstalled meanwhile has nothing left to undo.
            Runner.Result path = runner.run("pm", "path", pkg);
            if (path.code != 1 || !path.out.isEmpty()) {
                return failure(r);
            }
        }
        store.remove(FROZEN + pkg);
        return null;
    }

    /**
     * Brings back an app based on how the phone says it is stopped, so it works even when this
     * install has no record of freezing it.
     */
    public String thaw(String pkg, boolean suspended, boolean disabled) {
        if (!validPackage(pkg)) {
            return "Invalid package name";
        }
        if (disabled) {
            Runner.Result r = runner.run("pm", "enable", "--user", "0", pkg);
            if (!r.ok() || !r.out.contains("new state: enabled")) {
                return failure(r);
            }
        }
        if (suspended) {
            return unfreeze(pkg);
        }
        store.remove(FROZEN + pkg);
        return null;
    }

    /** True if the resolution or density is overridden and this install did not do it. */
    public boolean hasForeignDisplayOverride() {
        if (store.get(DISPLAY + "size") != null) {
            return false;
        }
        return runner.run("wm", "size").out.contains("Override")
                || runner.run("wm", "density").out.contains("Override");
    }

    public String resetDisplay() {
        Runner.Result a = runner.run("wm", "size", "reset");
        Runner.Result b = runner.run("wm", "density", "reset");
        return a.ok() && b.ok() ? null : failure(a.ok() ? b : a);
    }

    /** Packages currently frozen by this app. */
    public List<String> frozen() {
        List<String> list = new ArrayList<>();
        for (String key : store.keys()) {
            if (key.startsWith(FROZEN)) {
                list.add(key.substring(FROZEN.length()));
            }
        }
        return list;
    }

    /** Freezes each app, carrying on past failures. */
    public String freezeAll(java.util.Collection<String> packages) {
        List<String> failed = new ArrayList<>();
        for (String pkg : packages) {
            if (!isFrozen(pkg) && freeze(pkg) != null) {
                failed.add(pkg);
            }
        }
        return failed.isEmpty() ? null : "Could not freeze: " + String.join(", ", failed);
    }

    public String unfreezeAll() {
        List<String> failed = new ArrayList<>();
        for (String pkg : frozen()) {
            if (unfreeze(pkg) != null) {
                failed.add(pkg);
            }
        }
        return failed.isEmpty() ? null : "Could not unfreeze: " + String.join(", ", failed);
    }

    /** True while there is something for {@link #endSession} to put back. */
    public boolean inSession() {
        for (String key : store.keys()) {
            if (key.startsWith(SESSION) || key.startsWith(FROZEN)) {
                return true;
            }
        }
        return false;
    }

    /** Turns tweaks on for playing, remembering only those that were off before. */
    public String startSession(List<Tweak> tweaks) {
        List<String> failed = new ArrayList<>();
        for (Tweak t : tweaks) {
            if (isOn(t)) {
                continue;
            }
            if (enable(t) == null) {
                store.put(SESSION + t.id, "1");
            } else {
                failed.add(t.title);
            }
        }
        return failed.isEmpty() ? null : "Not supported here: " + String.join(", ", failed);
    }

    /** Undoes the session and unfreezes apps. Tweaks the user turned on stay on. */
    public String endSession(List<Tweak> tweaks) {
        List<String> errors = new ArrayList<>();
        for (Tweak t : tweaks) {
            if (store.get(SESSION + t.id) != null) {
                String error = disable(t);
                if (error != null) {
                    errors.add(error);
                }
            }
        }
        String error = unfreezeAll();
        if (error != null) {
            errors.add(error);
        }
        for (String key : new ArrayList<>(store.keys())) {
            if (key.startsWith(GAME)) {
                gameMode(key.substring(GAME.length()), false);
            }
        }
        return errors.isEmpty() ? null : String.join("\n", errors);
    }

    /** Sets Android Game Mode (Android 12+) for one game. */
    public String gameMode(String pkg, boolean performance) {
        if (!validPackage(pkg)) {
            return "Invalid package name";
        }
        Runner.Result r = runner.run("cmd", "game", "mode",
                performance ? "performance" : "standard", pkg);
        if (rejected(r)) {
            return failure(r);
        }
        if (performance) {
            store.put(GAME + pkg, "1");
        } else {
            store.remove(GAME + pkg);
        }
        return null;
    }

    public boolean isBoostedGame(String pkg) {
        return store.get(GAME + pkg) != null;
    }

    /** Render resolution currently chosen here, as a percentage of the panel's own. */
    public int resolutionPercent() {
        String value = store.get(DISPLAY + "percent");
        return value == null ? 100 : Integer.parseInt(value);
    }

    /** Scales resolution and density together, so layouts keep their physical size. */
    public String setResolution(int percent) {
        if (percent == 100) {
            return restoreResolution();
        }
        if (percent < 50 || percent > 100) {
            return "Unsupported resolution";
        }
        Runner.Result size = runner.run("wm", "size");
        Runner.Result density = runner.run("wm", "density");
        String[] panel = read(SIZE, size.out, "Physical");
        String[] dpi = read(DENSITY, density.out, "Physical");
        if (panel == null || dpi == null) {
            return "Could not read the screen resolution";
        }
        if (store.get(DISPLAY + "size") == null) {
            String[] oldSize = read(SIZE, size.out, "Override");
            String[] oldDpi = read(DENSITY, density.out, "Override");
            store.put(DISPLAY + "size", oldSize == null ? "reset" : oldSize[0] + "x" + oldSize[1]);
            store.put(DISPLAY + "density", oldDpi == null ? "reset" : oldDpi[0]);
        }
        // Even numbers avoid odd-sized buffers on some GPUs.
        int width = Integer.parseInt(panel[0]) * percent / 200 * 2;
        int height = Integer.parseInt(panel[1]) * percent / 200 * 2;
        int scaledDpi = Integer.parseInt(dpi[0]) * percent / 100;
        Runner.Result a = runner.run("wm", "size", width + "x" + height);
        Runner.Result b = runner.run("wm", "density", String.valueOf(scaledDpi));
        if (!a.ok() || !b.ok()) {
            restoreResolution();
            return failure(a.ok() ? b : a);
        }
        store.put(DISPLAY + "percent", String.valueOf(percent));
        return null;
    }

    private static String[] read(Pattern pattern, String text, String kind) {
        java.util.regex.Matcher m = pattern.matcher(text);
        while (m.find()) {
            if (m.group(1).equals(kind)) {
                return m.groupCount() == 3
                        ? new String[]{m.group(2), m.group(3)}
                        : new String[]{m.group(2)};
            }
        }
        return null;
    }

    private String restoreResolution() {
        String size = store.get(DISPLAY + "size");
        String density = store.get(DISPLAY + "density");
        Runner.Result a = runner.run("wm", "size", size == null ? "reset" : size);
        Runner.Result b = runner.run("wm", "density", density == null ? "reset" : density);
        if (!a.ok() || !b.ok()) {
            return failure(a.ok() ? b : a);
        }
        store.remove(DISPLAY + "size");
        store.remove(DISPLAY + "density");
        store.remove(DISPLAY + "percent");
        return null;
    }

    /** Puts back every change this app made. Failed items are kept for a retry. */
    public String resetAll() {
        List<String> errors = new ArrayList<>();
        for (String key : new ArrayList<>(store.keys())) {
            String error = null;
            if (key.startsWith(ORIGINAL)) {
                String[] p = key.split("\\|", 3);
                Runner.Result r = restore(p[1], p[2], store.get(key));
                if (r.ok()) {
                    store.remove(key);
                } else {
                    error = failure(r);
                }
            } else if (key.startsWith(COMMAND)) {
                Runner.Result r = runner.run(store.get(key).split("\n"));
                if (!rejected(r)) {
                    store.remove(key);
                } else {
                    error = failure(r);
                }
            } else if (key.startsWith(FROZEN)) {
                error = unfreeze(key.substring(FROZEN.length()));
            } else if (key.startsWith(SESSION)) {
                store.remove(key);
            } else if (key.startsWith(GAME)) {
                error = gameMode(key.substring(GAME.length()), false);
            }
            if (error != null) {
                errors.add(error);
            }
        }
        if (store.get(DISPLAY + "size") != null) {
            String error = restoreResolution();
            if (error != null) {
                errors.add(error);
            }
        }
        return errors.isEmpty() ? null : String.join("\n", errors);
    }
}
