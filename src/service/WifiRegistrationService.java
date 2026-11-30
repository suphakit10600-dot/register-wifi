package service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.json.JSONObject;

import client.RouterApiClient;
import model.CreateWifiRequest;
import model.WifiRegistration;
import repository.WifiRegistrationRepository;
import util.PasswordGenerator;
import util.UsernameGenerator;

/**
 * Business Logic หลักของการสมัคร WiFi
 *
 * ลำดับการทำงาน:
 * 1. Validate
 * 2. อ่าน expire จาก DB (cache)
 * 3. Generate username/password
 * 4. บันทึก PostgreSQL (router_status = PENDING, หรือ OK เมื่อ mockMode)
 *    - ถ้า username ซ้ำ (SQLState 23505) สุ่มใหม่แล้วลองอีก ไม่เกิน 3 ครั้ง
 * 5. สร้าง account ที่ Router แล้วอัปเดต router_status เป็น OK หรือ FAILED
 *
 * lookup จะคืนเฉพาะแถวที่ router_status = OK จึงไม่คืน credential ที่ Router
 * ไม่เคยสร้าง
 */
public class WifiRegistrationService {

    private static final Logger LOG =
            Logger.getLogger(WifiRegistrationService.class.getName());

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_OK = "OK";
    public static final String STATUS_FAILED = "FAILED";

    static final int MAX_SAVE_ATTEMPTS = 3;

    static final int MAX_TEXT_LENGTH = 255;

    private final WifiRegistrationRepository repository;
    private final ExpireConfigService expireService;
    private final RouterApiClient routerClient;
    private final boolean mockMode;

    public WifiRegistrationService(
            WifiRegistrationRepository repository,
            ExpireConfigService expireService,
            RouterApiClient routerClient,
            boolean mockMode) {

        this.repository = repository;
        this.expireService = expireService;
        this.routerClient = routerClient;
        this.mockMode = mockMode;
    }

    public JSONObject create(
            CreateWifiRequest request)
            throws Exception {

        // 1. Validate
        String validationError = validate(request);

        if (validationError != null) {
            throw new IllegalArgumentException(
                    validationError);
        }

        // 1.1 ถ้าไม่ใช่ mock แต่ยังไม่ได้ตั้งค่า Router (apiUrl/apiKey ว่าง)
        //     ให้ปฏิเสธก่อนเขียน DB จะได้ไม่เกินแถวที่ Router ไม่เคยสร้างบัญชี
        if (!mockMode && !routerClient.isConfigured()) {

            throw new RouterNotConfiguredException(
                    "ระบบยังไม่พร้อมสร้างบัญชี WiFi กรุณาติดต่อเจ้าหน้าที่");
        }

        // 2. อ่านจำนวนวันหมดอายุ (cache ตาม TTL)
        int expireDays = expireService.getExpireDays(
                request.getPatientType());

        LocalDate expireDate = LocalDate.now()
                .plusDays(expireDays);

        String expire = expireDate.format(
                DateTimeFormatter.ISO_LOCAL_DATE);

        // 3-4. Generate + บันทึก DB (retry เมื่อ username ซ้ำ)
        String password = PasswordGenerator.generate();

        WifiRegistration data = null;

        for (int attempt = 1; attempt <= MAX_SAVE_ATTEMPTS; attempt++) {

            String username = UsernameGenerator.generate();

            WifiRegistration candidate = buildRegistration(
                    request,
                    username,
                    password,
                    expireDate);

            candidate.setRouterStatus(
                    mockMode ? STATUS_OK : STATUS_PENDING);

            try {

                repository.save(candidate);

                data = candidate;

                break;

            } catch (SQLException e) {

                boolean duplicate =
                        WifiRegistrationRepository
                                .SQLSTATE_UNIQUE_VIOLATION
                                .equals(e.getSQLState());

                if (!duplicate || attempt == MAX_SAVE_ATTEMPTS) {
                    throw e;
                }

                LOG.log(Level.WARNING,
                        "username ซ้ำ สุ่มใหม่ (ครั้งที่ {0})",
                        attempt);
            }
        }

        LOG.log(Level.FINE, "WiFi registration saved id={0}",
                data.getId());

        // 5. สร้างบัญชีที่ Router
        if (!mockMode) {

            JSONObject routerResult;

            try {

                routerResult = routerClient.createAccount(
                        data.getUsername(),
                        data.getPassword(),
                        expire);

            } catch (Exception e) {

                routerResult = new JSONObject()
                        .put("success", false)
                        .put("message", "Router call failed: "
                                + e.getClass().getSimpleName()
                                + ": " + e.getMessage());
            }

            boolean success = routerResult.optBoolean(
                    "success",
                    false);

            markRouterStatus(
                    data.getId(),
                    success ? STATUS_OK : STATUS_FAILED);

            if (!success) {

                throw new RouterCreateException(
                        "บันทึกข้อมูลแล้ว แต่ Router ไม่สามารถสร้างบัญชี WiFi ได้",
                        routerResult);
            }
        }

        return new JSONObject()
                .put("ok", true)
                .put("username", data.getUsername())
                .put("password", data.getPassword())
                .put("expire", expire)
                .put("expireDate", expire);
    }

