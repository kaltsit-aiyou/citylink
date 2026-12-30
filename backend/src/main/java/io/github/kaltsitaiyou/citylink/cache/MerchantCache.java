package io.github.kaltsitaiyou.citylink.cache;

import io.github.kaltsitaiyou.citylink.entity.Merchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantCategory;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 门店公开数据的 Redis 缓存。数据库仍是真实数据来源，缓存只加速读取。
 * 详情键带版本号，写入后的旧数据即使被并发请求补回旧键，也不会被新请求读取。
 */
@Component
public class MerchantCache {

    private static final Logger log = LoggerFactory.getLogger(MerchantCache.class);
    private static final String CATEGORIES_KEY = "citylink:merchant:categories:v1";
    private static final String DETAIL_PREFIX = "citylink:merchant:detail:v1:";
    private static final String VERSION_PREFIX = "citylink:merchant:version:v1:";
    private static final String LOCK_PREFIX = "citylink:merchant:rebuild-lock:v1:";
    private static final Duration DETAIL_TTL = Duration.ofMinutes(10);
    private static final Duration CATEGORIES_TTL = Duration.ofHours(1);
    private static final Duration NULL_TTL = Duration.ofSeconds(90);
    private static final Duration LOCK_TTL = Duration.ofSeconds(15);
    private static final Duration VERSION_TTL = Duration.ofDays(1);

