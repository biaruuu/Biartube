package com.biaruuu.biartube;

interface IShell {
    // Transaction code reserved by Shizuku for shutting the service down.
    void destroy() = 16777114;

    // First line is the exit code, the rest is the output.
    String exec(in String[] argv) = 1;
}
