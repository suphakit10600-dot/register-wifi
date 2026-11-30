-- =====================================================================
-- 00b_create_database.sql
-- รันบนเครื่อง 10.10.98.200 ด้วย user postgres ที่ฐานข้อมูล "postgres"
-- รันเป็นคำสั่งเดียวแยกจาก 00a (CREATE DATABASE รันใน transaction block ไม่ได้)
--
-- ใช้ค่า encoding/locale เริ่มต้นของเซิร์ฟเวอร์ (เหมือนฐานจริง)
-- ตรวจหลังสร้างด้วย 00c_verify_database.sql ว่า encoding เป็น UTF8
-- =====================================================================

CREATE DATABASE wifi_register_test OWNER wifi_test;