    /**
     * อัปเดต router_status ถ้าอัปเดตไม่ได้ให้บันทึก log เท่านั้น
     * ไม่ทำให้ผลของการสมัครเปลี่ยน (Router ได้ผลไปแล้ว)
     */
    private void markRouterStatus(
            UUID id,
            String status) {

        try {

            if (!repository.updateRouterStatus(id, status)) {

                LOG.log(Level.SEVERE,
                        "ไม่พบแถวเพื่ออัปเดต router_status id={0}",
                        id);
            }

        } catch (Exception e) {

            LOG.log(Level.SEVERE,
                    "อัปเดต router_status ไม่สำเร็จ id=" + id
                            + " status=" + status,
                    e);
        }
    }

    /**
     * ค้นหาว่าเบอร์นี้เคยลงทะเบียนไว้แล้วหรือยัง และยังไม่หมดอายุ
     * ใช้กับปุ่ม "ค้นหา (สำหรับผู้รับบริการที่เคยลงทะเบียนแล้ว)"
     */
    public Optional<WifiRegistration> findActiveByPhone(
            String phoneNum)
            throws Exception {

        if (phoneNum == null ||
                !phoneNum.matches("\\d{10}")) {

            throw new IllegalArgumentException(
                    "เบอร์โทรศัพท์ไม่ถูกต้อง");
        }

        return repository.findActiveByPhone(phoneNum);
    }

    /**
     * สร้างข้อมูลสำหรับบันทึก Database
     */
    private WifiRegistration buildRegistration(
            CreateWifiRequest request,
            String username,
            String password,
            LocalDate expireDate) {

        WifiRegistration data = new WifiRegistration();

        data.setId(UUID.randomUUID());

        // thai / foreign
        data.setTypeNationality(request.getNationality());

        data.setPassportNum(emptyToNull(request.getPassport()));

        // Thai -> ไทย, Foreign -> country ที่ผู้ใช้กรอก
        if ("foreign".equalsIgnoreCase(
                request.getNationality())) {

            data.setNationality(request.getCountry());

        } else {

            data.setNationality("ไทย");
        }

        // ไม่เก็บบัตรประชาชนแล้ว แต่คอลัมน์ id_card เป็น NOT NULL จึงบันทึก ""
        data.setIdCard("");

        data.setPhoneNum(request.getPhone());

        data.setFirstname(request.getFirstName());

        data.setMiddleName(emptyToNull(request.getMiddleName()));

        data.setLastname(request.getLastName());

        // OPD / IPD / visitor
        data.setTypePatient(request.getPatientType());

        data.setVnPatient(emptyToNull(request.getVnNumber()));

        data.setNumRoom(emptyToNull(request.getRoomNumber()));

        // หมายเหตุ (Visitor)
        data.setVisitorComment(emptyToNull(request.getVisitorNumber()));

        data.setConsentAcceptPolicy(request.isAgreeTerms());

        data.setConsentAcceptInfo(request.isMarketingConsent());

        data.setUsername(username);

        data.setPassword(password);

        data.setExpireDate(expireDate);

        data.setPrefaceName(emptyToNull(request.getPrefix()));

        return data;
    }

