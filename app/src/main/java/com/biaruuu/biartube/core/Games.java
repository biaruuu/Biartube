package com.biaruuu.biartube.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Decides which apps are games. Games are never frozen. */
public final class Games {
    /** Recognised even if the store did not label them as games. */
    private static final Set<String> KNOWN = new HashSet<>(Arrays.asList(
            "com.mobile.legends",
            "com.mobilelegends.hwag",
            "com.tencent.ig",
            "com.pubg.imobile",
            "com.activision.callofduty.shooter",
            "com.garena.game.codm",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.riotgames.league.wildrift",
            "com.levelinfinite.sgameGlobal",
            "com.miHoYo.GenshinImpact",
            "com.roblox.client"));

    private Games() {
    }

    public static boolean isGame(String pkg, boolean systemSaysGame, Set<String> addedByUser) {
        return systemSaysGame || KNOWN.contains(pkg) || addedByUser.contains(pkg);
    }
}
