package model;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Model ที่ใช้ส่งข้อมูลจาก Service ไป Repository
 */
public class WifiRegistration {

    private UUID id;

    private String typeNationality;
    private String passportNum;
    private String nationality;
    private String idCard;
    private String phoneNum;

    private String firstname;
    private String middleName;
    private String lastname;

    private String typePatient;
    private String vnPatient;
    private String numRoom;
    private String visitorComment;

    private boolean consentAcceptPolicy;
    private boolean consentAcceptInfo;

    private String username;
    private String password;

    private LocalDate expireDate;
    private String prefaceName;

    /**
     * สถานะการสร้างบัญชีที่ Router: PENDING / OK / FAILED
     */
    private String routerStatus = "PENDING";

    public String getRouterStatus() {
        return routerStatus;
    }

    public void setRouterStatus(String routerStatus) {
        this.routerStatus = routerStatus;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getTypeNationality() {
        return typeNationality;
    }

    public void setTypeNationality(String typeNationality) {
        this.typeNationality = typeNationality;
    }

    public String getPassportNum() {
        return passportNum;
    }

    public void setPassportNum(String passportNum) {
        this.passportNum = passportNum;
    }

    public String getNationality() {
        return nationality;
    }

    public void setNationality(String nationality) {
        this.nationality = nationality;
    }

    public String getIdCard() {
        return idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    public String getPhoneNum() {
        return phoneNum;
    }

    public void setPhoneNum(String phoneNum) {
        this.phoneNum = phoneNum;
    }

    public String getFirstname() {
        return firstname;
    }

    public void setFirstname(String firstname) {
        this.firstname = firstname;
    }

    public String getMiddleName() {
        return middleName;
    }

    public void setMiddleName(String middleName) {
        this.middleName = middleName;
    }

    public String getLastname() {
        return lastname;
    }

    public void setLastname(String lastname) {
        this.lastname = lastname;
    }

    public String getTypePatient() {
        return typePatient;
    }

    public void setTypePatient(String typePatient) {
        this.typePatient = typePatient;
    }

    public String getVnPatient() {
        return vnPatient;
    }

    public void setVnPatient(String vnPatient) {
        this.vnPatient = vnPatient;
    }

    public String getNumRoom() {
        return numRoom;
    }

    public void setNumRoom(String numRoom) {
        this.numRoom = numRoom;
    }

    public String getVisitorComment() {
        return visitorComment;
    }

    public void setVisitorComment(String visitorComment) {
        this.visitorComment = visitorComment;
    }

    public boolean isConsentAcceptPolicy() {
        return consentAcceptPolicy;
    }

    public void setConsentAcceptPolicy(boolean value) {
        this.consentAcceptPolicy = value;
    }

    public boolean isConsentAcceptInfo() {
        return consentAcceptInfo;
    }

    public void setConsentAcceptInfo(boolean value) {
        this.consentAcceptInfo = value;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public LocalDate getExpireDate() {
        return expireDate;
    }

    public void setExpireDate(LocalDate expireDate) {
        this.expireDate = expireDate;
    }

    public String getPrefaceName() {
        return prefaceName;
    }

    public void setPrefaceName(String prefaceName) {
        this.prefaceName = prefaceName;
    }
}