-- =====================================================================
-- 06_cleanup_jmeter_data.sql
-- ลบเฉพาะแถวที่ JMeter สร้าง (firstname = 'LT_JM') เพื่อเริ่มรอบทดสอบใหม่
-- ไม่แตะข้อมูลจำลองพื้นฐาน (LTSEED)
-- รันที่ฐาน wifi_register_test ด้วย user wifi_test เท่านั้น ห้ามรันที่ฐาน wifi_register จริง
-- =====================================================================

SELECT current_database() AS must_be_wifi_register_test;

DELETE FROM public.wifi_registrations
WHERE firstname = 'LT_JM';

VACUUM (ANALYZE) public.wifi_registrations;
