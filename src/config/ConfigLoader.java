package config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;

import javax.servlet.ServletContext;

/**
 * อ่าน WEB-INF/db-config.xml แบบง่าย ๆ โดยไม่ใช้ org.w3c.dom
 *
 * Tag ที่จำเป็น:
 * <driver>, <url>, <username>, <password>
 *
 * Tag ที่มีค่า default (ไม่ใส่ก็ได้):
 * <apiUrl>, <apiKey>, <mockMode>, <allowedOrigins>
 * <poolMaxSize> (20), <poolMinIdle> (5), <dbConnectionTimeoutMs> (3000)
 * <routerConnectTimeoutMs> (2000), <routerReadTimeoutMs> (5000), <routerMaxConcurrent> (20)
 * <cacheTtlSeconds> (60, 0 = ปิด cache)
 * <createRateLimitPerMinute> (10, 0 = ไม่จำกัด), <lookupRateLimitPerMinute> (10, 0 = ไม่จำกัด)
 * <trustedProxies> (ว่าง = ไม่เชื่อ X-Forwarded-For)
 */
public final class ConfigLoader {

    private static final Logger LOG =
            Logger.getLogger(ConfigLoader.class.getName());

    private ConfigLoader() {
    }

    public static AppConfig load(ServletContext context)
            throws Exception {

        String path = "/WEB-INF/db-config.xml";

        InputStream input = context.getResourceAsStream(path);

        if (input == null) {
            throw new Exception("ไม่พบไฟล์ " + path);
        }

        String xml;

        try {
            xml = readUtf8(input);
        } finally {
            input.close();
        }

        return parse(xml);
    }

    /**
     * แยกจาก load() เพื่อให้ทดสอบได้โดยไม่ต้องมี ServletContext
     */
    public static AppConfig parse(String xml)
            throws Exception {

        AppConfig config = new AppConfig();

        config.setDbDriver(readTag(xml, "driver"));
        config.setDbUrl(readTag(xml, "url"));
        config.setDbUser(readTag(xml, "username"));
        config.setDbPassword(readTag(xml, "password"));

        config.setRouterApiUrl(readTag(xml, "apiUrl"));
        config.setRouterApiKey(readTag(xml, "apiKey"));

        String mockMode = readTag(xml, "mockMode");
        config.setMockMode("true".equalsIgnoreCase(mockMode));

        if (mockMode != null
                && !mockMode.trim().isEmpty()
                && !"true".equalsIgnoreCase(mockMode.trim())
                && !"false".equalsIgnoreCase(mockMode.trim())) {

            LOG.warning("<mockMode> ต้องเป็น true หรือ false "
                    + "แต่พบ \"" + mockMode.trim()
                    + "\" จึงถือว่าเป็น false");
        }

        config.setAllowedOrigins(readSet(xml, "allowedOrigins"));
        config.setTrustedProxies(readSet(xml, "trustedProxies"));

        config.setPoolMaxSize(
                readInt(xml, "poolMaxSize", 20, 1, 200));

        config.setPoolMinIdle(
                readInt(xml, "poolMinIdle", 5, 0, 200));

        config.setDbConnectionTimeoutMs(
                readInt(xml, "dbConnectionTimeoutMs", 3000, 250, 60000));

        config.setRouterConnectTimeoutMs(
                readInt(xml, "routerConnectTimeoutMs", 2000, 100, 60000));

        config.setRouterReadTimeoutMs(
                readInt(xml, "routerReadTimeoutMs", 5000, 100, 120000));

        config.setRouterMaxConcurrent(
                readInt(xml, "routerMaxConcurrent", 20, 1, 500));

        config.setCacheTtlSeconds(
                readInt(xml, "cacheTtlSeconds", 60, 0, 86400));

        config.setCreateRateLimitPerMinute(
                readInt(xml, "createRateLimitPerMinute", 10, 0, 1000000));

        config.setLookupRateLimitPerMinute(
                readInt(xml, "lookupRateLimitPerMinute", 10, 0, 1000000));

        if (config.getPoolMinIdle() > config.getPoolMaxSize()) {
            config.setPoolMinIdle(config.getPoolMaxSize());
        }

        validate(config);

        return config;
    }

    private static void validate(AppConfig config)
            throws Exception {

        if (isEmpty(config.getDbDriver())) {
            throw new Exception("ไม่พบ <driver> ใน db-config.xml");
        }

        if (isEmpty(config.getDbUrl())) {
            throw new Exception("ไม่พบ <url> ใน db-config.xml");
        }

        if (config.getDbUser() == null) {
            config.setDbUser("");
        }

        if (config.getDbPassword() == null) {
            config.setDbPassword("");
        }

        if (config.getRouterApiUrl() == null) {
            config.setRouterApiUrl("");
        }

        if (config.getRouterApiKey() == null) {
            config.setRouterApiKey("");
        }

        if (!config.isMockMode()
                && config.getRouterApiUrl().trim().isEmpty()) {

            LOG.warning("mockMode=false แต่ <apiUrl> ว่าง "
                    + "-> /api/create จะสร้างบัญชีที่ Router ไม่ได้");
        }
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static int readInt(
            String xml,
            String tagName,
            int defaultValue,
            int min,
            int max)
            throws Exception {

        String value = readTag(xml, tagName);

        if (value == null || value.trim().isEmpty()) {
            return defaultValue;
        }

        try {

            int number = Integer.parseInt(value.trim());

            if (number < min || number > max) {
                throw new NumberFormatException();
            }

            return number;

        } catch (NumberFormatException e) {

            throw new Exception(
                    "ค่า <" + tagName + "> ต้องเป็นจำนวนเต็มระหว่าง "
                    + min + " ถึง " + max
                    + " แต่พบ \"" + value.trim() + "\"");
        }
    }

    private static Set<String> readSet(String xml, String tagName) {

        Set<String> result = new HashSet<String>();

        String values = readTag(xml, tagName);

        if (values != null && !values.trim().isEmpty()) {

            for (String value : values.split(",")) {

                String item = value.trim();

                if (!item.isEmpty()) {
                    result.add(item);
                }
            }
        }

        return result;
    }

    private static String readTag(String xml, String tagName) {

        if (xml == null || tagName == null) {
            return null;
        }

        String open = "<" + tagName + ">";
        String close = "</" + tagName + ">";

        int start = xml.indexOf(open);

        if (start < 0) {
            return null;
        }

        start += open.length();

        int end = xml.indexOf(close, start);

        if (end < 0) {
            return null;
        }

        return decodeXml(xml.substring(start, end).trim());
    }

    private static String decodeXml(String value) {
        return value
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String readUtf8(InputStream input)
            throws Exception {

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        byte[] buffer = new byte[4096];
        int length;

        while ((length = input.read(buffer)) != -1) {
            output.write(buffer, 0, length);
        }

        return new String(
                output.toByteArray(),
                StandardCharsets.UTF_8);
    }
}
