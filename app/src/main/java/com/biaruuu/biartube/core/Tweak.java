package com.biaruuu.biartube.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class Tweak {
    public static final class Setting {
        public final String namespace;
        public final String key;
        public final String value;

        public Setting(String namespace, String key, String value) {
            this.namespace = namespace;
            this.key = key;
            this.value = value;
        }
    }

    public final String id;
    public final String section;
    public final String title;
    public final String description;
    /** Non-empty for tweaks that write Android settings. */
    public final List<Setting> settings;
    /** Non-null for tweaks driven by a command instead of a setting. */
    public final String[] on;
    public final String[] off;
    /** Text the user must confirm before enabling, or null. */
    public final String warning;

    private Tweak(String id, String section, String title, String description,
                  List<Setting> settings, String[] on, String[] off, String warning) {
        this.id = id;
        this.section = section;
        this.title = title;
        this.description = description;
        this.settings = settings;
        this.on = on;
        this.off = off;
        this.warning = warning;
    }

    private static Tweak setting(String id, String section, String title, String description,
                                 Setting... settings) {
        return new Tweak(id, section, title, description, Arrays.asList(settings), null, null, null);
    }

    private static Tweak command(String id, String section, String title, String description,
                                 String[] on, String[] off, String warning) {
        return new Tweak(id, section, title, description,
                Collections.<Setting>emptyList(), on, off, warning);
    }

    private static Setting global(String key, String value) {
        return new Setting("global", key, value);
    }

    /** @param maxRefreshRate highest refresh rate of the display, in Hz */
    public static List<Tweak> all(int maxRefreshRate) {
        List<Tweak> list = new ArrayList<>();
        list.add(setting("blur", "Display", "Turn off window blurs",
                "Removes blur effects behind system panels to lighten GPU work.",
                global("disable_window_blurs", "1")));
        list.add(setting("anim", "Display", "Faster animations",
                "Runs window and transition animations at half duration.",
                global("window_animation_scale", "0.5"),
                global("transition_animation_scale", "0.5"),
                global("animator_duration_scale", "0.5")));
        if (maxRefreshRate > 60) {
            String hz = maxRefreshRate + ".0";
            list.add(setting("refresh", "Display", "Hold " + maxRefreshRate + " Hz",
                    "Asks Android to keep the screen at its highest refresh rate. Uses more battery.",
                    new Setting("system", "min_refresh_rate", hz),
                    new Setting("system", "peak_refresh_rate", hz)));
        }
        list.add(setting("headsup", "Gaming", "Hide pop-up notifications",
                "No floating banners over your game. Notifications stay in the shade.",
                global("heads_up_notifications_enabled", "0")));
        list.add(command("fixedperf", "Gaming", "Fixed performance mode",
                "Asks the power service for steady clock speeds. Not every phone supports it.",
                new String[]{"cmd", "power", "set-fixed-performance-mode-enabled", "true"},
                new String[]{"cmd", "power", "set-fixed-performance-mode-enabled", "false"},
                null));
        list.add(setting("ping", "Network", "Stable ping",
                "Stops background Wi-Fi and Bluetooth scans and lets mobile data sleep on Wi-Fi.",
                global("wifi_scan_always_enabled", "0"),
                global("ble_scan_always_enabled", "0"),
                global("mobile_data_always_on", "0")));
        list.add(setting("adblock", "Network", "Ad blocking DNS",
                "Uses AdGuard private DNS to block many ad and tracker domains.",
                global("private_dns_specifier", "dns.adguard-dns.com"),
                global("private_dns_mode", "hostname")));
        list.add(command("thermal", "Danger zone", "Ignore thermal throttling",
                "Reports a cool phone to Android so it and games do not slow down. "
                        + "Hardware limits still apply. Ends on reboot.",
                new String[]{"cmd", "thermalservice", "override-status", "0"},
                new String[]{"cmd", "thermalservice", "reset"},
                "Your phone can get very hot, which wears the battery. "
                        + "Only continue if you have active cooling and will turn this off after playing."));
        return list;
    }
}
