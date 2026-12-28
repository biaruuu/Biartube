package com.biaruuu.biartube.core;

/** Runs one command (argv form, no shell parsing). */
public interface Runner {
    Result run(String... argv);

    final class Result {
        public final int code;
        public final String out;

        public Result(int code, String out) {
            this.code = code;
            this.out = out == null ? "" : out.trim();
        }

        public boolean ok() {
            return code == 0;
        }
    }
}
