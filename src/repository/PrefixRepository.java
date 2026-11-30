package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import config.DatabaseManager;

/**
 * SQL ของคำนำหน้าเท่านั้น
 */
public class PrefixRepository {

    private final DatabaseManager database;

    public PrefixRepository(
            DatabaseManager database) {

        this.database = database;
    }

    public List<String> findByType(
            String type)
            throws Exception {

        String sql;

        if ("thai".equalsIgnoreCase(type)) {

            sql =
                    "SELECT pre_name AS name " +
                    "FROM preface_th " +
                    "ORDER BY create_at";

        } else {

            sql =
                    "SELECT name_type_patient AS name " +
                    "FROM preface_en " +
                    "ORDER BY create_at";
        }

        List<String> result =
                new ArrayList<String>();

        try (
                Connection conn =
                        database.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql);

                ResultSet rs =
                        ps.executeQuery()) {

            while (rs.next()) {

                String name =
                        rs.getString("name");

                if (name != null) {
                    result.add(name);
                }
            }
        }

        return result;
    }
}
