package controller;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.servlet.ServletConfig;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import client.RouterApiClient;
import config.AppConfig;
import config.ConfigLoader;
import config.DatabaseManager;
import model.CreateWifiRequest;
import model.ExpireConfig;
import model.WifiRegistration;
import repository.ExpireConfigRepository;
import repository.PrefixRepository;
import repository.WifiRegistrationRepository;
import service.ExpireConfigService;
import service.PrefixService;
import service.WifiRegistrationService;
import service.WifiRegistrationService.RouterCreateException;
import service.WifiRegistrationService.RouterNotConfiguredException;
import util.RateLimiter;

/**
 * Controller ของ /api/*
 *
 * หน้าที่:
 * - รับ HTTP request
 * - CORS
 * - route endpoint
 * - parse JSON
 * - ส่ง response
 *
 * ไม่ทำ SQL / Router API / Generate password เอง
 *
 * หมายเหตุด้านความปลอดภัย: response ที่ส่งให้ client ไม่มีชื่อ exception หรือ
 * รายละเอียดภายใน (บันทึกไว้ใน log ของเซิร์ฟเวอร์แทน)
 */
public class GenWifiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /**
     * ขนาด request body สูงสุด (ตัวอักษร) ฟอร์มปกติมีไม่ถึง 1 KB
     */
    private static final int MAX_BODY_CHARS = 16384;

    private AppConfig config;
    private DatabaseManager database;

    private PrefixService prefixService;
    private ExpireConfigService expireService;
    private WifiRegistrationService wifiService;

    private RateLimiter createLimiter;
    private RateLimiter lookupLimiter;

    /**
     * ผลตรวจฐานข้อมูลล่าสุดของ /api/status (จำไว้ 10 วินาที)
     */
    private static final long STATUS_CACHE_MS = 10000L;

    private final Object statusLock = new Object();
    private volatile long statusCheckedAt = 0L;
    private volatile boolean statusDbOk = true;

    @Override
    public void init(ServletConfig servletConfig)
            throws ServletException {

        super.init(servletConfig);

        try {

            log("[GenWifi] init()");

            config =
                    ConfigLoader.load(
                            getServletContext());

            database =
                    new DatabaseManager(config);

            PrefixRepository prefixRepository =
                    new PrefixRepository(database);

            ExpireConfigRepository expireRepository =
                    new ExpireConfigRepository(database);

            WifiRegistrationRepository
                    registrationRepository =
                    new WifiRegistrationRepository(
                            database);

            prefixService =
                    new PrefixService(
                            prefixRepository,
                            config.getCacheTtlSeconds());

            expireService =
                    new ExpireConfigService(
                            expireRepository,
                            config.getCacheTtlSeconds());

            RouterApiClient routerClient =
                    new RouterApiClient(
                            config.getRouterApiUrl(),
                            config.getRouterApiKey(),
                            config.getRouterConnectTimeoutMs(),
                            config.getRouterReadTimeoutMs(),
                            config.getRouterMaxConcurrent());

            wifiService =
                    new WifiRegistrationService(
                            registrationRepository,
                            expireService,
                            routerClient,
                            config.isMockMode());

            createLimiter =
                    new RateLimiter(
                            config.getCreateRateLimitPerMinute(),
                            60000L);

            lookupLimiter =
                    new RateLimiter(
                            config.getLookupRateLimitPerMinute(),
                            60000L);

            log("[GenWifi] configuration loaded");
            log("[GenWifi] DB URL = "
                    + config.getDbUrl());
            log("[GenWifi] DB pool max = "
                    + config.getPoolMaxSize());
            log("[GenWifi] Router URL = "
                    + config.getRouterApiUrl());
            log("[GenWifi] Mock mode = "
                    + config.isMockMode());

            if (config.isMockMode()) {

                log("[GenWifi] WARNING: mockMode=true -> ไม่สร้างบัญชีที่ "
                        + "Router จริง ผู้ใช้จะได้ username/password "
                        + "ที่ยังใช้เชื่อมต่อ WiFi ไม่ได้ "
                        + "(เปลี่ยนเป็น false หลังใส่ apiUrl)");
            }

        } catch (Exception e) {

            log(
                    "[GenWifi] init error",
                    e);

            if (database != null) {
                database.close();
            }

            throw new ServletException(
                    "ไม่สามารถโหลดระบบ GenWifi ได้",
                    e);
        }
    }

    @Override
    public void destroy() {

        if (database != null) {

            database.close();

            log("[GenWifi] DB pool closed");
        }

        super.destroy();
    }

    @Override
    protected void doGet(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws ServletException, IOException {

        setCors(req, resp);

        String path = req.getPathInfo();

        if (path == null) {
            path = "/";
        }

        try {

            if ("/health".equals(path)) {

                sendJson(
                        resp,
                        200,
                        new JSONObject()
                                .put("ok", true)
                                .put("service", "genwifi"));

                return;
            }

            if ("/status".equals(path)) {

                handleStatus(resp);

                return;
            }

            if ("/prefixes".equals(path)) {

                handlePrefixes(req, resp);

                return;
            }

            if ("/expire-info".equals(path)) {

                handleExpireInfo(req, resp);

                return;
            }

            if ("/lookup".equals(path)) {

                handleLookup(req, resp);

                return;
            }

            sendJson(
                    resp,
                    404,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "ไม่พบ endpoint"));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[GET] unexpected error",
                    "เกิดข้อผิดพลาดภายในระบบ",
                    e);
        }
    }

    @Override
    protected void doPost(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        setCors(req, resp);

        String path = req.getPathInfo();

        if (path == null) {
            path = "/";
        }

        try {

            if ("/create".equals(path)) {

                handleCreate(req, resp);

                return;
            }

            sendJson(
                    resp,
                    404,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "ไม่พบ endpoint"));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[POST] unexpected error",
                    "เกิดข้อผิดพลาดภายในระบบ",
                    e);
        }
    }

    @Override
    protected void doOptions(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws ServletException, IOException {

        setCors(req, resp);

        resp.setStatus(
                HttpServletResponse.SC_NO_CONTENT);
    }

    /**
     * GET /api/status
     *
     * ให้หน้าเว็บถามว่าฐานข้อมูลใช้งานได้หรือไม่ เพื่อแจ้งผู้ใช้ทันทีถ้าหลุด
     * (ไม่ต้องรอให้กดลงทะเบียนแล้วล้ม) ผลถูกจำไว้สั้น ๆ ตาม STATUS_CACHE_MS
     * เพื่อไม่ให้ client จำนวนมากที่ถามพร้อมกันทำให้ thread ของ Tomcat ค้าง
     * ตอนที่ DB หลุด (การทดสอบหนึ่งครั้งรอได้ไม่เกิน connectionTimeout)
     */
    private void handleStatus(
            HttpServletResponse resp)
            throws IOException {

        resp.setHeader(
                "Cache-Control",
                "no-store");

        if (isDatabaseUp()) {

            sendJson(
                    resp,
                    200,
                    new JSONObject()
                            .put("ok", true)
                            .put("db", true));

            return;
        }

        resp.setHeader(
                "Retry-After",
                "30");

        sendJson(
                resp,
                503,
                new JSONObject()
                        .put("ok", false)
                        .put("db", false)
                        .put("message",
                                "ระบบฐานข้อมูลขัดข้อง ขณะนี้ลงทะเบียนไม่ได้"));
    }

    private boolean isDatabaseUp() {

        long now =
                System.currentTimeMillis();

        if (now - statusCheckedAt < STATUS_CACHE_MS) {
            return statusDbOk;
        }

        synchronized (statusLock) {

            now = System.currentTimeMillis();

            if (now - statusCheckedAt < STATUS_CACHE_MS) {
                return statusDbOk;
            }

            boolean ok;

            try (java.sql.Connection connection =
                    database.getConnection()) {

                ok = connection.isValid(2);

            } catch (Exception e) {

                ok = false;
            }

            if (ok != statusDbOk) {

                log("[status] ฐานข้อมูล "
                        + (ok ? "กลับมาใช้งานได้" : "เชื่อมต่อไม่ได้"));
            }

            statusDbOk = ok;
            statusCheckedAt = System.currentTimeMillis();

            return ok;
        }
    }

    private void handlePrefixes(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws IOException {

        String type =
                req.getParameter("type");

        try {

            List<String> prefixes =
                    prefixService.getPrefixes(type);

            JSONArray json =
                    new JSONArray();

            for (String prefix : prefixes) {
                json.put(prefix);
            }

            sendJson(
                    resp,
                    200,
                    new JSONObject()
                            .put("ok", true)
                            .put("prefixes", json));

        } catch (IllegalArgumentException e) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    e.getMessage()));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[prefixes error]",
                    "ไม่สามารถดึงข้อมูลคำนำหน้าได้",
                    e);
        }
    }

    private void handleExpireInfo(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws IOException {

        try {

            ExpireConfig expire =
                    expireService.getLatest();

            sendJson(
                    resp,
                    200,
                    new JSONObject()
                            .put("ok", true)
                            .put("expireOpd",
                                    expire.getExpireOpd())
                            .put("expireIpd",
                                    expire.getExpireIpd())
                            .put("expireVisitor",
                                    expire.getExpireVisitor()));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[expire-info error]",
                    "ไม่สามารถดึงข้อมูลวันหมดอายุได้",
                    e);
        }
    }

    /**
     * GET /api/lookup?phone=0812345678
     *
     * ค้นหาว่าเบอร์นี้เคยลงทะเบียนไว้และยังไม่หมดอายุหรือไม่
     * คืนเฉพาะแถวที่ Router สร้างบัญชีสำเร็จแล้ว (router_status = OK)
     *
     * endpoint นี้คืน username/password ตามเบอร์โทรโดยไม่ยืนยันตัวตน
     * (พฤติกรรมเดิมที่หน้าเว็บพึ่งอยู่) จึงจำกัดจำนวนครั้งต่อ IP
     * และห้าม cache
     */
    private void handleLookup(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws IOException {

        String phone =
                req.getParameter("phone");

        if (phone == null ||
                !phone.matches("\\d{10}")) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "เบอร์โทรศัพท์ไม่ถูกต้อง"));

            return;
        }

        if (!lookupLimiter.allow(getClientIp(req))) {

            sendTooManyRequests(resp);

            return;
        }

        resp.setHeader(
                "Cache-Control",
                "no-store");

        try {

            Optional<WifiRegistration> record =
                    wifiService.findActiveByPhone(
                            phone);

            if (record.isPresent()) {

                WifiRegistration r =
                        record.get();

                sendJson(
                        resp,
                        200,
                        new JSONObject()
                                .put("ok", true)
                                .put("found", true)
                                .put("username", r.getUsername())
                                .put("password", r.getPassword())
                                .put("expireDate",
                                        r.getExpireDate().toString()));

            } else {

                sendJson(
                        resp,
                        200,
                        new JSONObject()
                                .put("ok", true)
                                .put("found", false));
            }

        } catch (IllegalArgumentException e) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    e.getMessage()));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[lookup error]",
                    "ค้นหาข้อมูลไม่สำเร็จ",
                    e);
        }
    }

    private void handleCreate(
            HttpServletRequest req,
            HttpServletResponse resp)
            throws IOException {

        if (!createLimiter.allow(getClientIp(req))) {

            sendTooManyRequests(resp);

            return;
        }

        resp.setHeader(
                "Cache-Control",
                "no-store");

        String body =
                readRequestBody(req);

        if (body == null) {

            sendJson(
                    resp,
                    413,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "ข้อมูลที่ส่งมามีขนาดใหญ่เกินไป"));

            return;
        }

        if (body.trim().isEmpty()) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "ไม่พบข้อมูล request"));

            return;
        }

        JSONObject json;

        try {

            json =
                    new JSONObject(body);

        } catch (Exception e) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    "JSON ไม่ถูกต้อง"));

            return;
        }

        CreateWifiRequest request =
                CreateWifiRequest.fromJson(json);

        try {

            JSONObject result =
                    wifiService.create(request);

            sendJson(
                    resp,
                    200,
                    result);

        } catch (IllegalArgumentException e) {

            sendJson(
                    resp,
                    400,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    e.getMessage()));

        } catch (RouterNotConfiguredException e) {

            log("[create] router not configured (apiUrl/apiKey ว่าง "
                    + "และ mockMode=false) ไม่ได้บันทึกข้อมูล");

            resp.setHeader(
                    "Retry-After",
                    "300");

            sendJson(
                    resp,
                    503,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    e.getMessage()));

        } catch (RouterCreateException e) {

            log("[create] router failed: "
                    + e.getRouterResult());

            sendJson(
                    resp,
                    502,
                    new JSONObject()
                            .put("ok", false)
                            .put("message",
                                    e.getMessage()));

        } catch (Exception e) {

            sendServerError(
                    resp,
                    "[create] error",
                    "ไม่สามารถสร้างบัญชี WiFi ได้",
                    e);
        }
    }

    /**
     * อ่าน body เป็นข้อความ คืน null ถ้าเกิน MAX_BODY_CHARS
     */
    private String readRequestBody(
            HttpServletRequest req)
            throws IOException {

        StringBuilder result =
                new StringBuilder();

        char[] buffer = new char[1024];

        try (Reader reader = req.getReader()) {

            int read;

            while ((read = reader.read(buffer)) != -1) {

                result.append(buffer, 0, read);

                if (result.length() > MAX_BODY_CHARS) {
                    return null;
                }
            }
        }

        return result.toString();
    }

    private void setCors(
            HttpServletRequest req,
            HttpServletResponse resp) {

        String origin =
                req.getHeader("Origin");

        if (origin != null &&
                config != null &&
                config.getAllowedOrigins()
                        .contains(origin)) {

            resp.setHeader(
                    "Access-Control-Allow-Origin",
                    origin);

            resp.setHeader(
                    "Vary",
                    "Origin");
        }

        resp.setHeader(
                "Access-Control-Allow-Methods",
                "GET, POST, OPTIONS");

        resp.setHeader(
                "Access-Control-Allow-Headers",
                "Content-Type");
    }

    private void sendJson(
            HttpServletResponse resp,
            int status,
            JSONObject json)
            throws IOException {

        resp.setStatus(status);

        resp.setCharacterEncoding(
                StandardCharsets.UTF_8.name());

        resp.setContentType(
                "application/json; charset=UTF-8");

        resp.getWriter().write(
                json.toString());
    }

    private void sendTooManyRequests(
            HttpServletResponse resp)
            throws IOException {

        resp.setHeader(
                "Retry-After",
                "60");

        sendJson(
                resp,
                429,
                new JSONObject()
                        .put("ok", false)
                        .put("message",
                                "มีการร้องขอมากเกินไป กรุณาลองใหม่ภายหลัง"));
    }

    /**
     * บันทึกรายละเอียด error ลง log ของเซิร์ฟเวอร์ แล้วตอบ client ด้วยข้อความกลาง ๆ
     *
     * - DB pool หมด (SQLTransientConnectionException) -> 503 + Retry-After
     *   เพื่อให้ client รู้ว่าเป็นภาวะชั่วคราว
     * - อย่างอื่น -> 500
     */
    private void sendServerError(
            HttpServletResponse resp,
            String logLabel,
            String message,
            Exception e)
            throws IOException {

        log(
                logLabel,
                e);

        int status = 500;

        for (Throwable t = e; t != null; t = t.getCause()) {

            if (t instanceof SQLTransientConnectionException) {

                status = 503;

                resp.setHeader(
                        "Retry-After",
                        "5");

                break;
            }

            if (t.getCause() == t) {
                break;
            }
        }

        sendJson(
                resp,
                status,
                new JSONObject()
                        .put("ok", false)
                        .put("message", message));
    }

    /**
     * IP ของ client ที่ใช้กับ rate limit
     *
     * ใช้ X-Forwarded-For เฉพาะเมื่อ request มาจาก proxy ที่ตั้งไว้ใน
     * <trustedProxies> เท่านั้น (อ่านจากขวาไปซ้าย ข้าม proxy ที่เชื่อถือได้)
     * ถ้าไม่ได้ตั้ง จะใช้ IP ของ TCP connection เสมอ จึงปลอมด้วย header ไม่ได้
     */
    private String getClientIp(
            HttpServletRequest req) {

        String remote =
                req.getRemoteAddr();

        if (remote == null ||
                remote.trim().isEmpty()) {

            remote = "unknown";
        }

        Set<String> trusted =
                config.getTrustedProxies();

        if (trusted.isEmpty() ||
                !trusted.contains(remote)) {

            return remote;
        }

        String forwarded =
                req.getHeader("X-Forwarded-For");

        if (forwarded == null ||
                forwarded.trim().isEmpty()) {

            return remote;
        }

        String[] parts =
                forwarded.split(",");

        for (int i = parts.length - 1; i >= 0; i--) {

            String candidate =
                    parts[i].trim();

            if (candidate.isEmpty()) {
                continue;
            }

            if (!trusted.contains(candidate)) {

                return candidate.length() > 64
                        ? candidate.substring(0, 64)
                        : candidate;
            }
        }

        return remote;
    }
}
