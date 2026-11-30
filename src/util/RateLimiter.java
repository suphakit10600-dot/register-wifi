package util;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * จำกัดจำนวน request ต่อ key (IP) ต่อช่วงเวลา แบบ sliding window
 *
 * ปรับปรุงจากเดิม:
 * - ลบ key ที่ไม่มี request ในช่วง window ออกเป็นระยะ (เดิม memory โตไม่จำกัด)
 * - มีเพดานจำนวน key (MAX_KEYS) ถ้าเต็มจะปฏิเสธ key ใหม่ (fail closed)
 * - maxRequests <= 0 คือไม่จำกัด
 * - การเพิ่ม/ลบ key ทำผ่าน compute() จึง atomic ต่อ key ไม่นับพลาดตอน sweep
 */
public class RateLimiter {

    private static final int DEFAULT_MAX_REQUESTS = 10;

    private static final long DEFAULT_WINDOW_MS = 60000L;

    private static final int MAX_KEYS = 100000;

    private final int maxRequests;

    private final long windowMs;

    private final ConcurrentHashMap<String, Deque<Long>> requests =
            new ConcurrentHashMap<String, Deque<Long>>();

    private final AtomicLong lastSweepMs;

    public RateLimiter() {
        this(DEFAULT_MAX_REQUESTS, DEFAULT_WINDOW_MS);
    }

    public RateLimiter(int maxRequests, long windowMs) {

        this.maxRequests = maxRequests;
        this.windowMs = windowMs;
        this.lastSweepMs =
                new AtomicLong(System.currentTimeMillis());
    }

    public boolean allow(String key) {

        if (maxRequests <= 0) {
            return true;
        }

        final long now = System.currentTimeMillis();

        sweepIfDue(now);

        final boolean[] allowed = new boolean[] { false };

        requests.compute(key, (k, timestamps) -> {

            if (timestamps == null) {

                if (requests.size() >= MAX_KEYS) {
                    return null;
                }

                timestamps = new ArrayDeque<Long>();
            }

            purge(timestamps, now);

            if (timestamps.size() < maxRequests) {
                timestamps.addLast(now);
                allowed[0] = true;
            }

            return timestamps;
        });

        return allowed[0];
    }

    /**
     * จำนวน key ที่เก็บอยู่ (ใช้ตรวจ memory)
     */
    public int size() {
        return requests.size();
    }

    private void purge(Deque<Long> timestamps, long now) {

        while (!timestamps.isEmpty()
                && now - timestamps.peekFirst() > windowMs) {

            timestamps.removeFirst();
        }
    }

    private void sweepIfDue(long now) {

        long last = lastSweepMs.get();

        if (now - last < windowMs) {
            return;
        }

        if (!lastSweepMs.compareAndSet(last, now)) {
            return;
        }

        for (String key : requests.keySet()) {

            requests.computeIfPresent(key, (k, timestamps) -> {

                purge(timestamps, now);

                return timestamps.isEmpty() ? null : timestamps;
            });
        }
    }
}
