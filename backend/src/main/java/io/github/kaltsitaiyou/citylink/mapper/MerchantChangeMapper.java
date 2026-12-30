package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.entity.MerchantChangeEvent;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MerchantChangeMapper {
    @Insert("""
            INSERT INTO merchant_change_event (merchant_id, old_city, old_category_id)
            VALUES (#{merchantId}, #{oldCity}, #{oldCategoryId})
            """)
    int insert(MerchantChangeEvent event);

    @Select("""
            SELECT id, merchant_id AS merchantId, old_city AS oldCity,
                   old_category_id AS oldCategoryId
            FROM merchant_change_event WHERE processed_at IS NULL
            ORDER BY id LIMIT #{limit}
            """)
    List<MerchantChangeEvent> findPending(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM merchant_change_event WHERE processed_at IS NULL")
    long pendingCount();

    @Select("""
            SELECT COUNT(*) FROM merchant_change_event
            WHERE merchant_id = #{merchantId} AND processed_at IS NULL
            """)
    long pendingFor(@Param("merchantId") long merchantId);

    @Update("""
            UPDATE merchant_change_event SET processed_at = CURRENT_TIMESTAMP
            WHERE id = #{id} AND processed_at IS NULL
            """)
    int markProcessed(@Param("id") long id);
}
