# register-wifi

ระบบลงทะเบียนขอใช้ WiFi สำหรับผู้ป่วยและผู้เยี่ยมในโรงพยาบาล
ผู้ใช้กรอกฟอร์มบนมือถือ ระบบสร้างชื่อผู้ใช้/รหัสผ่านชั่วคราว บันทึกลงฐานข้อมูล
แล้วสร้างบัญชีเดียวกันที่ Router (Hotspot) เพื่อให้เชื่อมต่อ WiFi ได้ทันที

> **English summary:** A guest-WiFi registration web app (Java Servlet on Tomcat 9, PostgreSQL,
> plain HTML/JS front end). A visitor fills in a form, the server generates a temporary
> username/password with an expiry date, stores it in PostgreSQL and creates the same account
> on the hotspot router through its HTTP API. A `mockMode` switch lets you run the whole flow
> without a router.

---

## สารบัญ

1. [ความสามารถ](#ความสามารถ)
2. [เทคโนโลยีที่ใช้](#เทคโนโลยีที่ใช้)
3. [โครงสร้างโปรเจ็คและหน้าที่ของแต่ละไฟล์](#โครงสร้างโปรเจ็คและหน้าที่ของแต่ละไฟล์)
4. [ระบบทำงานอย่างไร](#ระบบทำงานอย่างไร)
5. [API](#api)
6. [ฐานข้อมูล](#ฐานข้อมูล)
7. [การตั้งค่า](#การตั้งค่า)
8. [ติดตั้งและรัน](#ติดตั้งและรัน)
9. [ความปลอดภัยและประสิทธิภาพ](#ความปลอดภัยและประสิทธิภาพ)
10. [ข้อจำกัดที่ทราบ](#ข้อจำกัดที่ทราบ)

---

## ความสามารถ

- ฟอร์มลงทะเบียนภาษาไทย/อังกฤษ แยกผู้ใช้เป็น **คนไทย** และ **ชาวต่างชาติ** (ชาวต่างชาติกรอก Passport และประเทศ)
- แยกประเภทผู้ใช้เป็น **OPD**, **IPD** (ต้องกรอกเลขห้อง) และ **Visitor** (ต้องกรอกหมายเหตุ) แต่ละประเภทมีอายุบัญชีต่างกัน ตั้งค่าได้ในฐานข้อมูล
- รายการคำนำหน้าชื่อโหลดจากฐานข้อมูลตามสัญชาติ
- ตรวจความครบถ้วนของฟอร์มก่อนส่ง ถ้ากรอกหรือเลือกไม่ครบจะมี popup บอกว่าขาดช่องไหน พร้อมไฮไลต์และเลื่อนไปที่ช่องนั้น
- แจ้งเตือนผู้ใช้บนหน้าเว็บทันทีเมื่อฐานข้อมูลหลุดหรือติดต่อเซิร์ฟเวอร์ไม่ได้ (แถบสีแดงด้านบนฟอร์ม และไม่ให้ส่งฟอร์มจนกว่าระบบจะกลับมา แล้วซ่อนแถบเอง)
- ปุ่ม "ค้นหา": ผู้ที่เคยลงทะเบียนและบัญชียังไม่หมดอายุ ดึงชื่อผู้ใช้/รหัสผ่านเดิมกลับมาได้ด้วยเบอร์โทร
- แสดงชื่อผู้ใช้ รหัสผ่าน และวันหมดอายุ แล้วส่งต่อไปหน้า portal ของ Router เพื่อเข้าสู่ระบบ
- `mockMode`: ทดลองทั้งระบบโดยไม่ต้องมี Router จริง

## เทคโนโลยีที่ใช้

| ส่วน | เทคโนโลยี |
|---|---|
| Back end | Java Servlet (`javax.servlet`), Tomcat 9, คอมไพล์ด้วย `--release 8` (ทดสอบด้วย JDK 11) |
| ฐานข้อมูล | PostgreSQL (ทดสอบกับ 16) ผ่าน JDBC + HikariCP (connection pool) |
| Front end | HTML, CSS, JavaScript ล้วน ไม่ใช้เฟรมเวิร์ก |
| JSON | `org.json` |
| Log | `java.util.logging` (ผ่าน slf4j-jdk14 สำหรับ HikariCP) |
| Router | เรียก HTTP API ของ Router (Hotspot แบบ iBSG) ด้วย `HttpURLConnection` |

## โครงสร้างโปรเจ็คและหน้าที่ของแต่ละไฟล์

```
register-wifi/
├── register_get_wifi.html        หน้าฟอร์มลงทะเบียน (หน้าหลักที่ผู้ใช้เห็น)
├── index.jsp                     เปลี่ยนเส้นทางไป register_get_wifi.html
├── css/style.css                 สไตล์ของหน้าเว็บ รวมถึงไฮไลต์ช่องที่กรอกไม่ครบ
├── js/script.js                  ตรรกะฝั่งหน้าเว็บ (ดูด้านล่าง)
├── images/logo/                  โลโก้
├── docs/                         เอกสารนโยบายความเป็นส่วนตัว (PDF) ที่ลิงก์จากฟอร์ม
├── reports/                      คิวรีวินิจฉัยประสิทธิภาพของ PostgreSQL
├── src/                          ซอร์สโค้ด Java (ดูด้านล่าง)
└── WEB-INF/
    ├── web.xml                   ผูก servlet กับ URL และบล็อกไฟล์ที่ไม่ควรเปิดผ่านเว็บ
    ├── db-config.example.xml     ต้นแบบไฟล์ตั้งค่า (ไฟล์จริง db-config.xml ไม่อยู่ใน Git)
    ├── lib/                      ไลบรารีที่โค้ดใช้ (PostgreSQL JDBC, HikariCP, slf4j, org.json)
    └── sql/                      สคริปต์ SQL (ดูหัวข้อฐานข้อมูล)
```

### `src/` (Java)

เรียงเป็นชั้น: Controller → Service → Repository → ฐานข้อมูล และแยก Client ที่คุยกับ Router

| ไฟล์ | หน้าที่ |
|---|---|
| `controller/GenWifiServlet.java` | จุดเข้าของ `/api/*` รับ request, จำกัดอัตราการเรียกต่อ IP, ตรวจขนาดและรูปแบบ JSON, แปลงผลลัพธ์/ข้อผิดพลาดเป็นรหัส HTTP และ JSON |
| `service/WifiRegistrationService.java` | ตรรกะหลักของการลงทะเบียน: ตรวจข้อมูล, คำนวณวันหมดอายุ, สร้าง username/password, บันทึก DB, เรียก Router, อัปเดตสถานะ |
| `service/ExpireConfigService.java` | อ่านจำนวนวันหมดอายุของ OPD/IPD/Visitor (มี cache) |
| `service/PrefixService.java` | อ่านรายการคำนำหน้าชื่อ (มี cache) |
| `repository/WifiRegistrationRepository.java` | SQL ของตารางลงทะเบียน: บันทึก, ค้นหาด้วยเบอร์โทร, อัปเดตสถานะ Router |
| `repository/ExpireConfigRepository.java`, `PrefixRepository.java` | SQL ของตารางวันหมดอายุและคำนำหน้า |
| `client/RouterApiClient.java` | เรียก API ของ Router เพื่อสร้างบัญชี มี timeout และจำกัดจำนวนการเรียกพร้อมกัน |
| `config/ConfigLoader.java`, `AppConfig.java` | อ่านและเก็บค่าตั้งค่าจาก `WEB-INF/db-config.xml` |
| `config/DatabaseManager.java` | สร้างและดูแล connection pool (HikariCP) |
| `model/*.java` | ข้อมูลที่ส่งผ่านระหว่างชั้น: คำขอลงทะเบียน, ข้อมูลที่บันทึก, ค่าวันหมดอายุ |
| `util/UsernameGenerator.java` | สุ่ม username รูปแบบ `U<ปีเดือน>_<5 ตัว>` เช่น `U2611_AB3CD` (ตัดตัวอักษรที่สับสนง่าย) |
| `util/PasswordGenerator.java` | สุ่มรหัสผ่าน 8 ตัวด้วย `SecureRandom` |
| `util/RateLimiter.java` | จำกัดจำนวน request ต่อ IP แบบ sliding window |
| `util/TtlCache.java` | cache ในหน่วยความจำที่หมดอายุตามเวลา |
| `com/example/Servlet.java` | servlet ทดสอบที่ `/test` (ไม่เกี่ยวกับระบบหลัก) |

### `js/script.js` (ฝั่งหน้าเว็บ)

- สร้าง URL ของ API จาก `window.location` จึงทำงานได้ไม่ว่าจะเข้าผ่านพอร์ตหรือโดเมนใด
- โหลดคำนำหน้าและจำนวนวันหมดอายุจาก API เมื่อเปิดหน้าและเมื่อเปลี่ยนสัญชาติ
- แสดง/ซ่อนช่องตามสัญชาติและประเภทผู้ใช้ (Passport, เลขห้อง, VN, หมายเหตุ Visitor)
- `validateForm()` หาช่องแรกที่ยังไม่ถูกต้อง แล้วแจ้งเตือน (ภาษาไทย หรืออังกฤษเมื่อเลือกต่างชาติ)
- ป้องกันกดส่งซ้ำระหว่างรอผล
- เมื่อสำเร็จ แสดงบัญชีที่ได้ และส่งต่อไปหน้า portal ของ Router

## ระบบทำงานอย่างไร

```
ผู้ใช้ (มือถือ)                     Tomcat (แอปนี้)                      PostgreSQL        Router
     │  เปิด register_get_wifi.html     │                                    │               │
     │ ───────────────────────────────▶ │                                    │               │
     │  GET /api/prefixes, /expire-info │ ── อ่าน (มี cache) ───────────────▶ │               │
     │ ◀─────────────────────────────── │ ◀──────────────────────────────── │               │
     │                                   │                                    │               │
     │  กรอกฟอร์ม + ตรวจครบถ้วนในหน้าเว็บ │                                    │               │
     │  POST /api/create (JSON)          │                                    │               │
     │ ───────────────────────────────▶ │ 1. จำกัดอัตรา/ตรวจขนาด/ตรวจข้อมูล    │               │
     │                                   │ 2. อ่านจำนวนวันหมดอายุ              │               │
     │                                   │ 3. สุ่ม username/password           │               │
     │                                   │ 4. INSERT (router_status=PENDING) ▶ │               │
     │                                   │ 5. POST สร้างบัญชี ───────────────────────────────▶ │
     │                                   │ 6. UPDATE router_status=OK/FAILED ▶ │               │
     │ ◀─────────────────────────────── │ ตอบ username, password, expireDate  │               │
     │  ส่งต่อไป portal ของ Router เพื่อ login                                                  │
```

หลักการสำคัญ

- **บันทึก DB ก่อน แล้วค่อยเรียก Router** และเก็บสถานะ `router_status` (`PENDING` → `OK` หรือ `FAILED`) เพื่อรู้ว่ารายการไหนสร้างที่ Router ไม่สำเร็จ
- ถ้า `mockMode=false` แต่ยังไม่ได้ตั้ง `apiUrl`/`apiKey` ระบบจะตอบ `503` **ก่อนเขียน DB** จึงไม่มีรายการค้างที่ Router ไม่รู้จัก
- ถ้า username ที่สุ่มซ้ำ ระบบสุ่มใหม่และลองบันทึกอีกได้สูงสุด 3 ครั้ง
- การค้นหาด้วยเบอร์โทรคืนเฉพาะรายการที่ `router_status = 'OK'` และยังไม่หมดอายุ

### การส่งข้อมูลไปยัง Router

แอปส่ง `POST` ไปที่ `apiUrl` (JSON, UTF-8) พร้อม header `x-api-key`:

```json
{ "policy": "GuestAPI", "login": "<username>", "passwd": "<password>", "expire": "YYYY-MM-DD", "concurrent": 3 }
```

ถือว่าสำเร็จเมื่อ Router ตอบ HTTP 2xx (ไม่มี body หรือเป็น JSON ที่ไม่มี `success=false`)
ถ้าตอบ 2xx แต่เป็นหน้า HTML จะถือว่าไม่สำเร็จ ถ้า Router ช้าหรือไม่ตอบ การเรียกจะหมดเวลา (ค่าเริ่มต้นเชื่อมต่อ 2 วินาที อ่าน 5 วินาที)
และจำกัดการเรียกพร้อมกันไม่เกิน 20 รายการ เพื่อไม่ให้ Router ที่ช้าทำให้ Tomcat ค้างทั้งระบบ

## API

URL ฐาน: `/register-wifi/api` (ทุกการตอบเป็น `application/json; charset=UTF-8`)

| Method | Path | คำอธิบาย | ตัวอย่างผลลัพธ์ |
|---|---|---|---|
| GET | `/health` | ตรวจว่าแอปทำงาน (ไม่ใช้ DB) | `{"ok":true,"service":"genwifi"}` |
| GET | `/status` | ตรวจว่าฐานข้อมูลใช้งานได้ (หน้าเว็บถามทุก 20 วินาที เพื่อแจ้งผู้ใช้เมื่อ DB หลุด) ผลถูกจำไว้ 10 วินาที | `{"ok":true,"db":true}` หรือ HTTP 503 `{"ok":false,"db":false,...}` |
| GET | `/prefixes?type=thai\|foreign` | รายการคำนำหน้าชื่อ | `{"ok":true,"prefixes":["..."]}` |
| GET | `/expire-info` | จำนวนวันหมดอายุของแต่ละประเภท | `{"ok":true,"expireOpd":"1","expireIpd":"7","expireVisitor":"1"}` |
| GET | `/lookup?phone=0xxxxxxxxx` | ค้นหาบัญชีที่ยังไม่หมดอายุของเบอร์นี้ | `{"ok":true,"found":true,"username":"..","password":"..","expireDate":"YYYY-MM-DD"}` หรือ `"found":false` |
| POST | `/create` | ลงทะเบียนและสร้างบัญชี | ดูด้านล่าง |

### `POST /create`

ตัวอย่าง request (`Content-Type: application/json`):

```json
{
  "nationality": "thai",
  "phone": "0812345678",
  "prefix": "นาย",
  "firstName": "สมชาย",
  "middleName": "",
  "lastName": "ใจดี",
  "patientType": "OPD",
  "vnNumber": "",
  "roomNumber": "",
  "visitorNumber": "",
  "passport": "",
  "country": "",
  "agreeTerms": true,
  "marketingConsent": false
}
```

- `nationality`: `thai` หรือ `foreign` (ถ้า `foreign` ต้องมี `passport` และ `country`)
- `patientType`: `OPD`, `IPD` (ต้องมี `roomNumber`) หรือ `visitor` (ต้องมี `visitorNumber` ซึ่งเป็นหมายเหตุ)
- `phone`: ตัวเลข 10 หลัก
- `agreeTerms` ต้องเป็น `true`
- ข้อความแต่ละช่องยาวไม่เกิน 255 ตัวอักษร

ผลลัพธ์เมื่อสำเร็จ:

```json
{ "ok": true, "username": "U2611_AB3CD", "password": "xxxxxxxx", "expire": "2026-12-01", "expireDate": "2026-12-01" }
```

| รหัส | ความหมาย |
|---|---|
| 200 | สำเร็จ |
| 400 | ข้อมูลไม่ถูกต้อง (มีข้อความบอกสาเหตุใน `message`) |
| 413 | ข้อมูลที่ส่งมาใหญ่เกินไป (เกิน 16,384 ตัวอักษร) |
| 429 | เรียกถี่เกินกำหนด (ดู header `Retry-After`) |
| 502 | บันทึกข้อมูลแล้ว แต่ Router สร้างบัญชีไม่สำเร็จ |
| 503 | ระบบยังไม่พร้อม (ยังไม่ตั้งค่า Router หรือ connection pool เต็ม) |
| 500 | ข้อผิดพลาดภายใน (รายละเอียดอยู่ใน log ของเซิร์ฟเวอร์ ไม่ส่งให้ผู้ใช้) |

## ฐานข้อมูล

ตารางหลัก (ดู `WEB-INF/sql/01_schema.sql`)

| ตาราง | เก็บอะไร |
|---|---|
| `wifi_registrations` | ข้อมูลผู้ลงทะเบียน, username/password ที่ออกให้, วันหมดอายุ, ความยินยอม, `router_status` |
| `config_expire` | จำนวนวันหมดอายุของ OPD / IPD / Visitor (`expire_opd`, `expire_ipd`, `expire_visitor`) |
| `preface_th` | คำนำหน้าชื่อสำหรับคนไทย |
| `preface_en` | คำนำหน้าชื่อสำหรับชาวต่างชาติ |

มี `UNIQUE` บน `userwifi` (username) และ index บน `(phone_num, create_at DESC)` เพื่อให้การค้นหาด้วยเบอร์โทรเร็ว

### สคริปต์ใน `WEB-INF/sql/`

สคริปต์ชุดนี้เขียนไว้สำหรับ **สภาพแวดล้อมทดสอบ** (ชื่อฐาน `wifi_register_test`, role `wifi_test`) ปรับชื่อให้ตรงกับของคุณก่อนรัน

| ไฟล์ | ใช้ทำอะไร |
|---|---|
| `00b_create_database.sql`, `00c_verify_database.sql` | สร้างฐานข้อมูลและตรวจว่า encoding เป็น UTF-8 |
| `01_schema.sql` | สร้างตารางทั้งหมด |
| `02_index_phone.sql` | สร้าง index สำหรับค้นด้วยเบอร์โทร |
| `03_seed_reference.sql` | ข้อมูลตั้งต้น (ค่าสมมติสำหรับทดสอบ: จำนวนวันหมดอายุ, คำนำหน้า) |
| `04_seed_loadtest_data.sql` | สร้างข้อมูลจำลอง 200,000 แถวสำหรับทดสอบประสิทธิภาพ (ไม่ใช่ข้อมูลจริง) |
| `05_integrity_checks.sql` | ตรวจความถูกต้องของข้อมูลหลังทดสอบโหลด |
| `06_cleanup_jmeter_data.sql` | ลบข้อมูลที่เครื่องมือทดสอบโหลดสร้างไว้ |
| `07_migrate_existing_db.sql` | เพิ่มคอลัมน์ `router_status` ให้ฐานเดิมที่ยังไม่มี **สำรองข้อมูลก่อนรันเสมอ** |
| `99_drop_test_environment.sql` | ลบฐานและ role ทดสอบ |

ลำดับสำหรับเริ่มใหม่: `00b` → `00c` → `01` → `03` (→ `02`) จากนั้นแก้จำนวนวันหมดอายุและคำนำหน้าให้ตรงกับของจริง

## การตั้งค่า

คัดลอก `WEB-INF/db-config.example.xml` เป็น `WEB-INF/db-config.xml` แล้วแก้ค่า
**ไฟล์ `db-config.xml` มีรหัสผ่าน จึงถูกกันไว้ใน `.gitignore` ห้าม commit**

| แท็ก | ความหมาย | ค่าเริ่มต้น |
|---|---|---|
| `driver`, `url`, `username`, `password` | การเชื่อมต่อ PostgreSQL (จำเป็น) | - |
| `apiUrl` | URL ของ API สร้างบัญชีที่ Router | ว่าง |
| `apiKey` | ค่าที่ส่งใน header `x-api-key` | ว่าง |
| `mockMode` | `true` = ไม่เรียก Router จริง (ใช้ทดลอง) | `false` |
| `allowedOrigins` | โดเมนที่อนุญาตให้เรียก API ข้ามโดเมน (หน้าของโปรเจ็คนี้ไม่ต้องใช้) | ว่าง |
| `poolMaxSize`, `poolMinIdle` | ขนาด connection pool | 20, 5 |
| `dbConnectionTimeoutMs` | เวลารอ connection จาก pool | 3000 |
| `routerConnectTimeoutMs`, `routerReadTimeoutMs`, `routerMaxConcurrent` | timeout และจำนวนการเรียก Router พร้อมกัน | 2000, 5000, 20 |
| `cacheTtlSeconds` | อายุ cache ของคำนำหน้าและวันหมดอายุ (0 = ปิด) | 60 |
| `createRateLimitPerMinute`, `lookupRateLimitPerMinute` | จำนวนครั้งต่อ IP ต่อนาที (0 = ไม่จำกัด) | 10, 10 |
| `trustedProxies` | IP ของ proxy ที่เชื่อ header `X-Forwarded-For` | ว่าง (ไม่เชื่อ) |

แก้ค่าแล้วต้อง restart Tomcat (หรือ reload แอป) ค่าใหม่จึงมีผล

## ติดตั้งและรัน

ต้องมี: JDK 8 ขึ้นไป, Tomcat 9, PostgreSQL

1. **เตรียมฐานข้อมูล** ตามหัวข้อ [ฐานข้อมูล](#ฐานข้อมูล)
2. **ตั้งค่า** คัดลอก `WEB-INF/db-config.example.xml` เป็น `WEB-INF/db-config.xml` และแก้ค่า
   (ถ้ายังไม่มี Router ให้ตั้ง `mockMode` เป็น `true`)
3. **คอมไพล์** ซอร์ส Java ไปไว้ที่ `WEB-INF/classes` (ไม่มี Maven/Gradle ในโปรเจ็ค) ตัวอย่างบน Windows PowerShell:

   ```powershell
   $tomcat = 'C:\apache-tomcat-9.0.115'
   $app    = "$tomcat\webapps\register-wifi"
   $lib    = "$app\WEB-INF\lib"
   $cp     = "$tomcat\lib\servlet-api.jar;$lib\*"
   $files  = Get-ChildItem "$app\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
   New-Item -ItemType Directory -Force "$app\WEB-INF\classes" | Out-Null
   javac --release 8 -encoding UTF-8 -cp $cp -d "$app\WEB-INF\classes" $files
   ```

4. **วางโฟลเดอร์** `register-wifi` ใน `webapps` ของ Tomcat แล้วสตาร์ท Tomcat
5. **เปิดหน้าเว็บ** `http://<เครื่อง>:8080/register-wifi/register_get_wifi.html`
6. **ตรวจว่าแอปทำงาน** `http://<เครื่อง>:8080/register-wifi/api/health` ต้องตอบ `{"ok":true,...}`

## ความปลอดภัยและประสิทธิภาพ

- ความลับ (รหัสผ่าน DB, apiKey) อยู่ใน `db-config.xml` ซึ่งไม่ขึ้น Git และอยู่ใน `WEB-INF` ที่ Tomcat ไม่เปิดให้ดาวน์โหลด
- SQL ทั้งหมดใช้ `PreparedStatement` (พารามิเตอร์) ไม่ต่อสตริง
- ตรวจข้อมูลซ้ำที่ฝั่งเซิร์ฟเวอร์ (รูปแบบเบอร์โทร, ค่าที่อนุญาต, ความยาว) ไม่เชื่อการตรวจจากหน้าเว็บอย่างเดียว
- จำกัดอัตราการเรียก `create` และ `lookup` ต่อ IP และจำกัดขนาด body
- ข้อผิดพลาดภายในบันทึกใน log เท่านั้น ผู้ใช้เห็นข้อความกลาง ๆ
- ผลของ `create` และ `lookup` ตั้ง `Cache-Control: no-store`
- `web.xml` บล็อก `/src`, `/reports`, ไฟล์ `.java`, `.sql`, `.bak` ไม่ให้เปิดผ่านเว็บ
- ใช้ connection pool (HikariCP) แทนการเปิด connection ใหม่ทุก request และมี timeout ที่ทั้ง DB และ Router
- cache รายการคำนำหน้าและวันหมดอายุ ลดการอ่าน DB
- ตาราง `wifi_registrations` มี index สำหรับค้นด้วยเบอร์โทร

## ข้อจำกัดที่ทราบ

- `GET /lookup` คืนชื่อผู้ใช้และรหัสผ่านให้ผู้ที่รู้เบอร์โทร โดยไม่ยืนยันตัวตนอีกขั้น (จำกัดแค่อัตราการเรียกต่อ IP) เหมาะกับเครือข่ายภายในที่เชื่อถือได้เท่านั้น
- รหัสผ่าน WiFi เก็บเป็นข้อความธรรมดาในฐานข้อมูล เพราะต้องแสดงซ้ำเมื่อค้นหา (เป็นรหัสชั่วคราวที่หมดอายุ)
- ระบบไม่ตรวจว่าเบอร์โทรหนึ่งลงทะเบียนซ้ำหลายครั้ง
- ข้อมูลของ Router ที่ตอบกลับตรวจแค่รหัส HTTP และชนิดเนื้อหา ไม่ได้ยืนยันกับ Router ภายหลังว่าสร้างบัญชีจริง
- ยังไม่มีชุดทดสอบอัตโนมัติ (unit test) ใน repo และไม่มีเครื่องมือ build (Maven/Gradle)
- สคริปต์ SQL บางไฟล์อ้างถึงชื่อฐานและ role ของสภาพแวดล้อมทดสอบ ต้องปรับก่อนใช้กับระบบอื่น
- ข้อมูลที่ระบบเก็บเป็นข้อมูลส่วนบุคคล (ชื่อ เบอร์โทร Passport) ผู้นำไปใช้ต้องจัดการตามกฎหมายคุ้มครองข้อมูลส่วนบุคคลและนโยบายของหน่วยงาน
