-- =====================================================================
-- 99_drop_test_environment.sql
-- รันหลังทดสอบเสร็จ บนเครื่อง 10.10.98.200 ด้วย user postgres ที่ฐาน postgres
-- ลบเฉพาะฐานและ role ของงานทดสอบ ไม่แตะ wifi_register
--
-- รันทีละคำสั่ง (DROP DATABASE รันใน transaction block ไม่ได้)
-- =====================================================================

-- ตรวจให้แน่ใจก่อนว่าเป็นฐานที่ถูกต้อง
SELECT datname FROM pg_database WHERE datname = 'wifi_register_test';

-- คำสั่งที่ 1
DROP DATABASE IF EXISTS wifi_register_test WITH (FORCE);

-- คำสั่งที่ 2
DROP ROLE IF EXISTS wifi_test;
