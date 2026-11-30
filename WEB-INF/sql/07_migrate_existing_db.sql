-- =====================================================================
-- 07_migrate_existing_db.sql
-- สำหรับ "ฐานข้อมูลเดิมที่ใช้งานจริง" (wifi_register) ก่อนนำโค้ดใหม่ไปใช้
-- *** ยังไม่ต้องรัน *** ต้องได้รับอนุมัติ และสำรองข้อมูลก่อนเสมอ
-- (pg_dump -Fc wifi_register > backup.dump)
--
-- ถ้าไม่รันไฟล์นี้ก่อน แล้วนำคลาสใหม่ไปใช้ การสมัครและค้นหาจะ error ทันที
-- เพราะ INSERT/SELECT อ้างคอลัมน์ router_status
--
-- สมมติฐานที่ต้องยืนยันกับเจ้าของระบบ:
--   แถวเดิมทั้งหมดถูกตั้งเป็น 'OK' เพราะไม่มีข้อมูลบอกว่า Router สร้างบัญชีสำเร็จหรือไม่
--   แถวเดิมที่เป็นแถวกำพร้า (Router ไม่เคยสร้าง) จะยังถูก lookup คืนเหมือนเดิม
-- =====================================================================

BEGIN;

-- PostgreSQL 11 ขึ้นไป: เพิ่มคอลัมน์ที่มีค่า default คงที่ไม่ rewrite ตาราง (เร็ว)
ALTER TABLE public.wifi_registrations
    ADD COLUMN IF NOT EXISTS router_status character varying(10) NOT NULL DEFAULT 'OK';

-- แถวใหม่ที่ไม่ระบุค่า ให้เริ่มที่ PENDING (โค้ดใหม่ระบุเองทุกครั้งอยู่แล้ว)
ALTER TABLE public.wifi_registrations
    ALTER COLUMN router_status SET DEFAULT 'PENDING';

ALTER TABLE public.wifi_registrations
    ADD CONSTRAINT wifi_registrations_router_status_chk
    CHECK (router_status IN ('PENDING', 'OK', 'FAILED'));

COMMIT;

-- index ของ lookup: เพิ่มเมื่อมีผล EXPLAIN ที่แสดง Seq Scan เท่านั้น (ดู 02_index_phone.sql)
-- บนฐานจริงให้ใช้แบบไม่ล็อกตาราง (ต้องรันนอก transaction block เป็นคำสั่งเดี่ยว):
-- CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_wifi_reg_phone_create_at
--     ON public.wifi_registrations (phone_num, create_at DESC);
