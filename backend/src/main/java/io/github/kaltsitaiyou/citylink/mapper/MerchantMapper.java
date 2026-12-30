package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.entity.Merchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantCategory;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MerchantMapper {

    /**
     * 查询全部分类：先按展示顺序排序，再按 ID 排序。
     */
    @Select("""
        SELECT id, name
        FROM merchant_category
        ORDER BY sort_order, id
        """)
    List<MerchantCategory> findCategories();

    /**
     * 计算符合分类和城市条件的已发布门店数量。
     * 动态筛选 SQL 写在 MerchantMapper.xml 中。
     */
    long countPublished(
            @Param("categoryId") Long categoryId,
            @Param("city") String city);

    /**
     * 查询一页已发布门店。
     * size 是本页最多返回的条数；offset 是需要跳过的条数。
     */
    List<Merchant> findPublishedPage(
            @Param("categoryId") Long categoryId,
            @Param("city") String city,
            @Param("size") int size,
            @Param("offset") long offset);

    /**
     * 按 ID 查询已发布门店。
     * 查不到时返回 null，后续由 Service 转成 HTTP 404。
     */
    @Select("""
        SELECT m.id,
               m.category_id AS categoryId,
               c.name AS categoryName,
               m.name, m.city, m.address, m.description,
               m.longitude, m.latitude,
               (SELECT COALESCE(ROUND(AVG(r.rating), 1), 0)
                FROM merchant_review r WHERE r.merchant_id = m.id) AS averageRating,
               (SELECT COUNT(*) FROM merchant_review r
                WHERE r.merchant_id = m.id) AS reviewCount
        FROM merchant m
        JOIN merchant_category c ON c.id = m.category_id
        WHERE m.id = #{id} AND m.status = 'PUBLISHED'
        """)
    Merchant findPublishedById(@Param("id") long id);

    // 搜索条件与计数 SQL 必须一致，否则 items 和 total 会对不上。
    long countSearch(@Param("keyword") String keyword,
            @Param("categoryId") Long categoryId, @Param("city") String city);

    List<Merchant> search(@Param("keyword") String keyword,
            @Param("categoryId") Long categoryId, @Param("city") String city,
            @Param("size") int size, @Param("offset") long offset);
}
