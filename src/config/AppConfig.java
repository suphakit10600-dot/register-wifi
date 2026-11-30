package config;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * เก็บ configuration ของระบบทั้งหมด
 * ไม่ทำงานด้าน HTTP / SQL / Business Logic
 *
 * ค่าที่เป็น optional ใน db-config.xml มีค่า default ตามที่กำหนดด้านล่าง
 */
public class AppConfig {

    private String dbDriver;
    private String dbUrl;
    private String dbUser;
    private String dbPassword;

    private String routerApiUrl;
    private String routerApiKey;
    private boolean mockMode;

    private Set<String> allowedOrigins = new HashSet<String>();

    // ---- Connection pool (HikariCP) ----
    private int poolMaxSize = 20;
    private int poolMinIdle = 5;
    private int dbConnectionTimeoutMs = 3000;

    // ---- Router ----
    private int routerConnectTimeoutMs = 2000;
    private int routerReadTimeoutMs = 5000;
    private int routerMaxConcurrent = 20;

    // ---- Cache (วินาที, 0 = ปิด cache) ----
    private int cacheTtlSeconds = 60;

    // ---- Rate limit ต่อ IP ต่อนาที (0 = ไม่จำกัด) ----
    private int createRateLimitPerMinute = 10;
    private int lookupRateLimitPerMinute = 10;

    // ---- Proxy ที่เชื่อถือได้ (ใช้อ่าน X-Forwarded-For) ----
    private Set<String> trustedProxies = new HashSet<String>();

    public String getDbDriver() {
        return dbDriver;
    }

    public void setDbDriver(String dbDriver) {
        this.dbDriver = dbDriver;
    }

    public String getDbUrl() {
        return dbUrl;
    }

    public void setDbUrl(String dbUrl) {
        this.dbUrl = dbUrl;
    }

    public String getDbUser() {
        return dbUser;
    }

    public void setDbUser(String dbUser) {
        this.dbUser = dbUser;
    }

    public String getDbPassword() {
        return dbPassword;
    }

    public void setDbPassword(String dbPassword) {
        this.dbPassword = dbPassword;
    }

    public String getRouterApiUrl() {
        return routerApiUrl;
    }

    public void setRouterApiUrl(String routerApiUrl) {
        this.routerApiUrl = routerApiUrl;
    }

    public String getRouterApiKey() {
        return routerApiKey;
    }

    public void setRouterApiKey(String routerApiKey) {
        this.routerApiKey = routerApiKey;
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public void setMockMode(boolean mockMode) {
        this.mockMode = mockMode;
    }

    public Set<String> getAllowedOrigins() {
        return Collections.unmodifiableSet(allowedOrigins);
    }

    public void setAllowedOrigins(Set<String> allowedOrigins) {
        this.allowedOrigins = new HashSet<String>(allowedOrigins);
    }

    public int getPoolMaxSize() {
        return poolMaxSize;
    }

    public void setPoolMaxSize(int poolMaxSize) {
        this.poolMaxSize = poolMaxSize;
    }

    public int getPoolMinIdle() {
        return poolMinIdle;
    }

    public void setPoolMinIdle(int poolMinIdle) {
        this.poolMinIdle = poolMinIdle;
    }

    public int getDbConnectionTimeoutMs() {
        return dbConnectionTimeoutMs;
    }

    public void setDbConnectionTimeoutMs(int dbConnectionTimeoutMs) {
        this.dbConnectionTimeoutMs = dbConnectionTimeoutMs;
    }

    public int getRouterConnectTimeoutMs() {
        return routerConnectTimeoutMs;
    }

    public void setRouterConnectTimeoutMs(int routerConnectTimeoutMs) {
        this.routerConnectTimeoutMs = routerConnectTimeoutMs;
    }

    public int getRouterReadTimeoutMs() {
        return routerReadTimeoutMs;
    }

    public void setRouterReadTimeoutMs(int routerReadTimeoutMs) {
        this.routerReadTimeoutMs = routerReadTimeoutMs;
    }

    public int getRouterMaxConcurrent() {
        return routerMaxConcurrent;
    }

    public void setRouterMaxConcurrent(int routerMaxConcurrent) {
        this.routerMaxConcurrent = routerMaxConcurrent;
    }

    public int getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    public void setCacheTtlSeconds(int cacheTtlSeconds) {
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    public int getCreateRateLimitPerMinute() {
        return createRateLimitPerMinute;
    }

    public void setCreateRateLimitPerMinute(int createRateLimitPerMinute) {
        this.createRateLimitPerMinute = createRateLimitPerMinute;
    }

    public int getLookupRateLimitPerMinute() {
        return lookupRateLimitPerMinute;
    }

    public void setLookupRateLimitPerMinute(int lookupRateLimitPerMinute) {
        this.lookupRateLimitPerMinute = lookupRateLimitPerMinute;
    }

    public Set<String> getTrustedProxies() {
        return Collections.unmodifiableSet(trustedProxies);
    }

    public void setTrustedProxies(Set<String> trustedProxies) {
        this.trustedProxies = new HashSet<String>(trustedProxies);
    }
}