    // 只有令牌相同的请求能释放锁，避免 A 锁超时后误删 B 新取得的锁。
    private static final RedisScript<Long> RELEASE_LOCK = RedisScript.of("""
            if redis.call('get', KEYS[1]) == ARGV[1] then
                return redis.call('del', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public MerchantCache(StringRedisTemplate redis, JsonMapper jsonMapper) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
    }

    public List<MerchantCategory> categories(
            Supplier<List<MerchantCategory>> databaseQuery) {
        return getOrLoad(CATEGORIES_KEY,
                new TypeReference<List<MerchantCategory>>() {},
                databaseQuery, CATEGORIES_TTL);
    }

    public Merchant detail(long id, LongFunction<Merchant> databaseQuery) {
        Supplier<Merchant> load = () -> databaseQuery.apply(id);
        try {
            // 门店修改、发布或下架时版本递增；旧版本缓存只需等自身 TTL 到期。
            String version = read(VERSION_PREFIX + id);
            String key = detailKey(id, version == null ? "0" : version);
            return getOrLoad(key, new TypeReference<Merchant>() {},
                    load, DETAIL_TTL);
        } catch (CacheUnavailableException exception) {
            log.warn("Redis 不可用，门店详情改为查询 MySQL: id={}", id,
                    exception.getCause());
            return load.get();
        }
    }

    /**
     * 在数据库事务真正提交之后切换版本，回滚时不能让缓存提前失效。
     * Redis 故障时记录日志；详情缓存有物理 TTL，不会永久保留旧数据。
     */
    public void invalidateAfterCommit(long id) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            incrementVersion(id);
                        }
                    });
        } else {
            incrementVersion(id);
        }
    }

    /** 供持久化变更任务调用；失败时保留任务，待 Redis 恢复后重试。 */
    public boolean invalidateNow(long id) {
        return incrementVersion(id);
    }

    private boolean incrementVersion(long id) {
        try {
            String versionKey = VERSION_PREFIX + id;
            Long newVersion = redis.opsForValue().increment(versionKey);
            // 版本键的寿命大于详情缓存寿命；失效后不会读到还活着的旧 v0 缓存。
            redis.expire(versionKey, VERSION_TTL);
            if (newVersion != null) {
                redis.delete(detailKey(id, Long.toString(newVersion - 1)));
            }
            return true;
        } catch (DataAccessException exception) {
            log.warn("门店已写入 MySQL，但 Redis 版本更新失败: id={}", id,
                    exception);
            return false;
        }
    }

    private String detailKey(long id, String version) {
        return DETAIL_PREFIX + id + ":" + version;
    }

    private <T> T getOrLoad(String key, TypeReference<T> type,
            Supplier<T> databaseQuery, Duration ttl) {
        try {
            CacheEntry<T> entry = cached(key, type);
            if (entry.hit()) {
                return entry.value();
            }
            return loadWithLock(key, type, databaseQuery, ttl);
        } catch (CacheUnavailableException exception) {
            log.warn("Redis 不可用，本次查询改为读取 MySQL: key={}", key,
                    exception.getCause());
            return databaseQuery.get();
        }
    }

    private <T> T loadWithLock(String key, TypeReference<T> type,
            Supplier<T> databaseQuery, Duration ttl) {
        String lockKey = LOCK_PREFIX + key;
        // 有人正在重建缓存时短暂等候；锁异常或超时则直查 MySQL，不阻塞接口。
        for (int attempt = 0; attempt < 15; attempt++) {
            String token = UUID.randomUUID().toString();
            boolean locked;
            try {
                locked = Boolean.TRUE.equals(
                        redis.opsForValue().setIfAbsent(lockKey, token, LOCK_TTL));
            } catch (DataAccessException exception) {
                throw new CacheUnavailableException(exception);
            }

            if (locked) {
                try {
                    // 双重检查：等待锁期间，其他请求可能已经填好了缓存。
                    CacheEntry<T> entry = cached(key, type);
                    if (entry.hit()) {
                        return entry.value();
                    }
                    T loaded = databaseQuery.get();
                    store(key, loaded, ttl);
                    return loaded;
                } finally {
                    unlock(lockKey, token);
                }
            }

            try {
                Thread.sleep(40);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return databaseQuery.get();
            }
            CacheEntry<T> entry = cached(key, type);
            if (entry.hit()) {
                return entry.value();
            }
        }
        // 超过约 600 毫秒还没有填好，直接查库，但不抢写缓存。
        return databaseQuery.get();
    }

    private <T> CacheEntry<T> cached(String key, TypeReference<T> type) {
        String json = read(key);
        if (json == null) {
            return new CacheEntry<>(false, null);
        }
        if (json.isEmpty()) {
            // 空字符串表示 MySQL 中没有这个门店；短 TTL 防止缓存穿透。
            return new CacheEntry<>(true, null);
        }
        try {
            return new CacheEntry<>(true, jsonMapper.readValue(json, type));
        } catch (JacksonException exception) {
            log.warn("缓存内容无法解析，删除后重查: key={}", key, exception);
            try {
                redis.delete(key);
            } catch (DataAccessException redisException) {
                throw new CacheUnavailableException(redisException);
            }
            return new CacheEntry<>(false, null);
        }
    }

    private <T> void store(String key, T value, Duration ttl) {
        try {
            // 对真实门店加随机过期时间，避免一批热门门店同时失效。
            Duration actualTtl = value == null
                    ? NULL_TTL.plusSeconds(ThreadLocalRandom.current().nextLong(30))
                    : ttl.plusSeconds(ThreadLocalRandom.current().nextLong(120));
            redis.opsForValue().set(key,
                    value == null ? "" : jsonMapper.writeValueAsString(value),
                    actualTtl);
        } catch (DataAccessException | JacksonException exception) {
            log.warn("MySQL 查询成功，写入缓存失败: key={}", key, exception);
        }
    }

    private String read(String key) {
        try {
            return redis.opsForValue().get(key);
        } catch (DataAccessException exception) {
            throw new CacheUnavailableException(exception);
        }
    }

    private void unlock(String lockKey, String token) {
        try {
            redis.execute(RELEASE_LOCK, Collections.singletonList(lockKey), token);
        } catch (DataAccessException exception) {
            // 解锁失败时等待锁自身的 15 秒过期，不能直接删除别人的锁。
            log.warn("Redis 解锁失败，等待锁自动过期: key={}", lockKey,
                    exception);
        }
    }

    private record CacheEntry<T>(boolean hit, T value) {}

    private static class CacheUnavailableException extends RuntimeException {
        CacheUnavailableException(DataAccessException cause) {
            super(cause);
        }
    }
}
