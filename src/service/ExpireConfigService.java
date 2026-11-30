package service;

import model.ExpireConfig;
import repository.ExpireConfigRepository;
import util.TtlCache;

/**
 * Business logic ของวันหมดอายุ
 *
 * ข้อมูล config_expire แทบไม่เปลี่ยน จึง cache ตาม TTL (วินาที) ที่ตั้งใน
 * db-config.xml ถ้าแก้ค่าในตาราง ค่าใหม่จะมีผลภายใน TTL (หรือ restart แอป)
 */
public class ExpireConfigService {

    private final ExpireConfigRepository repository;

    private final TtlCache<ExpireConfig> cache;

    public ExpireConfigService(
            ExpireConfigRepository repository,
            int cacheTtlSeconds) {

        this.repository = repository;

        this.cache =
                new TtlCache<ExpireConfig>(
                        cacheTtlSeconds * 1000L);
    }

    public ExpireConfig getLatest()
            throws Exception {

        return cache.get(
                new TtlCache.Loader<ExpireConfig>() {

                    @Override
                    public ExpireConfig load()
                            throws Exception {

                        return loadAndValidate();
                    }
                });
    }

    private ExpireConfig loadAndValidate()
            throws Exception {

        ExpireConfig config =
                repository.findLatest();

        if (config == null) {
            throw new Exception(
                    "ไม่พบข้อมูลใน public.config_expire");
        }

        if (config.getExpireOpd() <= 0) {
            throw new Exception(
                    "expire_opd ต้องมากกว่า 0");
        }

        if (config.getExpireIpd() <= 0) {
            throw new Exception(
                    "expire_ipd ต้องมากกว่า 0");
        }

        if (config.getExpireVisitor() <= 0) {
            throw new Exception(
                    "expire_visitor ต้องมากกว่า 0");
        }

        return config;
    }

    public int getExpireDays(
            String patientType)
            throws Exception {

        ExpireConfig config =
                getLatest();

        if ("OPD".equalsIgnoreCase(patientType)) {
            return config.getExpireOpd();
        }

        if ("IPD".equalsIgnoreCase(patientType)) {
            return config.getExpireIpd();
        }

        if ("visitor".equalsIgnoreCase(patientType)) {
            return config.getExpireVisitor();
        }

        throw new Exception(
                "patientType ไม่ถูกต้อง: "
                + patientType);
    }
}
