package io.github.kaltsitaiyou.citylink.entity;

import java.math.BigDecimal;

/** 附近门店返回的距离以米计；其余字段沿用公开门店对象。 */
public class NearbyMerchant extends Merchant {
    private BigDecimal distanceMeters;

    public BigDecimal getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(BigDecimal distanceMeters) {
        this.distanceMeters = distanceMeters;
    }

    public static NearbyMerchant of(Merchant merchant, BigDecimal distance) {
        NearbyMerchant result = new NearbyMerchant();
        result.setId(merchant.getId());
        result.setCategoryId(merchant.getCategoryId());
        result.setCategoryName(merchant.getCategoryName());
        result.setName(merchant.getName());
        result.setCity(merchant.getCity());
        result.setAddress(merchant.getAddress());
        result.setDescription(merchant.getDescription());
        result.setLongitude(merchant.getLongitude());
        result.setLatitude(merchant.getLatitude());
        result.setAverageRating(merchant.getAverageRating());
        result.setReviewCount(merchant.getReviewCount());
        result.setDistanceMeters(distance);
        return result;
    }
}
