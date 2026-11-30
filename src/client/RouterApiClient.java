package client;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import org.json.JSONObject;

/**
 * ติดต่อ Router API เท่านั้น
 * ไม่รู้เรื่อง Database และไม่รู้เรื่อง Servlet
 *
 * - connect/read timeout ตั้งจาก config (default 2s / 5s)
 * - จำกัดจำนวนการเรียก Router พร้อมกันด้วย Semaphore เพื่อไม่ให้ Router ที่ช้า
 *   กิน thread ของ Tomcat จนหมด ถ้าไม่ได้คิวภายใน ACQUIRE_WAIT_MS จะตอบ
 *   success=false ทันที (ไม่รอจนครบ timeout)
 */
public class RouterApiClient {

    private static final Logger LOG =
            Logger.getLogger(RouterApiClient.class.getName());

    private static final long ACQUIRE_WAIT_MS = 1500L;

    private final String apiUrl;
    private final String apiKey;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final Semaphore permits;

    public RouterApiClient(
            String apiUrl,
            String apiKey,
            int connectTimeoutMs,
            int readTimeoutMs,
            int maxConcurrent) {

        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.permits = new Semaphore(maxConcurrent, true);
    }

    public JSONObject createAccount(
            String username,
            String password,
            String expire)
            throws Exception {

        if (apiUrl == null ||
                apiUrl.trim().isEmpty()) {

            throw new Exception(
                    "router apiUrl ไม่ถูกกำหนด");
        }

        if (apiKey == null ||
                apiKey.trim().isEmpty()) {

            throw new Exception(
                    "router apiKey ไม่ถูกกำหนด");
        }

        if (!permits.tryAcquire(
                ACQUIRE_WAIT_MS,
                TimeUnit.MILLISECONDS)) {

            return new JSONObject()
                    .put("success", false)
                    .put("message", "Router busy");
        }

        try {

            return post(username, password, expire);

        } finally {

            permits.release();
        }
    }

    /**
     * true เมื่อมีทั้ง apiUrl และ apiKey (พร้อมเรียก Router จริง)
     * ใช้ตรวจก่อนบันทึก DB เพื่อไม่ให้เกิดแถวที่ Router ไม่เคยสร้างบัญชี
     */
    public boolean isConfigured() {

        return apiUrl != null
                && !apiUrl.trim().isEmpty()
                && apiKey != null
                && !apiKey.trim().isEmpty();
    }

    /**
     * จำนวน slot ที่ว่างอยู่ (ใช้ตรวจใน test)
     */
    public int availablePermits() {
        return permits.availablePermits();
    }

    private JSONObject post(
            String username,
            String password,
            String expire)
            throws Exception {

        JSONObject requestBody =
                new JSONObject()
                        .put("policy", "GuestAPI")
                        .put("login", username)
                        .put("passwd", password)
                        .put("expire", expire)
                        .put("concurrent", 3);

        URL url = new URL(apiUrl);

        HttpURLConnection conn =
                (HttpURLConnection)
                        url.openConnection();

        try {

            conn.setRequestMethod("POST");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);

            conn.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8");

            conn.setRequestProperty(
                    "Accept",
                    "application/json");

            conn.setRequestProperty(
                    "x-api-key",
                    apiKey);

            byte[] body =
                    requestBody.toString()
                            .getBytes(
                                    StandardCharsets.UTF_8);

            try (
                    OutputStream output =
                            conn.getOutputStream()) {

                output.write(body);
                output.flush();
            }

            int status =
                    conn.getResponseCode();

            String response =
                    readResponse(conn, status);

            String contentType =
                    conn.getContentType();

            /*
             * บันทึกเฉพาะ status / content-type / ขนาด body เพื่อใช้วินิจฉัย
             * ว่า Router ตอบอะไรกลับมา (ไม่บันทึก body, username, password
             * และ apiKey)
             */
            LOG.info("Router POST status=" + status
                    + " contentType=" + contentType
                    + " bodyLength="
                    + (response == null ? 0 : response.length()));

            if (status < 200 || status >= 300) {

                return new JSONObject()
                        .put("success", false)
                        .put("status", status)
                        .put("message",
                                "Router HTTP error")
                        .put("response", response);
            }

            /*
             * 2xx แต่เนื้อหาเป็น HTML (เช่น หน้า login ของ Router ที่ตอบ 200)
             * ไม่ใช่ผลของ API ห้ามถือว่าสร้างบัญชีสำเร็จ
             */
            if (looksLikeHtml(contentType, response)) {

                LOG.warning("Router ตอบ 2xx เป็น HTML ไม่ใช่ผลของ API "
                        + "-> ถือว่าสร้างบัญชีไม่สำเร็จ "
                        + "(ตรวจ apiUrl / apiKey / การตั้งค่า API ที่ Router)");

                return new JSONObject()
                        .put("success", false)
                        .put("status", status)
                        .put("message",
                                "Router ตอบกลับไม่ใช่ผลของ API");
            }

            /*
             * ตาม iBSG API doc: POST /manager/account/ ที่ "สำเร็จ"
             * จะตอบกลับด้วย HTTP 2xx (ตัวอย่างในเอกสารคือ 201 Created)
             * แบบ "ไม่มี body" เลย ไม่ใช่ JSON ที่มี key "success"
             *
             * ดังนั้นถ้า status เป็น 2xx แล้วไม่มี body -> ถือว่า "สำเร็จ"
             */
            if (response == null ||
                    response.trim().isEmpty()) {

                return new JSONObject()
                        .put("success", true)
                        .put("status", status);
            }

            try {

                JSONObject result =
                        new JSONObject(response);

                if (!result.has("success")) {
                    result.put("success", true);
                }

                result.put("status", status);

                return result;

            } catch (Exception e) {

                /*
                 * status เป็น 2xx แต่ parse JSON ไม่ได้ (เช่น Router ตอบ
                 * เป็น plain text) — status บอกว่าสำเร็จแล้ว จึงไม่ควร mark
                 * เป็น fail เพราะจะทำให้เรียกซ้ำ/สร้างบัญชีซ้ำโดยไม่จำเป็น
                 */
                return new JSONObject()
                        .put("success", true)
                        .put("status", status)
                        .put("rawResponse", response);
            }

        } finally {

            conn.disconnect();
        }
    }

    private static boolean looksLikeHtml(
            String contentType,
            String body) {

        if (contentType != null
                && contentType.toLowerCase().contains("html")) {

            return true;
        }

        if (body == null) {
            return false;
        }

        String head = body.trim().toLowerCase();

        return head.startsWith("<!doctype html")
                || head.startsWith("<html");
    }

    private String readResponse(
            HttpURLConnection conn,
            int status)
            throws Exception {

        InputStream input;

        if (status >= 400) {
            input = conn.getErrorStream();
        } else {
            input = conn.getInputStream();
        }

        if (input == null) {
            return "";
        }

        StringBuilder result =
                new StringBuilder();

        try (
                BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(
                                        input,
                                        StandardCharsets.UTF_8))) {

            String line;

            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }

        return result.toString();
    }
}
