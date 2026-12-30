package io.github.kaltsitaiyou.citylink.entity;

/** MySQL 中待同步到 Redis 的门店变更；保存旧位置便于从旧 GEO 索引删除。 */
public class MerchantChangeEvent {
    private Long id;
    private Long merchantId;
    private String oldCity;
    private Long oldCategoryId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMerchantId() { return merchantId; }
    public void setMerchantId(Long merchantId) { this.merchantId = merchantId; }
    public String getOldCity() { return oldCity; }
    public void setOldCity(String oldCity) { this.oldCity = oldCity; }
    public Long getOldCategoryId() { return oldCategoryId; }
    public void setOldCategoryId(Long oldCategoryId) { this.oldCategoryId = oldCategoryId; }
}
