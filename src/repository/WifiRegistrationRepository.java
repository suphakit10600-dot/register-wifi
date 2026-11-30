package repository;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;
import java.util.UUID;

import config.DatabaseManager;
import model.WifiRegistration;

/**
 * SQL ของตาราง wifi_registrations เท่านั้น
 *
 * ต้องใช้กับ schema ที่มีคอลัมน์ router_status
 * (ดู sql/01_schema.sql และ sql/09_migrate_existing_db.sql)
 */
public class WifiRegistrationRepository {

    /**
     * SQLState ของ unique_violation ใน PostgreSQL
     */
    public static final String SQLSTATE_UNIQUE_VIOLATION = "23505";

    private final DatabaseManager database;

    public WifiRegistrationRepository(
            DatabaseManager database) {

        this.database = database;
    }

    public void save(WifiRegistration data)
            throws SQLException {

        String sql =
                "INSERT INTO public.wifi_registrations (" +
                "id, " +
                "type_nationality, " +
                "passport_num, " +
                "nationality, " +
                "id_card, " +
                "phone_num, " +
                "firstname, " +
                "middle_name, " +
                "lastname, " +
                "type_patient, " +
                "vn_patient, " +
                "num_room, " +
                "visitor_comment, " +
                "consent_accept_policy, " +
                "consent_accept_info, " +
                "create_at, " +
                "userwifi, " +
                "\"password\", " +
                "expire_date, " +
                "preface_name, " +
                "router_status" +
                ") VALUES (" +
                "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, " +
                "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?" +
                ")";

        try (
                Connection conn =
                        database.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql)) {

            ps.setObject(1, data.getId(), Types.OTHER);

            ps.setString(2, data.getTypeNationality());

            setNullableString(ps, 3, data.getPassportNum());

            ps.setString(4, data.getNationality());

            ps.setString(
                    5,
                    data.getIdCard() == null
                            ? ""
                            : data.getIdCard());

            ps.setString(6, data.getPhoneNum());

            ps.setString(7, data.getFirstname());

            setNullableString(ps, 8, data.getMiddleName());

            ps.setString(9, data.getLastname());

            ps.setString(10, data.getTypePatient());

            setNullableString(ps, 11, data.getVnPatient());

            setNullableString(ps, 12, data.getNumRoom());

            setNullableString(ps, 13, data.getVisitorComment());

            ps.setBoolean(14, data.isConsentAcceptPolicy());

            ps.setBoolean(15, data.isConsentAcceptInfo());

            ps.setTimestamp(
                    16,
                    new java.sql.Timestamp(
                            System.currentTimeMillis()));

            ps.setString(17, data.getUsername());

            ps.setString(18, data.getPassword());

            ps.setDate(
                    19,
                    java.sql.Date.valueOf(
                            data.getExpireDate()));

            setNullableString(ps, 20, data.getPrefaceName());

            ps.setString(21, data.getRouterStatus());

            int rows = ps.executeUpdate();

            if (rows != 1) {

                throw new SQLException(
                        "บันทึก wifi_registrations ไม่สำเร็จ rows="
                                + rows);
            }
        }
    }

    /**
     * อัปเดตสถานะ Router ของแถวที่บันทึกไปแล้ว
     *
     * @return true ถ้าพบและอัปเดตแถวนั้น
     */
    public boolean updateRouterStatus(
            UUID id,
            String status)
            throws SQLException {

        String sql =
                "UPDATE public.wifi_registrations " +
                "SET router_status = ? " +
                "WHERE id = ?";

        try (
                Connection conn =
                        database.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql)) {

            ps.setString(1, status);

            ps.setObject(2, id, Types.OTHER);

            return ps.executeUpdate() == 1;
        }
    }

    /**
     * ค้นหา registration ล่าสุดของเบอร์นี้
     * ที่ยังไม่หมดอายุ และสร้างบัญชีที่ Router สำเร็จแล้วเท่านั้น
     *
     * ใช้สำหรับปุ่ม
     * "ค้นหา (สำหรับผู้รับบริการที่เคยลงทะเบียนแล้ว)"
     */
    public Optional<WifiRegistration> findActiveByPhone(
            String phoneNum)
            throws SQLException {

        String sql =
                "SELECT userwifi, \"password\", expire_date " +
                "FROM public.wifi_registrations " +
                "WHERE phone_num = ? " +
                "AND expire_date > CURRENT_DATE " +
                "AND router_status = 'OK' " +
                "ORDER BY create_at DESC " +
                "LIMIT 1";

        try (
                Connection conn =
                        database.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql)) {

            ps.setString(1, phoneNum);

            try (
                    ResultSet rs =
                            ps.executeQuery()) {

                if (!rs.next()) {
                    return Optional.empty();
                }

                WifiRegistration data =
                        new WifiRegistration();

                data.setUsername(
                        rs.getString("userwifi"));

                data.setPassword(
                        rs.getString("password"));

                Date expireDate =
                        rs.getDate("expire_date");

                if (expireDate != null) {

                    data.setExpireDate(
                            expireDate.toLocalDate());
                }

                return Optional.of(data);
            }
        }
    }

    /**
     * รองรับ String ที่เป็น null หรือว่าง
     */
    private void setNullableString(
            PreparedStatement ps,
            int index,
            String value)
            throws SQLException {

        if (value == null ||
                value.trim().isEmpty()) {

            ps.setNull(index, Types.VARCHAR);

        } else {

            ps.setString(index, value);
        }
    }
}
