package com.biaruuu.biartube.core;

import java.util.Set;

/** Small persistent key/value store. Writes must be durable before returning. */
public interface Store {
    String get(String key);

    void put(String key, String value);

    void remove(String key);

    Set<String> keys();
}
