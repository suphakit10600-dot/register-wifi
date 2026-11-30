package util;

/**
 * Cache ค่าเดียวแบบมีอายุ (TTL) สำหรับข้อมูลที่แทบไม่เปลี่ยน
 *
 * - อ่านจาก DB อีกครั้งเมื่อหมดอายุ โดยมีเพียง 1 thread ที่โหลด (single-flight)
 * - ถ้าโหลดใหม่ล้มเหลวแต่มีค่าเดิมอยู่ จะใช้ค่าเดิมต่อและลองใหม่ภายใน
 *   RETRY_AFTER_ERROR_MS เพื่อไม่ให้ทุก request ยิง DB ที่กำลังมีปัญหา
 * - ttlMillis <= 0 คือปิด cache (โหลดทุกครั้ง)
 * - ไม่ cache ค่า null
 */
public final class TtlCache<T> {

    public interface Loader<T> {
        T load() throws Exception;
    }

    private static final long RETRY_AFTER_ERROR_MS = 5000L;

    private final long ttlNanos;

    private volatile T value;
    private volatile long expiresAtNanos;

    public TtlCache(long ttlMillis) {
        this.ttlNanos = ttlMillis * 1000000L;
    }

    public T get(Loader<T> loader)
            throws Exception {

        if (ttlNanos <= 0) {
            return loader.load();
        }

        T current = value;

        if (current != null && !isExpired()) {
            return current;
        }

        synchronized (this) {

            current = value;

            if (current != null && !isExpired()) {
                return current;
            }

            try {

                T loaded = loader.load();

                if (loaded != null) {
                    value = loaded;
                    expiresAtNanos = System.nanoTime() + ttlNanos;
                }

                return loaded;

            } catch (Exception e) {

                if (current != null) {

                    expiresAtNanos = System.nanoTime()
                            + RETRY_AFTER_ERROR_MS * 1000000L;

                    return current;
                }

                throw e;
            }
        }
    }

    private boolean isExpired() {
        return System.nanoTime() - expiresAtNanos >= 0;
    }
}
