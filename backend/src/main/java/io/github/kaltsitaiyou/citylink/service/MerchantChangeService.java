package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.cache.MerchantCache;
import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantChangeEvent;
import io.github.kaltsitaiyou.citylink.mapper.MerchantChangeMapper;
import io.github.kaltsitaiyou.citylink.mapper.MerchantManagementMapper;
import jakarta.annotation.PostConstruct;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 事务内记录变更，提交后同步 Redis；同步失败由定时任务重试。 */
@Service
public class MerchantChangeService {
    private static final Logger log = LoggerFactory.getLogger(MerchantChangeService.class);
    private final MerchantChangeMapper events;
    private final MerchantManagementMapper merchants;
    private final MerchantCache cache;
    private final MerchantGeoIndex geo;
    private final AtomicBoolean pending = new AtomicBoolean();
    private final TransactionTemplate completionTransaction;

    public MerchantChangeService(MerchantChangeMapper events, MerchantManagementMapper merchants,
            MerchantCache cache, MerchantGeoIndex geo, PlatformTransactionManager transactionManager) {
        this.events = events;
        this.merchants = merchants;
        this.cache = cache;
        this.geo = geo;
        // afterCommit 回调还绑定着原连接；标记完成必须另开事务才能真正提交。
        this.completionTransaction = new TransactionTemplate(transactionManager);
        this.completionTransaction.setPropagationBehavior(
                TransactionTemplate.PROPAGATION_REQUIRES_NEW);
    }

    @PostConstruct
    public void loadPendingState() {
        pending.set(events.pendingCount() > 0);
    }

    public void record(long merchantId, String oldCity, Long oldCategoryId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("门店变更记录必须与业务写入在同一事务中");
        }
        MerchantChangeEvent event = new MerchantChangeEvent();
        event.setMerchantId(merchantId);
        event.setOldCity(oldCity);
        event.setOldCategoryId(oldCategoryId);
        events.insert(event);
        pending.set(true);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() { synchronize(); }
        });
    }

    public boolean hasPendingFor(long merchantId) {
        return pending.get() && events.pendingFor(merchantId) > 0;
    }

    public boolean hasPending() { return pending.get(); }

    @Scheduled(initialDelay = 5000, fixedDelay = 5000)
    public void retry() {
        // 其他进程或上一次异常退出也可能留下记录；不能只看本进程内的标志。
        if (pending.get() || events.pendingCount() > 0) {
            pending.set(true);
            synchronize();
        }
    }

    public synchronized void synchronize() {
        try {
            for (MerchantChangeEvent event : events.findPending(50)) {
                ManagedMerchant current = merchants.findById(event.getMerchantId());
                if (current == null) { continue; }
                // 重复执行只会多切换一次版本、重放当前 GEO 位置，不会写回旧资料。
                if (!cache.invalidateNow(event.getMerchantId())
                        || !geo.refresh(event.getOldCity(), event.getOldCategoryId(), current)) {
                    pending.set(true);
                    return;
                }
                completionTransaction.execute(status -> events.markProcessed(event.getId()));
            }
            pending.set(events.pendingCount() > 0);
        } catch (Exception exception) {
            pending.set(true);
            log.warn("门店变更已提交 MySQL，Redis 同步等待下次重试", exception);
        }
    }
}
