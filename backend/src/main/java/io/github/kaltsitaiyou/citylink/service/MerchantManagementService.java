package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.dto.MerchantWriteRequest;
import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.mapper.MerchantApplicationMapper;
import io.github.kaltsitaiyou.citylink.mapper.MerchantManagementMapper;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MerchantManagementService {

    private final MerchantManagementMapper managementMapper;
    private final MerchantApplicationMapper applicationMapper;
    private final MerchantChangeService changes;

    public MerchantManagementService(
            MerchantManagementMapper managementMapper,
            MerchantApplicationMapper applicationMapper,
            MerchantChangeService changes) {
        this.managementMapper = managementMapper;
        this.applicationMapper = applicationMapper;
        this.changes = changes;
    }

    public ManagedMerchant create(
            long userId, MerchantWriteRequest request) {

        // 只有审核通过并生成 merchant_account 的用户才可经营。
        requireMerchantAccount(userId);
        requireExistingCategory(request.getCategoryId());
        trimText(request);

        ManagedMerchant merchant = new ManagedMerchant();
        merchant.setOwnerUserId(userId);     // 取自 JWT，不取自请求体。
        merchant.setStatus("DRAFT");         // 新门店先保存为草稿。
        merchant.setCategoryId(request.getCategoryId());
        merchant.setName(request.getName());
        merchant.setCity(request.getCity());
        merchant.setAddress(request.getAddress());
        merchant.setDescription(request.getDescription());
        merchant.setLongitude(request.getLongitude());
        merchant.setLatitude(request.getLatitude());

        managementMapper.insert(merchant);

        // 自增 ID 已回填到 merchant，重新查询取得分类名称等完整信息。
        return managementMapper.findById(merchant.getId());
    }

    public List<ManagedMerchant> mine(long userId) {
        requireMerchantAccount(userId);
        return managementMapper.findMine(userId);
    }

    public ManagedMerchant detail(long userId, long merchantId) {
        return findOwned(userId, merchantId);
    }

    @Transactional
    public ManagedMerchant update(
            long userId, long merchantId,
            MerchantWriteRequest request) {

        ManagedMerchant old = findOwned(userId, merchantId);
        requireExistingCategory(request.getCategoryId());
        trimText(request);

        // SQL 中也带 owner_user_id，归属检查不只停留在 Java 层。
        managementMapper.updateOwned(
                merchantId, userId, request);

        // 事务成功提交后提升门店缓存版本；回滚时不能影响旧缓存。
        changes.record(merchantId, old.getCity(), old.getCategoryId());

        // 已发布门店修改资料后，公开查询会读取修改后的数据库值。
        return managementMapper.findById(merchantId);
    }

    @Transactional
    public ManagedMerchant publish(long userId, long merchantId) {
        ManagedMerchant merchant = findOwned(userId, merchantId);
        String oldStatus = merchant.getStatus();

        // 草稿首次发布、已下架门店重新上架。
        if (!"DRAFT".equals(oldStatus)
                && !"HIDDEN".equals(oldStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "当前门店不能重复发布");
        }

        int changed = managementMapper.changeStatus(
                merchantId, userId, oldStatus, "PUBLISHED");
        if (changed == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "门店状态已变化，请重新查询");
        }

        changes.record(merchantId, merchant.getCity(), merchant.getCategoryId());

        return managementMapper.findById(merchantId);
    }

    @Transactional
    public ManagedMerchant hide(long userId, long merchantId) {
        ManagedMerchant merchant = findOwned(userId, merchantId);

        if (!"PUBLISHED".equals(merchant.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "只有已发布门店可以下架");
        }

        int changed = managementMapper.changeStatus(
                merchantId, userId, "PUBLISHED", "HIDDEN");
        if (changed == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "门店状态已变化，请重新查询");
        }

        changes.record(merchantId, merchant.getCity(), merchant.getCategoryId());

        return managementMapper.findById(merchantId);
    }

    private void requireMerchantAccount(long userId) {
        if (applicationMapper.countMerchantAccount(userId) == 0) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "该用户尚未取得商户经营资格");
        }
    }

    private void requireExistingCategory(long categoryId) {
        if (managementMapper.countCategory(categoryId) == 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "门店分类不存在");
        }
    }

    private ManagedMerchant findOwned(long userId, long merchantId) {
        requireMerchantAccount(userId);
        ManagedMerchant merchant =
                managementMapper.findById(merchantId);

        if (merchant == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "门店不存在");
        }

        if (!Objects.equals(merchant.getOwnerUserId(), userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "不能管理其他商户的门店");
        }

        return merchant;
    }

    private void trimText(MerchantWriteRequest request) {
        // 去掉输入两端的空格，避免把“  杭州  ”作为另一个城市保存。
        request.setName(request.getName().trim());
        request.setCity(request.getCity().trim());
        request.setAddress(request.getAddress().trim());
        request.setDescription(request.getDescription().trim());
    }
}
