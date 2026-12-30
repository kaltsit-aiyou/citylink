package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.entity.MerchantReview;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MerchantReviewMapper {
    @Insert("""
            INSERT INTO merchant_review (merchant_id, user_id, rating, content)
            VALUES (#{merchantId}, #{userId}, #{rating}, #{content})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MerchantReview review);

    @Select("""
            SELECT id, merchant_id AS merchantId, user_id AS userId,
                   rating, content, created_at AS createdAt, updated_at AS updatedAt
            FROM merchant_review WHERE id = #{id}
            """)
    MerchantReview findById(@Param("id") long id);

    @Select("""
            SELECT id, merchant_id AS merchantId, user_id AS userId,
                   rating, content, created_at AS createdAt, updated_at AS updatedAt
            FROM merchant_review WHERE merchant_id = #{merchantId} AND user_id = #{userId}
            """)
    MerchantReview findMine(@Param("merchantId") long merchantId,
            @Param("userId") long userId);

    @Select("SELECT COUNT(*) FROM merchant_review WHERE merchant_id = #{merchantId}")
    long count(@Param("merchantId") long merchantId);

    @Select("""
            SELECT r.id, r.merchant_id AS merchantId, r.user_id AS userId,
                   r.rating, r.content, r.created_at AS createdAt,
                   r.updated_at AS updatedAt
            FROM merchant_review r JOIN merchant m ON m.id = r.merchant_id
            WHERE r.merchant_id = #{merchantId} AND m.status = 'PUBLISHED'
            ORDER BY r.id DESC LIMIT #{size} OFFSET #{offset}
            """)
    List<MerchantReview> findPage(@Param("merchantId") long merchantId,
            @Param("size") int size, @Param("offset") long offset);

    // WHERE 再次绑定用户身份，避免只依赖业务层的归属检查。
    @Update("""
            UPDATE merchant_review SET rating = #{rating}, content = #{content}
            WHERE merchant_id = #{merchantId} AND user_id = #{userId}
            """)
    int updateMine(@Param("merchantId") long merchantId, @Param("userId") long userId,
            @Param("rating") int rating, @Param("content") String content);

    @Delete("DELETE FROM merchant_review WHERE merchant_id = #{merchantId} AND user_id = #{userId}")
    int deleteMine(@Param("merchantId") long merchantId, @Param("userId") long userId);
}
