package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.entity.NearbyMerchant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MerchantGeoMapper {
    // Redis 索引可随时重建；只从 MySQL 读取当前公开且有坐标的门店。
    @Select("""
            SELECT id, category_id AS categoryId, city, longitude, latitude, status
            FROM merchant WHERE status = 'PUBLISHED'
              AND longitude IS NOT NULL AND latitude IS NOT NULL
            """)
    List<ManagedMerchant> allPublishedCoordinates();

    // Redis GEO 查询后，再从 MySQL 检查状态与分类，避免返回已下架门店。
    List<NearbyMerchant> findPublishedIds(@Param("ids") List<Long> ids,
            @Param("city") String city, @Param("categoryId") Long categoryId);

    // Redis 不可用时使用相同的距离单位与排序规则。
    List<NearbyMerchant> nearbyFromDatabase(@Param("longitude") double longitude,
            @Param("latitude") double latitude, @Param("radiusMeters") double radiusMeters,
            @Param("city") String city, @Param("categoryId") Long categoryId,
            @Param("size") int size, @Param("offset") long offset);
}
