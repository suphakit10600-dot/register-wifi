package model;

public class ExpireConfig {

    private int expireOpd;
    private int expireIpd;
    private int expireVisitor;

    public ExpireConfig() {
    }

    public ExpireConfig(int expireOpd, int expireIpd) {
        this.expireOpd = expireOpd;
        this.expireIpd = expireIpd;
    }

    public ExpireConfig(int expireOpd, int expireIpd, int expireVisitor) {
        this.expireOpd = expireOpd;
        this.expireIpd = expireIpd;
        this.expireVisitor = expireVisitor;
    }

    public int getExpireOpd() {
        return expireOpd;
    }

    public void setExpireOpd(int expireOpd) {
        this.expireOpd = expireOpd;
    }

    public int getExpireIpd() {
        return expireIpd;
    }

    public void setExpireIpd(int expireIpd) {
        this.expireIpd = expireIpd;
    }

    public int getExpireVisitor() {
        return expireVisitor;
    }

    public void setExpireVisitor(int expireVisitor) {
        this.expireVisitor = expireVisitor;
    }
}