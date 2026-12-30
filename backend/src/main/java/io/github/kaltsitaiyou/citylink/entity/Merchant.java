package io.github.kaltsitaiyou.citylink.entity;

import java.math.BigDecimal;

/**
 * 公开接口返回的门店信息。
 *
 * categoryName 来自分类表，其他字段主要来自门店表。
 * owner_user_id、内部状态不放在这个公开对象里。
 */
public class Merchant {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String name;
    private String city;
    private String address;
    private String description;

    // 经纬度是小数；与 MySQL 的 DECIMAL 字段对应。
    private BigDecimal longitude;
    private BigDecimal latitude;

    // 公开评分来自评价表；详情缓存变更时同步失效。
    private BigDecimal averageRating;
    private Long reviewCount;

    // 下面的 getter/setter 供 MyBatis 映射和 JSON 转换使用。
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getDescription() { return description; }
    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getAverageRating() { return averageRating; }
    public void setAverageRating(BigDecimal averageRating) {
        this.averageRating = averageRating;
    }
    public Long getReviewCount() { return reviewCount; }
    public void setReviewCount(Long reviewCount) { this.reviewCount = reviewCount; }
}
