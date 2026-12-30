package io.github.kaltsitaiyou.citylink.entity;

/**
 * 商户管理接口使用的门店对象。
 *
 * 继承 Merchant 的名称、地址、分类等字段；
 * 额外提供经营者 ID 和内部状态。
 * 公开查询仍使用 Merchant，不会因此增加这两个返回字段。
 */
public class ManagedMerchant extends Merchant {

    private Long ownerUserId;
    private String status;

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}