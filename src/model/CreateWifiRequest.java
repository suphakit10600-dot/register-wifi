package model;

import org.json.JSONObject;

/**
 * Model ของข้อมูลที่ Frontend ส่งมาใน /api/create
 */
public class CreateWifiRequest {

    private String nationality;
    private String idCard;
    private String passport;
    private String country;

    private String phone;

    private String prefix;
    private String firstName;
    private String middleName;
    private String lastName;

    private String patientType;
    private String vnNumber;
    private String roomNumber;
    private String visitorNumber;

    private boolean agreeTerms;
    private boolean marketingConsent;

    public static CreateWifiRequest fromJson(JSONObject json) {

        CreateWifiRequest request =
                new CreateWifiRequest();

        request.nationality =
                json.optString("nationality", "").trim();

        // =====================================================
        // บัตรประชาชน - ปิดไว้ก่อนตามที่ขอ
        // =====================================================
        request.idCard = "";

        request.passport =
                json.optString("passport", "").trim();

        request.country =
                json.optString("country", "").trim();

        request.phone =
                json.optString("phone", "").trim();

        request.prefix =
                json.optString("prefix", "").trim();

        request.firstName =
                json.optString("firstName", "").trim();

        request.middleName =
                json.optString("middleName", "").trim();

        request.lastName =
                json.optString("lastName", "").trim();

        request.patientType =
                json.optString("patientType", "").trim();

        request.vnNumber =
                json.optString("vnNumber", "").trim();

        request.roomNumber =
                json.optString("roomNumber", "").trim();

        request.visitorNumber =
                json.optString("visitorNumber", "").trim();

        request.agreeTerms =
                json.optBoolean("agreeTerms", false);

        request.marketingConsent =
                json.optBoolean("marketingConsent", false);

        return request;
    }

    public String getNationality() {
        return nationality;
    }

    public String getIdCard() {
        return idCard;
    }

    public String getPassport() {
        return passport;
    }

    public String getCountry() {
        return country;
    }

    public String getPhone() {
        return phone;
    }

    public String getPrefix() {
        return prefix;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getMiddleName() {
        return middleName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getPatientType() {
        return patientType;
    }

    public String getVnNumber() {
        return vnNumber;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public String getVisitorNumber() {
        return visitorNumber;
    }

    public boolean isAgreeTerms() {
        return agreeTerms;
    }

    public boolean isMarketingConsent() {
        return marketingConsent;
    }
}