package com.upcraft.crm.common.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A map that can never grow past a fixed size: when full, the entry used least recently is dropped
 * (workspace rule: every cache and collection has a maximum). Not thread-safe by itself; callers
 * synchronise around it.
 *
 * @param <KeyType> key type
 * @param <ValueType> value type
 */
public class BoundedLruMap<KeyType, ValueType> extends LinkedHashMap<KeyType, ValueType> {

    private static final float LOAD_FACTOR = 0.75f;
    private static final int INITIAL_CAPACITY = 16;

    private final int maximumEntries;

    /**
     * Creates the map.
     *
     * @param maximumEntries the most entries it may hold
     */
    public BoundedLruMap(int maximumEntries) {
        super(INITIAL_CAPACITY, LOAD_FACTOR, true);
        this.maximumEntries = maximumEntries;
    }

    /**
     * Drops the least recently used entry once the limit is exceeded.
     *
     * @param eldestEntry the entry that would be dropped
     * @return true when the map is over its limit
     */
    @Override
    protected boolean removeEldestEntry(Map.Entry<KeyType, ValueType> eldestEntry) {
        return size() > maximumEntries;
    }
}
