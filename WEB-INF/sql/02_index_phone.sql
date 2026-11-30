-- =====================================================================
-- 02_index_phone.sql   (P1-07)
-- รันที่ฐาน wifi_register_test ด้วย user wifi_test
--
-- ขั้นตอนที่ถูกต้อง (ต้องมีหลักฐานก่อนเพิ่ม index):
--   1) หลังโหลดข้อมูลจำลอง (04_seed_loadtest_data.sql) ยังไม่สร้าง index นี้
--   2) รัน EXPLAIN (ANALYZE, BUFFERS) ของ query ด้านล่าง บันทึกผล "ก่อน"
--   3) รันไฟล์นี้ แล้ว EXPLAIN ซ้ำ บันทึกผล "หลัง"
--   4) เทียบเวลา ถ้าเวลาไม่ลดลง ให้ DROP INDEX
--
-- query ที่ใช้เทียบ (เหมือน WifiRegistrationRepository.findActiveByPhone):
--   EXPLAIN (ANALYZE, BUFFERS)
--   SELECT userwifi, "password", expire_date
--   FROM public.wifi_registrations
--   WHERE phone_num = '0600000042'
--     AND expire_date > CURRENT_DATE
--     AND router_status = 'OK'
--   ORDER BY create_at DESC
--   LIMIT 1;
-- =====================================================================

CREATE INDEX IF NOT EXISTS idx_wifi_reg_phone_create_at
    ON public.wifi_registrations (phone_num, create_at DESC);

ANALYZE public.wifi_registrations;