    /**
     * Validate ข้อมูล
     */
    private String validate(
            CreateWifiRequest request) {

        if (request == null) {
            return "ไม่พบข้อมูล request";
        }

        if (request.getPhone() == null ||
                !request.getPhone().matches("\\d{10}")) {

            return "เบอร์โทรศัพท์ต้องเป็นตัวเลข 10 หลัก";
        }

        if (isBlank(request.getPrefix())) {
            return "กรุณาเลือกคำนำหน้า";
        }

        if (isBlank(request.getFirstName())) {
            return "กรุณากรอกชื่อ";
        }

        if (isBlank(request.getLastName())) {
            return "กรุณากรอกนามสกุล";
        }

        if (isBlank(request.getNationality())) {
            return "กรุณาระบุสัญชาติ";
        }

        if (!"thai".equalsIgnoreCase(request.getNationality())
                &&
                !"foreign".equalsIgnoreCase(request.getNationality())) {

            return "สัญชาติไม่ถูกต้อง";
        }

        if (request.getPatientType() == null ||
                (!"IPD".equalsIgnoreCase(request.getPatientType())
                        &&
                        !"OPD".equalsIgnoreCase(request.getPatientType())
                        &&
                        !"visitor".equalsIgnoreCase(
                                request.getPatientType()))) {

            return "ประเภทผู้ป่วยไม่ถูกต้อง";
        }

        if (!request.isAgreeTerms()) {
            return "กรุณายอมรับเงื่อนไขการใช้งาน";
        }

        // บัตรประชาชน: ปิด validation ไว้ (Frontend ไม่มีช่องกรอกแล้ว)

        if ("foreign".equalsIgnoreCase(request.getNationality())) {

            if (isBlank(request.getPassport())) {
                return "กรุณากรอก Passport";
            }

            if (isBlank(request.getCountry())) {
                return "กรุณาระบุประเทศ";
            }
        }

        if ("IPD".equalsIgnoreCase(request.getPatientType())) {

            if (isBlank(request.getRoomNumber())) {
                return "กรุณากรอกหมายเลขห้อง";
            }
        }

        // Visitor ต้องกรอกหมายเหตุ (ตรงกับหน้าเว็บที่บังคับกรอก)
        if ("visitor".equalsIgnoreCase(request.getPatientType())) {

            if (isBlank(request.getVisitorNumber())) {
                return "กรุณากรอกหมายเหตุ (Visitor)";
            }
        }

        // ความยาวต้องไม่เกิน varchar(255) ของคอลัมน์ใน DB
        if (tooLong(request.getPrefix())
                || tooLong(request.getFirstName())
                || tooLong(request.getMiddleName())
                || tooLong(request.getLastName())
                || tooLong(request.getPassport())
                || tooLong(request.getCountry())
                || tooLong(request.getRoomNumber())
                || tooLong(request.getVnNumber())
                || tooLong(request.getVisitorNumber())) {

            return "ข้อมูลยาวเกินกำหนด (ไม่เกิน "
                    + MAX_TEXT_LENGTH + " ตัวอักษร)";
        }

        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private boolean tooLong(String value) {
        return value != null && value.length() > MAX_TEXT_LENGTH;
    }

    /**
     * แปลง String ว่างเป็น null
     */
    private String emptyToNull(String value) {

        if (value == null || value.trim().isEmpty()) {
            return null;
        }

        return value;
    }

    /**
     * ยังไม่ได้ตั้งค่า Router (apiUrl/apiKey ว่าง) และไม่ได้เปิด mockMode
     * โยนก่อนเขียน DB เสมอ จึงไม่มีข้อมูลค้าง
     */
    public static class RouterNotConfiguredException
            extends Exception {

        private static final long serialVersionUID = 1L;

        public RouterNotConfiguredException(String message) {
            super(message);
        }
    }

    /**
     * ใช้แยก error ของ Router ออกจาก error ทั่วไป
     */
    public static class RouterCreateException
            extends Exception {

        private static final long serialVersionUID = 1L;

        private final JSONObject routerResult;

        public RouterCreateException(
                String message,
                JSONObject routerResult) {

            super(message);

            this.routerResult = routerResult;
        }

        public JSONObject getRouterResult() {
            return routerResult;
        }
    }
}
