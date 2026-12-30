package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.entity.NearbyMerchant;
import io.github.kaltsitaiyou.citylink.mapper.MerchantGeoMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

/** MySQL 为真值，Redis 仅保存可以整批重建的城市/分类位置索引。 */
@Service
public class MerchantGeoIndex {
    private static final Logger log = LoggerFactory.getLogger(MerchantGeoIndex.class);
    private static final String ACTIVE = "citylink:merchant:geo:active:v1";
    private static final String PREFIX = "citylink:merchant:geo:v1:";
    private static final String REGISTRY = "citylink:merchant:geo:keys:v1:";
    private final StringRedisTemplate redis;
    private final MerchantGeoMapper mapper;

    public MerchantGeoIndex(StringRedisTemplate redis, MerchantGeoMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** 用新代际建完整索引后才切换指针，查询者不会看到半成品。 */
    public synchronized boolean rebuildIfMissing() {
        try {
            if (redis.opsForValue().get(ACTIVE) != null) {
                return true;
            }
            String generation = UUID.randomUUID().toString();
            for (ManagedMerchant merchant : mapper.allPublishedCoordinates()) {
                add(generation, merchant, true);
            }
            // 全部 GEO 键建好后再发布代际，空城市也有合法的 active 标记。
            Set<String> keys = redis.opsForSet().members(REGISTRY + generation);
            if (keys != null) {
                for (String key : keys) { redis.persist(key); }
            }
            redis.persist(REGISTRY + generation);
            redis.opsForValue().set(ACTIVE, generation);
            return true;
        } catch (DataAccessException exception) {
            log.warn("GEO 索引尚未就绪，本次附近查询改查 MySQL", exception);
            return false;
        }
    }

    /** 重放事件时先删除旧城市/分类里的 ID，再按 MySQL 当前状态添加。 */
    public boolean refresh(String oldCity, Long oldCategoryId, ManagedMerchant current) {
        try {
            String generation = redis.opsForValue().get(ACTIVE);
            if (generation == null) {
                // 下次附近查询会从 MySQL 整体重建，不需要局部写入。
                return true;
            }
            String member = Long.toString(current.getId());
            if (oldCity != null && oldCategoryId != null) {
                redis.opsForZSet().remove(key(generation, oldCity, null), member);
                redis.opsForZSet().remove(key(generation, oldCity, oldCategoryId), member);
            }
            redis.opsForZSet().remove(key(generation, current.getCity(), null), member);
            redis.opsForZSet().remove(key(generation, current.getCity(), current.getCategoryId()), member);
            if ("PUBLISHED".equals(current.getStatus())
                    && current.getLongitude() != null && current.getLatitude() != null) {
                add(generation, current, false);
            }
            return true;
        } catch (DataAccessException exception) {
            log.warn("GEO 同步失败，保留 MySQL 变更记录等待重试", exception);
            return false;
        }
    }

    /** null 表示 Redis 不可用；空列表表示确实没有附近门店。 */
    public List<NearbyMerchant> search(String city, Long categoryId,
            double longitude, double latitude, double radiusKm, int count) {
        if (!rebuildIfMissing()) { return null; }
        try {
            String generation = redis.opsForValue().get(ACTIVE);
            if (generation == null) { return null; }
            String geoKey = key(generation, city, categoryId);
            // Redis 如果只丢了一条 GEO 键而 active 指针仍在，不能把丢失误认作空城市。
            if (Boolean.TRUE.equals(redis.opsForSet().isMember(REGISTRY + generation, geoKey))
                    && !Boolean.TRUE.equals(redis.hasKey(geoKey))) {
                redis.delete(ACTIVE);
                if (!rebuildIfMissing()) { return null; }
                generation = redis.opsForValue().get(ACTIVE);
                if (generation == null) { return null; }
                geoKey = key(generation, city, categoryId);
            }
            var args = RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                    .includeDistance().sortAscending().limit(count);
            GeoResults<RedisGeoCommands.GeoLocation<String>> found = redis.opsForGeo().search(
                    geoKey,
                    GeoReference.fromCoordinate(longitude, latitude),
                    new Distance(radiusKm, Metrics.KILOMETERS), args);
            if (found == null || found.getContent().isEmpty()) { return List.of(); }

            List<Long> ids = new ArrayList<>();
            Map<Long, BigDecimal> distances = new HashMap<>();
            for (GeoResult<RedisGeoCommands.GeoLocation<String>> hit : found) {
                long id = Long.parseLong(hit.getContent().getName());
                ids.add(id);
                distances.put(id, BigDecimal.valueOf(hit.getDistance().getValue() * 1000));
            }
            List<NearbyMerchant> result = mapper.findPublishedIds(ids, city, categoryId);
            // 候选上限被脏 ID 占满时改走 MySQL，避免产生缺口页。
            if (found.getContent().size() == count && result.size() < count) {
                return null;
            }
            // MySQL 重新核对已发布状态；仍按 Redis 计算的距离排序。
            result.forEach(m -> m.setDistanceMeters(distances.get(m.getId())));
            result.sort(Comparator.comparing(NearbyMerchant::getDistanceMeters)
                    .thenComparing(NearbyMerchant::getId));
            return result;
        } catch (DataAccessException exception) {
            log.warn("Redis GEO 不可用，附近门店改查 MySQL", exception);
            return null;
        }
    }

    private void add(String generation, ManagedMerchant merchant, boolean temporary) {
        Point point = new Point(merchant.getLongitude().doubleValue(),
                merchant.getLatitude().doubleValue());
        for (Long category : new Long[]{null, merchant.getCategoryId()}) {
            String geoKey = key(generation, merchant.getCity(), category);
            redis.opsForGeo().add(geoKey, point, merchant.getId().toString());
            redis.opsForSet().add(REGISTRY + generation, geoKey);
            // 发布指针前的半成品在异常退出时会自动清理。
            if (temporary) {
                redis.expire(geoKey, Duration.ofHours(1));
                redis.expire(REGISTRY + generation, Duration.ofHours(1));
            }
        }
    }

    private String key(String generation, String city, Long categoryId) {
        // 城市来自数据库或明确的请求参数；分类 0 表示该城市全部分类。
        return PREFIX + generation + ":" + city + ":"
                + (categoryId == null ? "all" : categoryId);
    }
}
