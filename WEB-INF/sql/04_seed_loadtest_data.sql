-- =====================================================================
-- 04_seed_loadtest_data.sql
-- รันที่ฐาน wifi_register_test ด้วย user wifi_test
--
-- สร้างข้อมูลจำลอง 200,000 แถว (ไม่ใช่ข้อมูลลูกค้าจริง) เพื่อให้ตารางมีขนาดใกล้ใช้งานจริง
-- ปริมาณจริงต่อวัน/เดือนยังไม่ทราบ (คำถามข้อ 7) ปรับจำนวนได้ที่ generate_series
--
-- ข้อกำหนดของข้อมูลจำลอง
--   firstname = 'LTSEED'      -> ใช้ลบ/แยกออกจากข้อมูลที่ JMeter สร้าง (LT_JM)
--   phone_num = '06' + 8 หลัก -> JMeter ใช้เบอร์ขึ้นต้น 09 จึงไม่ชนกัน
--   userwifi  = 'SEED_...'    -> ไม่ชนกับรูปแบบ U<yyMM>_xxxxx ของแอป
--   router_status = 'OK'      -> lookup เจอ
--   expire_date ผสมทั้งหมดอายุแล้ว/ยังไม่หมดอายุ
-- รันซ้ำได้ (ไม่เพิ่มถ้ามี LTSEED อยู่แล้ว)
-- =====================================================================

INSERT INTO public.wifi_registrations
    (id, type_nationality, nationality, id_card, phone_num, firstname, lastname,
     type_patient, consent_accept_policy, consent_accept_info, create_at,
     userwifi, "password", expire_date, preface_name, router_status)
SELECT gen_random_uuid(),
       'thai',
       'ไทย',
       '',
       '06' || lpad(g::text, 8, '0'),
       'LTSEED',
       'DATA',
       (ARRAY['OPD', 'IPD', 'visitor'])[1 + (g % 3)],
       true,
       false,
       now() - (g % 365) * interval '1 day' - (g % 86400) * interval '1 second',
       'SEED_' || lpad(g::text, 8, '0'),
       'seedpass',
       CURRENT_DATE + ((g % 400) - 200),
       'นาย',
       'OK'
FROM generate_series(1, 200000) AS g
WHERE NOT EXISTS (
    SELECT 1 FROM public.wifi_registrations WHERE firstname = 'LTSEED'
);

ANALYZE public.wifi_registrations;

-- ตรวจผล
SELECT count(*)                                       AS rows_total,
       count(*) FILTER (WHERE expire_date > CURRENT_DATE) AS not_expired,
       count(DISTINCT phone_num)                      AS distinct_phones
FROM public.wifi_registrations
WHERE firstname = 'LTSEED';
