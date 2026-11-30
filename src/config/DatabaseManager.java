package config;

import java.sql.Connection;
import java.sql.SQLException;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * รับผิดชอบเฉพาะการให้ PostgreSQL Connection ผ่าน HikariCP pool
 *
 * - initializationFailTimeout = -1 : ถ้า DB ยังไม่พร้อมตอน start แอปยังขึ้นได้
 *   (พฤติกรรมเดิมของ DriverManager) แล้วแต่ละ request จะ fail เร็วภายใน
 *   connectionTimeout แทนการค้างนาน
 * - connectTimeout / socketTimeout ของ PostgreSQL JDBC กัน connection ค้างเมื่อเครือข่ายสะดุด
 */
public class DatabaseManager implements AutoCloseable {

    private final HikariDataSource dataSource;

    public DatabaseManager(AppConfig config)
            throws Exception {

        HikariConfig hikari = new HikariConfig();

        hikari.setPoolName("wifi-pool");
        hikari.setDriverClassName(config.getDbDriver());
        hikari.setJdbcUrl(config.getDbUrl());
        hikari.setUsername(config.getDbUser());
        hikari.setPassword(config.getDbPassword());

        hikari.setMaximumPoolSize(config.getPoolMaxSize());
        hikari.setMinimumIdle(
                Math.min(config.getPoolMinIdle(),
                        config.getPoolMaxSize()));

        hikari.setConnectionTimeout(
                config.getDbConnectionTimeoutMs());

        hikari.setValidationTimeout(
                Math.min(2000, config.getDbConnectionTimeoutMs()));

        hikari.setInitializationFailTimeout(-1);

        hikari.setRegisterMbeans(true);

        hikari.addDataSourceProperty(
                "ApplicationName", "register-wifi");

        // หน่วยเป็นวินาที
        hikari.addDataSourceProperty("connectTimeout", "5");
        hikari.addDataSourceProperty("socketTimeout", "30");

        this.dataSource = new HikariDataSource(hikari);
    }

    public Connection getConnection()
            throws SQLException {

        return dataSource.getConnection();
    }

    @Override
    public void close() {

        if (!dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
