-- =====================================================================
-- 00c_verify_database.sql
-- รันด้วย user postgres ที่ฐาน postgres หลัง 00a และ 00b (อ่านอย่างเดียว)
-- ส่งผลทั้ง 3 ชุดกลับมาให้ผม
-- =====================================================================

-- 1) DB ใหม่ต้อง encoding = UTF8 (ไม่งั้นข้อความภาษาไทยอาจบันทึกไม่ได้)
SELECT datname,
       pg_encoding_to_char(encoding) AS encoding,
       datcollate,
       pg_get_userbyid(datdba)       AS owner
FROM pg_database
WHERE datname IN ('wifi_register', 'wifi_register_test')
ORDER BY datname;

-- 2) role ต้องไม่ใช่ superuser
SELECT rolname, rolsuper, rolcreatedb, rolcreaterole, rolconnlimit
FROM pg_roles
WHERE rolname = 'wifi_test';

-- 3) การตั้งค่าที่เกี่ยวกับการรับ connection จากเครื่องอื่น
SELECT name, setting
FROM pg_settings
WHERE name IN ('listen_addresses', 'port', 'max_connections',
               'password_encryption', 'shared_buffers',
               'shared_preload_libraries', 'hba_file');
