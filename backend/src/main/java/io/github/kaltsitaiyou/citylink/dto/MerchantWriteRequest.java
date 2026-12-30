package io.github.kaltsitaiyou.citylink.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * 新建和完整修改门店时使用的请求体。
 *
 * PUT 修改需要再次提交这些字段，属于完整更新；
 * 本步不设计只修改单个字段的 PATCH 接口。
 */
public class MerchantWriteRequest {

    // 分类必须存在；具体是否存在还要由 Service 查询数据库。
    @NotNull
    @Positive
    private Long categoryId;

    @NotBlank
    @Size(max = 100)
    private String name;

    @NotBlank
    @Size(max = 50)
    private String city;

    @NotBlank
    @Size(max = 255)
    private String address;

    @NotBlank
    @Size(max = 1000)
    private String description;

    // 经纬度为后续附近门店查询准备，创建时一起提供。
    @NotNull
    // MySQL ST_Distance_Sphere 对经度 -180° 的边界不接受。
    @DecimalMin(value = "-180", inclusive = false)
    @DecimalMax("180")
    private BigDecimal longitude;

    @NotNull
    // Redis GEO 只接受约 ±85.05112878° 以内的纬度。
    @DecimalMin("-85.05112878")
    @DecimalMax("85.05112878")
    private BigDecimal latitude;

    // Jackson 读取 JSON 时需要能够创建对象并设置字段。
    public MerchantWriteRequest() {
    }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getAddress() { return address; }
    public void setAddress(String address) {
        this.address = address;
    }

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
}
