package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.entity.MerchantApplication;
import io.github.kaltsitaiyou.citylink.mapper.MerchantApplicationMapper;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MerchantApplicationService {

    private final MerchantApplicationMapper mapper;

    public MerchantApplicationService(MerchantApplicationMapper mapper) {
        this.mapper = mapper;
    }

    public MerchantApplication apply(
            long userId,
            String businessName,
            String licenseNumber,
            String qualificationUrl) {

        // 获批商户已经有 merchant_account，无需重复入驻。
        if (mapper.countMerchantAccount(userId) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "该用户已经取得商户身份");
        }

        MerchantApplication application = new MerchantApplication(
                userId,
                businessName.trim(),
                licenseNumber.trim(),
                qualificationUrl.trim());

        try {
            mapper.insertApplication(application);
        } catch (DuplicateKeyException exception) {
            // 数据库唯一索引保证同一用户不能同时有两条待审申请。
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "已有待审核的入驻申请",
                    exception);
        }

        // 插入后查一次，取得数据库生成的 ID、状态和创建时间。
        return mapper.findById(application.getId());
    }

    public List<MerchantApplication> mine(long userId) {
        return mapper.findMine(userId);
    }

    public PageResult<MerchantApplication> pending(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "page 或 size 超出范围");
        }

        long total = mapper.countPending();
        long offset = (long) (page - 1) * size;

        return new PageResult<>(
                mapper.findPendingPage(size, offset),
                total, page, size);
    }

    /**
     * 一次审核包含更新申请状态和可能创建商户身份。
     * @Transactional 使这两次数据库写入作为一个整体提交或回滚。
     */
    @Transactional
    public MerchantApplication review(
            long applicationId,
            long reviewerId,
            boolean approved,
            String note) {

        MerchantApplication application = mapper.findById(applicationId);
        if (application == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "申请不存在");
        }
        if (!"PENDING".equals(application.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "该申请已经审核");
        }

        String normalizedNote =
                note == null || note.isBlank() ? null : note.trim();

        // 驳回时要求说明原因，让申请人知道需要修改什么。
        if (!approved && normalizedNote == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "驳回时必须填写原因");
        }

        String newStatus = approved ? "APPROVED" : "REJECTED";
        int changed = mapper.finishReview(
                applicationId, newStatus, normalizedNote, reviewerId);

        // 两名管理员同时审核时，只有先更新成功的一方能继续。
        if (changed == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "该申请已经被其他管理员审核");
        }

        if (approved) {
            try {
                mapper.insertMerchantAccount(application);
            } catch (DuplicateKeyException exception) {
                // 包括账号或资质编号已经被用于获批商户的情况。
                // 抛出异常后，本事务中的状态更新也会回滚。
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "该账号或资质编号已经用于其他商户身份",
                        exception);
            }
        }

        return mapper.findById(applicationId);
    }

    public record PageResult<T>(
            List<T> items, long total, int page, int size) {}
}