package com.biaruuu.biartube;

/** Rust parsers, see rust/src/lib.rs. */
public final class Native {
    static {
        System.loadLibrary("biartube_core");
    }

    private Native() {
    }

    public static native long[] meminfo(String text);

    public static native float cpuLoad(String before, String after);

    public static native String processes(String top);
}
