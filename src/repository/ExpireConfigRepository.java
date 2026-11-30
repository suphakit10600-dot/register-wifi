package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import config.DatabaseManager;
import model.ExpireConfig;

/**
 * SQL ของตาราง config_expire เท่านั้น
 */
public class ExpireConfigRepository {

    private final DatabaseManager database;

    public ExpireConfigRepository(
            DatabaseManager database) {

        this.database = database;
    }

    public ExpireConfig findLatest()
            throws Exception {

        String sql =
                "SELECT expire_opd, expire_ipd, expire_visitor " +
                "FROM public.config_expire " +
                "ORDER BY id DESC " +
                "LIMIT 1";

        try (
                Connection conn =
                        database.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql);

                ResultSet rs =
                        ps.executeQuery()) {

            if (!rs.next()) {
                return null;
            }

            String opd =
                    rs.getString("expire_opd");

            String ipd =
                    rs.getString("expire_ipd");

            String emp =
                    rs.getString("expire_visitor");

            if (opd == null || opd.trim().isEmpty()) {
                throw new Exception(
                        "expire_opd ไม่มีค่า");
            }

            if (ipd == null || ipd.trim().isEmpty()) {
                throw new Exception(
                        "expire_ipd ไม่มีค่า");
            }
              if (emp == null || emp.trim().isEmpty()) {
                throw new Exception(
                        "expire_emp ไม่มีค่า");
            }


            int expireOpd =
                    Integer.parseInt(opd.trim());

            int expireIpd =
                    Integer.parseInt(ipd.trim());

            int expirevisitor =
                   Integer.parseInt(emp.trim());


            return new ExpireConfig(
                    expireOpd,
                    expireIpd,
                    expirevisitor);
        }
    }
}
