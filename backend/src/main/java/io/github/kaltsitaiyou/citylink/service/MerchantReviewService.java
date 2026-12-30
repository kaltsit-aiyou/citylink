package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.dto.MerchantReviewRequest;
import io.github.kaltsitaiyou.citylink.entity.MerchantReview;
import io.github.kaltsitaiyou.citylink.mapper.MerchantMapper;
import io.github.kaltsitaiyou.citylink.mapper.MerchantReviewMapper;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MerchantReviewService {
    private final MerchantReviewMapper reviews;
    private final MerchantMapper merchants;
    private final MerchantChangeService changes;

    public MerchantReviewService(MerchantReviewMapper reviews,
            MerchantMapper merchants, MerchantChangeService changes) {
        this.reviews = reviews;
        this.merchants = merchants;
        this.changes = changes;
    }

    public MerchantService.PageResult<MerchantReview> list(long merchantId, int page, int size) {
        requirePublished(merchantId);
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分页参数不合法");
        }
        return new MerchantService.PageResult<>(
                reviews.findPage(merchantId, size, (long) (page - 1) * size),
                reviews.count(merchantId), page, size);
    }

    @Transactional
    public MerchantReview create(long merchantId, long userId, MerchantReviewRequest request) {
        requirePublished(merchantId);
        MerchantReview review = new MerchantReview();
        review.setMerchantId(merchantId);
        review.setUserId(userId);
        review.setRating(request.rating());
        review.setContent(request.content().trim());
        try {
            reviews.insert(review);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已评价过这家门店", exception);
        }
        // 评价平均分属于公开门店详情；事务提交后必须让缓存失效。
        changes.record(merchantId, null, null);
        return reviews.findById(review.getId());
    }

    @Transactional
    public MerchantReview update(long merchantId, long userId, MerchantReviewRequest request) {
        requirePublished(merchantId);
        if (reviews.findMine(merchantId, userId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "尚未评价这家门店");
        }
        // 即使分数和文字未变化，也属于合法的幂等修改。
        reviews.updateMine(merchantId, userId, request.rating(), request.content().trim());
        changes.record(merchantId, null, null);
        return reviews.findMine(merchantId, userId);
    }

    @Transactional
    public void delete(long merchantId, long userId) {
        if (reviews.deleteMine(merchantId, userId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "尚未评价这家门店");
        }
        changes.record(merchantId, null, null);
    }

    private void requirePublished(long merchantId) {
        if (merchants.findPublishedById(merchantId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "门店不存在");
        }
    }
}
