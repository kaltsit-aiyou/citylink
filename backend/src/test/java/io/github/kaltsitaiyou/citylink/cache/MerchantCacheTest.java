package io.github.kaltsitaiyou.citylink.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kaltsitaiyou.citylink.entity.Merchant;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

class MerchantCacheTest {

    private static final String VERSION = "citylink:merchant:version:v1:7";
    private static final String DETAIL_V0 = "citylink:merchant:detail:v1:7:0";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final MerchantCache cache = new MerchantCache(redis, jsonMapper);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void cacheHitDoesNotQueryDatabase() {
        Merchant merchant = new Merchant();
        merchant.setId(7L);
        merchant.setName("街角咖啡");
        when(values.get(DETAIL_V0)).thenReturn(
                jsonMapper.writeValueAsString(merchant));

        AtomicInteger queries = new AtomicInteger();
        Merchant result = cache.detail(7L, id -> {
            queries.incrementAndGet();
            return null;
        });

        assertEquals("街角咖啡", result.getName());
        assertEquals(0, queries.get());
    }

    @Test
    void missingMerchantIsCachedWithShortExpiry() {
        when(values.get(DETAIL_V0)).thenReturn(null);
        when(values.setIfAbsent(eq("citylink:merchant:rebuild-lock:v1:" + DETAIL_V0),
                any(String.class), eq(Duration.ofSeconds(15)))).thenReturn(true);

        AtomicInteger queries = new AtomicInteger();
        assertNull(cache.detail(7L, id -> {
            queries.incrementAndGet();
            return null;
        }));

        assertEquals(1, queries.get());
        // 空字符串代表“数据库中不存在”，区别于 Redis 的 null（缓存未命中）。
        verify(values).set(eq(DETAIL_V0), eq(""), any(Duration.class));
    }

    @Test
    void newVersionDoesNotReadOldCachedMerchant() {
        Merchant oldMerchant = new Merchant();
        oldMerchant.setName("旧店名");
        Merchant newMerchant = new Merchant();
        newMerchant.setName("新店名");
        when(values.get(VERSION)).thenReturn("0", "1");
        when(values.get(DETAIL_V0)).thenReturn(
                jsonMapper.writeValueAsString(oldMerchant));
        when(values.get("citylink:merchant:detail:v1:7:1")).thenReturn(
                jsonMapper.writeValueAsString(newMerchant));

        assertEquals("旧店名", cache.detail(7L, id -> null).getName());
        assertEquals("新店名", cache.detail(7L, id -> null).getName());
    }

    @Test
    void redisUnavailableFallsBackToDatabase() {
        when(values.get(VERSION)).thenThrow(
                new RedisConnectionFailureException("Redis 连接失败"));
        AtomicInteger queries = new AtomicInteger();

        Merchant result = cache.detail(7L, id -> {
            queries.incrementAndGet();
            Merchant merchant = new Merchant();
            merchant.setId(id);
            return merchant;
        });

        assertEquals(Long.valueOf(7L), result.getId());
        assertEquals(1, queries.get());
    }

    @Test
    void invalidatesOnlyAfterDatabaseCommit() {
        when(values.increment(VERSION)).thenReturn(1L);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            cache.invalidateAfterCommit(7L);

            // 数据库事务尚未提交，不可以先切换公开缓存的版本。
            verify(values, never()).increment(VERSION);
            for (TransactionSynchronization synchronization
                    : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }

            verify(values).increment(VERSION);
            verify(redis).delete(DETAIL_V0);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }
}
