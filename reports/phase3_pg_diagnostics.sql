-- =====================================================================
-- Phase 3: PostgreSQL 16 diagnostics for wifi_register
-- ทุกคำสั่งในส่วน A-H เป็น READ-ONLY (SELECT/SHOW) ไม่เปลี่ยนข้อมูลหรือ config
-- ส่วน I (EXPLAIN) ใช้กับ TEST database เท่านั้น
-- ส่วน J (DDL) ห้ามรันจนกว่าจะได้รับอนุมัติ
-- ไม่มีข้อมูลผลลัพธ์จริงในไฟล์นี้ (ยังไม่ได้รันกับ DB ใด ๆ)
-- =====================================================================

-- ---------------------------------------------------------------------
-- A. Version และ config ที่เกี่ยวกับ capacity
-- วัตถุประสงค์: ดูว่า max_connections ฯลฯ พอกับ pool + แอปอื่นบน PG ตัวเดียวกันหรือไม่
-- ผลกระทบ: ไม่มี
-- ---------------------------------------------------------------------
SELECT version();

SELECT name, setting, unit, source
FROM pg_settings
WHERE name IN (
  'max_connections','superuser_reserved_connections','shared_buffers','work_mem',
  'effective_cache_size','maintenance_work_mem','max_wal_size','checkpoint_timeout',
  'synchronous_commit','autovacuum','log_min_duration_statement',
  'idle_in_transaction_session_timeout','statement_timeout','lock_timeout',
  'shared_preload_libraries','track_io_timing'
)
ORDER BY name;

-- ---------------------------------------------------------------------
-- B. Connection: ใช้ไปเท่าไรเทียบกับ limit, active/idle แยกตามสถานะ
-- ผลกระทบ: ไม่มี (อ่าน pg_stat_activity)
-- ---------------------------------------------------------------------
SELECT (SELECT setting::int FROM pg_settings WHERE name = 'max_connections') AS max_connections,
       count(*)                                                              AS client_backends,
       count(*) FILTER (WHERE state = 'active')                              AS active,
       count(*) FILTER (WHERE state = 'idle')                                AS idle,
       count(*) FILTER (WHERE state = 'idle in transaction')                 AS idle_in_txn
FROM pg_stat_activity
WHERE backend_type = 'client backend';

-- แยกตาม database/application/user (ดูว่าแอปอื่นบน PG เดียวกันกิน connection เท่าไร)
SELECT datname, usename, application_name, state, count(*) AS n
FROM pg_stat_activity
WHERE backend_type = 'client backend'
GROUP BY datname, usename, application_name, state
ORDER BY n DESC;

-- Idle connection ที่ค้างนาน
SELECT pid, datname, usename, state, now() - state_change AS idle_for, left(query, 80) AS last_query
FROM pg_stat_activity
WHERE backend_type = 'client backend' AND state IN ('idle','idle in transaction')
ORDER BY idle_for DESC
LIMIT 20;

-- Limit ระดับ role และ database
SELECT rolname, rolconnlimit FROM pg_roles WHERE rolconnlimit <> -1;
SELECT datname, datconnlimit FROM pg_database WHERE datconnlimit <> -1;

-- ---------------------------------------------------------------------
-- C. Long running query (> 5 วินาที) และ wait event
-- ---------------------------------------------------------------------
SELECT pid, now() - query_start AS runtime, state, wait_event_type, wait_event, left(query, 120) AS query
FROM pg_stat_activity
WHERE backend_type = 'client backend'
  AND state <> 'idle'
  AND pid <> pg_backend_pid()
  AND now() - query_start > interval '5 seconds'
ORDER BY runtime DESC;

-- ---------------------------------------------------------------------
-- D. Slow query ผ่าน pg_stat_statements
-- ต้องมี shared_preload_libraries = 'pg_stat_statements' (ต้อง restart PG = การเปลี่ยน config
-- ต้องขออนุมัติ) แล้วรัน CREATE EXTENSION pg_stat_statements; ใน database
-- หมายเหตุ: ไม่มี percentile (P95/P99) ใน view นี้ ใช้ผล JMeter/access log (%D) แทน
-- ---------------------------------------------------------------------
SELECT left(query, 100) AS query, calls,
       round(total_exec_time::numeric, 1) AS total_ms,
       round(mean_exec_time::numeric, 3)  AS mean_ms,
       round(max_exec_time::numeric, 1)   AS max_ms,
       round(stddev_exec_time::numeric, 3) AS stddev_ms,
       rows, shared_blks_hit, shared_blks_read
FROM pg_stat_statements
WHERE dbid = (SELECT oid FROM pg_database WHERE datname = 'wifi_register')
ORDER BY total_exec_time DESC
LIMIT 20;

-- ---------------------------------------------------------------------
-- E. Table: ขนาด, seq scan, dead tuple, vacuum/analyze
-- ---------------------------------------------------------------------
SELECT relname,
       n_live_tup, n_dead_tup,
       seq_scan, seq_tup_read, idx_scan,
       n_tup_ins, n_tup_upd, n_tup_del,
       last_autovacuum, last_autoanalyze, last_vacuum, last_analyze,
       pg_size_pretty(pg_total_relation_size(relid)) AS total_size,
       pg_size_pretty(pg_relation_size(relid))       AS table_size,
       pg_size_pretty(pg_indexes_size(relid))        AS index_size
