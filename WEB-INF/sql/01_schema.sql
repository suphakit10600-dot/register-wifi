-- =====================================================================
-- 01_schema.sql
-- รันที่ฐาน wifi_register_test ด้วย user wifi_test (เจ้าของ DB)
--
-- schema เวอร์ชันที่โค้ดใหม่ต้องใช้ ต่างจาก create_data.sql เดิมดังนี้
--   1) wifi_registrations.router_status (PENDING/OK/FAILED)      [P1-04]
--   2) preface_th / preface_en มี PRIMARY KEY และ create_at เป็น
--      timestamptz NOT NULL DEFAULT now()                         [P1-14]
-- ที่เหลือเหมือนเดิมทุกคอลัมน์ ไม่ตัด/ไม่เปลี่ยนชนิดข้อมูลของตารางหลัก
--
-- ยังไม่มี index ของ lookup ตั้งใจไว้ เพื่อวัด baseline ก่อน (ดู 02_index_phone.sql)
-- รันซ้ำได้ (IF NOT EXISTS)
-- =====================================================================

-- ไม่ให้ role อื่นเข้าฐานทดสอบนี้โดยไม่ตั้งใจ
REVOKE ALL ON DATABASE wifi_register_test FROM PUBLIC;

CREATE TABLE IF NOT EXISTS public.config_expire
(
    id             serial PRIMARY KEY,
    expire_opd     character varying(255),
    expire_ipd     character varying(255),
    expire_visitor character varying
);

CREATE TABLE IF NOT EXISTS public.preface_th
(
    id        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    pre_name  character varying(255),
    create_at timestamp with time zone NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.preface_en
(
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name_type_patient character varying,
    create_at         timestamp with time zone NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.wifi_registrations
(
    id                    uuid NOT NULL,
    type_nationality      character varying(255),
    passport_num          character varying(255),
    nationality           character varying(255),
    id_card               character varying(13) NOT NULL,
    phone_num             character varying(10),
    firstname             character varying(255) NOT NULL,
    middle_name           character varying(255),
    lastname              character varying(255) NOT NULL,
    type_patient          character varying(10),
    vn_patient            character varying(255),
    num_room              character varying(255),
    consent_accept_policy boolean,
    consent_accept_info   boolean,
    create_at             timestamp without time zone,
    userwifi              character varying(255) NOT NULL,
    password              character varying(255) NOT NULL,
    expire_date           date,
    preface_name          character varying(255),
    visitor_comment       character varying(255),
    router_status         character varying(10) NOT NULL DEFAULT 'PENDING',
    CONSTRAINT wifi_registrations_pkey PRIMARY KEY (id),
    CONSTRAINT wifi_registrations_userwifi_key UNIQUE (userwifi),
    CONSTRAINT wifi_registrations_router_status_chk
        CHECK (router_status IN ('PENDING', 'OK', 'FAILED'))
);
