-- =====================================================================
-- 05_integrity_checks.sql   (อ่านอย่างเดียว)
-- รันที่ฐาน wifi_register_test หลังจบการโหลดเทสต์แต่ละรอบ
--
-- เกณฑ์ "Data Integrity = 100%" ใช้ผลจากไฟล์นี้ ไม่ใช่ความรู้สึก
-- JMeter ต้องส่ง firstName = 'LT_JM' ทุก request (ตั้งไว้ใน test plan แล้ว)
-- =====================================================================

-- A) จำนวนแถวที่ JMeter สร้าง แยกตามสถานะ
--    mockMode=true  : ต้องมีแต่ OK และ "จำนวนแถว = จำนวน response 200 ใน JMeter"
--    mockMode=false : OK = Router สำเร็จ, FAILED = Router ล้มเหลว, PENDING ต้องเป็น 0
SELECT router_status, count(*) AS rows
FROM public.wifi_registrations
WHERE firstname = 'LT_JM'
GROUP BY router_status
ORDER BY router_status;

-- B) PENDING ที่ค้าง (ต้อง = 0 หลังจบทดสอบ 1 นาที ถ้าไม่ใช่ = แถวที่สถานะไม่ถูกอัปเดต)
SELECT count(*) AS stuck_pending
FROM public.wifi_registrations
WHERE router_status = 'PENDING'
  AND create_at < now() - interval '1 minute';

-- C) username ซ้ำ (ต้องไม่มีแถว; UNIQUE กันไว้แล้ว ตรวจซ้ำเป็นหลักฐาน)
SELECT userwifi, count(*) AS n
FROM public.wifi_registrations
GROUP BY userwifi
HAVING count(*) > 1;

-- D) วันหมดอายุต้องเท่ากับ (วันที่สร้าง + จำนวนวันตาม config ของประเภทนั้น)
--    ถ้าการทดสอบข้ามเที่ยงคืน จะพบความต่าง 1 วันได้ ให้ดูเวลาสร้างประกอบ
SELECT w.type_patient,
       count(*) AS rows,
       count(*) FILTER (
           WHERE (w.expire_date - w.create_at::date) <>
                 CASE lower(w.type_patient)
                     WHEN 'opd' THEN c.expire_opd::int
                     WHEN 'ipd' THEN c.expire_ipd::int
                     ELSE c.expire_visitor::int
                 END
       ) AS expire_mismatch
FROM public.wifi_registrations w
CROSS JOIN LATERAL (
    SELECT * FROM public.config_expire ORDER BY id DESC LIMIT 1
) c
WHERE w.firstname = 'LT_JM'
GROUP BY w.type_patient
ORDER BY w.type_patient;

-- E) ฟิลด์บังคับต้องไม่ว่างในแถวจาก JMeter (ต้อง = 0)
SELECT count(*) AS bad_rows
FROM public.wifi_registrations
WHERE firstname = 'LT_JM'
  AND (phone_num !~ '^[0-9]{10}$'
       OR preface_name IS NULL
       OR lastname = ''
       OR userwifi = ''
       OR "password" = ''
       OR expire_date IS NULL
       OR consent_accept_policy IS NOT TRUE);

-- F) deadlock ของ DB นี้ (เกณฑ์ = 0) ให้บันทึกค่าก่อนเริ่มและหลังจบ แล้วดูผลต่าง
SELECT datname, deadlocks, xact_commit, xact_rollback, conflicts, temp_files
FROM pg_stat_database
WHERE datname = current_database();

-- G) การเชื่อมต่อขณะนี้ (ดูว่า pool ไม่รั่ว: ต้องไม่เกิน poolMaxSize + 2-3)
SELECT state, count(*) AS connections
FROM pg_stat_activity
WHERE datname = current_database()
GROUP BY state
ORDER BY state;
