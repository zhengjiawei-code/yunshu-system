package com.yunshu.common.cache;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量短期缓存：用于用户/角色/机构树等低频变更数据的请求间复用。
 * 到期自动失效；容量超限时整体清空，避免无界增长。
 * 注意：只缓存读多写少的字典类数据，写操作后的旧值最多保留一个 TTL。
 */
public final class ShortTtlCache {

    private record Entry(Object value, long expireAt) {
    }

    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxSize;

    public ShortTtlCache(long ttlMillis) {
        this(ttlMillis, 2000);
    }

    public ShortTtlCache(long ttlMillis, int maxSize) {
        this.ttlMillis = ttlMillis;
        this.maxSize = maxSize;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        Entry entry = map.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expireAt() < System.currentTimeMillis()) {
            map.remove(key, entry);
            return null;
        }
        return (T) entry.value();
    }

    public void put(String key, Object value) {
        if (value == null) {
            return;
        }
        if (map.size() >= maxSize) {
            map.clear();
        }
        map.put(key, new Entry(value, System.currentTimeMillis() + ttlMillis));
    }

    public void remove(String key) {
        map.remove(key);
    }

    public void clear() {
        map.clear();
    }
}
