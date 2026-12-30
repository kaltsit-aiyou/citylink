package io.github.kaltsitaiyou.citylink.entity;

import java.time.LocalDateTime;

/**
 * 一次商户入驻申请。
 * 审核通过或驳回后保留本条记录；再次申请会插入新记录。
 */
public class MerchantApplication {

    private Long id;
    private Long applicantUserId;
    private String businessName;
    private String licenseNumber;
    private String qualificationUrl;
    private String status;
    private String reviewNote;
    private Long reviewerUserId;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;

    // MyBatis 查询数据库时需要能够创建空对象。
    public MerchantApplication() {
    }

    // 用户提交新申请时，先构造要插入数据库的对象。
    public MerchantApplication(
            Long applicantUserId,
            String businessName,
            String licenseNumber,
            String qualificationUrl) {
        this.applicantUserId = applicantUserId;
        this.businessName = businessName;
        this.licenseNumber = licenseNumber;
        this.qualificationUrl = qualificationUrl;
    }

    // getter/setter 用于 MyBatis 映射与接口 JSON 序列化。
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getApplicantUserId() { return applicantUserId; }
    public void setApplicantUserId(Long applicantUserId) {
        this.applicantUserId = applicantUserId;
    }

    public String getBusinessName() { return businessName; }
    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    public String getLicenseNumber() { return licenseNumber; }
    public void setLicenseNumber(String licenseNumber) {
        this.licenseNumber = licenseNumber;
    }

    public String getQualificationUrl() { return qualificationUrl; }
    public void setQualificationUrl(String qualificationUrl) {
        this.qualificationUrl = qualificationUrl;
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) {
        this.reviewNote = reviewNote;
    }

    public Long getReviewerUserId() { return reviewerUserId; }
    public void setReviewerUserId(Long reviewerUserId) {
        this.reviewerUserId = reviewerUserId;
    }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }
}