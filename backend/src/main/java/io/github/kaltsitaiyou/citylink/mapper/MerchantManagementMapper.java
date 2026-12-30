package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.dto.MerchantWriteRequest;
import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MerchantManagementMapper {

    // 确认请求中的分类 ID 对应真实分类。
    long countCategory(@Param("categoryId") long categoryId);

    // 插入草稿；XML 将数据库生成的门店 ID 回填到 merchant.id。
    int insert(ManagedMerchant merchant);

    // 管理查询要读取经营者 ID 和状态，不能使用公开详情 SQL。
    ManagedMerchant findById(@Param("id") long id);

    // 查询当前商户名下的所有状态的门店。
    List<ManagedMerchant> findMine(
            @Param("ownerUserId") long ownerUserId);

    // WHERE 中再次核对经营者，防止修改别人的门店。
    int updateOwned(
            @Param("id") long id,
            @Param("ownerUserId") long ownerUserId,
            @Param("request") MerchantWriteRequest request);

    // 只有当前状态符合 expectedStatus 才更新，防止重复发布或下架。
    int changeStatus(
            @Param("id") long id,
            @Param("ownerUserId") long ownerUserId,
            @Param("expectedStatus") String expectedStatus,
            @Param("newStatus") String newStatus);
}