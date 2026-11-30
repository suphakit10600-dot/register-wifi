-- =====================================================================
-- 03_seed_reference.sql
-- รันที่ฐาน wifi_register_test ด้วย user wifi_test
--
-- ข้อมูลอ้างอิงสำหรับ "ทดสอบเท่านั้น" ค่าเหล่านี้เป็นค่าสมมติ ไม่ใช่ค่าจริงของโรงพยาบาล
-- (expire เป็นจำนวนวัน) รันซ้ำได้ ไม่เพิ่มซ้ำถ้ามีข้อมูลแล้ว
-- =====================================================================

INSERT INTO public.config_expire (expire_opd, expire_ipd, expire_visitor)
SELECT '1', '7', '1'
WHERE NOT EXISTS (SELECT 1 FROM public.config_expire);

INSERT INTO public.preface_th (pre_name, create_at)
SELECT t.name, now() + t.ord * interval '1 second'
FROM unnest(ARRAY['นาย', 'นาง', 'นางสาว', 'เด็กชาย', 'เด็กหญิง'])
         WITH ORDINALITY AS t(name, ord)
WHERE NOT EXISTS (SELECT 1 FROM public.preface_th);

INSERT INTO public.preface_en (name_type_patient, create_at)
SELECT t.name, now() + t.ord * interval '1 second'
FROM unnest(ARRAY['Mr.', 'Mrs.', 'Ms.', 'Miss', 'Dr.'])
         WITH ORDINALITY AS t(name, ord)
WHERE NOT EXISTS (SELECT 1 FROM public.preface_en);
