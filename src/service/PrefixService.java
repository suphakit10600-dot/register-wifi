package service;

import java.util.Collections;
import java.util.List;

import repository.PrefixRepository;
import util.TtlCache;

/**
 * Business logic ของคำนำหน้า
 *
 * รายการคำนำหน้าแทบไม่เปลี่ยน จึง cache ตาม TTL (วินาที) แยกตาม thai/foreign
 */
public class PrefixService {

    private final PrefixRepository repository;

    private final TtlCache<List<String>> thaiCache;

    private final TtlCache<List<String>> foreignCache;

    public PrefixService(
            PrefixRepository repository,
            int cacheTtlSeconds) {

        this.repository = repository;

        long ttlMillis = cacheTtlSeconds * 1000L;

        this.thaiCache =
                new TtlCache<List<String>>(ttlMillis);

        this.foreignCache =
                new TtlCache<List<String>>(ttlMillis);
    }

    public List<String> getPrefixes(
            final String type)
            throws Exception {

        if (type == null ||
                (!"thai".equalsIgnoreCase(type)
                &&
                !"foreign".equalsIgnoreCase(type))) {

            throw new IllegalArgumentException(
                    "type ต้องเป็น thai หรือ foreign");
        }

        TtlCache<List<String>> cache =
                "thai".equalsIgnoreCase(type)
                        ? thaiCache
                        : foreignCache;

        return cache.get(
                new TtlCache.Loader<List<String>>() {

                    @Override
                    public List<String> load()
                            throws Exception {

                        return Collections.unmodifiableList(
                                repository.findByType(type));
                    }
                });
    }
}
