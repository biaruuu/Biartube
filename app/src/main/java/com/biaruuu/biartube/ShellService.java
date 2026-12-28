package com.biaruuu.biartube;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Runs inside a Shizuku process with the permissions of the adb shell user. */
public class ShellService extends IShell.Stub {
    private static final int MAX_OUTPUT = 100_000;

    public ShellService() {
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String[] argv) {
        try {
            Process process = new ProcessBuilder(argv).redirectErrorStream(true).start();
            Thread watchdog = new Thread(() -> {
                try {
                    if (!process.waitFor(60, TimeUnit.SECONDS)) {
                        process.destroyForcibly();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            watchdog.start();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            try (InputStream in = process.getInputStream()) {
                for (int n; (n = in.read(buffer)) != -1; ) {
                    // Keep draining past the limit so the process can finish.
                    if (output.size() < MAX_OUTPUT) {
                        output.write(buffer, 0, n);
                    }
                }
            }
            int code = process.waitFor();
            return code + "\n" + new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "-1\n" + e.getMessage();
        }
    }
}
