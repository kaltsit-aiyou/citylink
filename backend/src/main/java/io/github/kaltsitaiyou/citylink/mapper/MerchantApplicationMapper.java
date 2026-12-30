package io.github.kaltsitaiyou.citylink.mapper;

import io.github.kaltsitaiyou.citylink.entity.MerchantApplication;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MerchantApplicationMapper {

    // 插入申请；XML 会把数据库生成的 ID 回填到 application.id。
    int insertApplication(MerchantApplication application);

    // 用户只能查询自己的申请历史，按最新申请排在前面。
    List<MerchantApplication> findMine(@Param("userId") long userId);

    // 审核时按申请 ID 查询，确认申请存在且仍处于待审状态。
    MerchantApplication findById(@Param("id") long id);

    // 管理员待审列表需要总数和本页内容。
    long countPending();

    List<MerchantApplication> findPendingPage(
            @Param("size") int size,
            @Param("offset") long offset);

    // 已取得商户身份的用户不应再次提交入驻申请。
    long countMerchantAccount(@Param("userId") long userId);

    // 只允许把 PENDING 更新为审核结果；返回值是修改的行数。
    int finishReview(
            @Param("id") long id,
            @Param("status") String status,
            @Param("note") String note,
            @Param("reviewerId") long reviewerId);

    // 审核通过时创建商户身份，与 finishReview 放在同一个事务里。
    int insertMerchantAccount(
            @Param("application") MerchantApplication application);
}