FROM pg_stat_user_tables
ORDER BY pg_total_relation_size(relid) DESC;

-- ---------------------------------------------------------------------
-- F. Index usage (ดูก่อนเสนอ/ลบ index ใด ๆ)
-- ---------------------------------------------------------------------
SELECT s.relname, s.indexrelname, s.idx_scan,
       pg_size_pretty(pg_relation_size(s.indexrelid)) AS size
FROM pg_stat_user_indexes s
ORDER BY s.relname, s.idx_scan;

SELECT tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public' AND tablename IN ('wifi_registrations','config_expire','preface_th','preface_en');

-- ---------------------------------------------------------------------
-- G. Lock และ blocking (รันซ้ำระหว่างโหลดเทสต์)
-- ---------------------------------------------------------------------
SELECT a.pid AS blocked_pid, pg_blocking_pids(a.pid) AS blocked_by,
       now() - a.query_start AS waiting_for, a.wait_event_type, a.wait_event,
       left(a.query, 100) AS blocked_query
FROM pg_stat_activity a
WHERE cardinality(pg_blocking_pids(a.pid)) > 0;

SELECT locktype, mode, granted, count(*) AS n
FROM pg_locks
GROUP BY locktype, mode, granted
ORDER BY n DESC;

-- ---------------------------------------------------------------------
-- H. สถิติ database รวม (deadlock, rollback, cache hit, temp file)
-- เก็บค่าก่อน/หลังเทสต์แล้วนำมาลบกัน
-- ---------------------------------------------------------------------
SELECT datname, numbackends, xact_commit, xact_rollback, deadlocks, conflicts,
       temp_files, temp_bytes, blks_read, blks_hit,
       round(100.0 * blks_hit / NULLIF(blks_hit + blks_read, 0), 2) AS cache_hit_pct,
       stats_reset
FROM pg_stat_database
WHERE datname = 'wifi_register';

-- ---------------------------------------------------------------------
-- I. Execution plan ของ query ที่แอปใช้จริง (TEST DATABASE เท่านั้น)
-- SELECT: EXPLAIN ANALYZE รัน query จริงแต่ไม่แก้ข้อมูล
-- INSERT: EXPLAIN ANALYZE รัน INSERT จริง จึงครอบด้วย BEGIN/ROLLBACK
-- ใช้เบอร์/ข้อมูลสมมติ ห้ามใช้ข้อมูลลูกค้าจริง
-- ---------------------------------------------------------------------

-- I-1  ExpireConfigRepository.findLatest()
EXPLAIN (ANALYZE, BUFFERS)
SELECT expire_opd, expire_ipd, expire_visitor
FROM public.config_expire
ORDER BY id DESC
LIMIT 1;

-- I-2  PrefixRepository.findByType()  (thai)
EXPLAIN (ANALYZE, BUFFERS)
SELECT pre_name AS name FROM preface_th ORDER BY create_at;

-- I-3  PrefixRepository.findByType()  (foreign)
EXPLAIN (ANALYZE, BUFFERS)
SELECT name_type_patient AS name FROM preface_en ORDER BY create_at;

-- I-4  WifiRegistrationRepository.findActiveByPhone()
EXPLAIN (ANALYZE, BUFFERS)
SELECT userwifi, "password", expire_date
FROM public.wifi_registrations
WHERE phone_num = '0900000001'
  AND expire_date > CURRENT_DATE
ORDER BY create_at DESC
LIMIT 1;

-- I-5  WifiRegistrationRepository.save()  (ย่อเหลือคอลัมน์ NOT NULL)
BEGIN;
EXPLAIN (ANALYZE, BUFFERS)
INSERT INTO public.wifi_registrations
  (id, id_card, firstname, lastname, phone_num, userwifi, "password", expire_date, create_at)
VALUES
  (gen_random_uuid(), '', 'PERFTEST', 'PERFTEST', '0900000001', 'PERF_PLAN_001', 'x', CURRENT_DATE + 1, now());
ROLLBACK;

-- ---------------------------------------------------------------------
-- J. DDL ที่เสนอ (ห้ามรันจนกว่าจะอนุมัติ และต้องมีผล I-4 ที่แสดง Seq Scan
--    บนตารางขนาดจริงก่อน)
-- เหตุผล: query I-4 กรองด้วย phone_num (เท่ากับ) แล้วเรียง create_at DESC LIMIT 1
--         ตารางตอนนี้มีเฉพาะ PK(id) และ UNIQUE(userwifi) จึงไม่มี index ที่ช่วย query นี้
-- ผลกระทบ: INSERT ช้าลงเล็กน้อย (มี index เพิ่ม 1 ตัว) CONCURRENTLY ไม่ล็อกการเขียน
--          แต่ห้ามรันใน transaction block
-- วัดก่อน/หลัง: Execution Time และ Buffers ของ I-4, จำนวน seq_scan ในส่วน E
-- ---------------------------------------------------------------------
-- CREATE INDEX CONCURRENTLY idx_wifi_reg_phone_created
--     ON public.wifi_registrations (phone_num, create_at DESC);
