package io.github.kaltsitaiyou.citylink;

import io.github.kaltsitaiyou.citylink.cache.MerchantCache;
import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantCategory;
import io.github.kaltsitaiyou.citylink.entity.MerchantChangeEvent;
import io.github.kaltsitaiyou.citylink.entity.NearbyMerchant;
import io.github.kaltsitaiyou.citylink.mapper.MerchantChangeMapper;
import io.github.kaltsitaiyou.citylink.mapper.MerchantGeoMapper;
import io.github.kaltsitaiyou.citylink.mapper.MerchantManagementMapper;
import io.github.kaltsitaiyou.citylink.service.MerchantChangeService;
import io.github.kaltsitaiyou.citylink.service.MerchantGeoIndex;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 在 IDEA 中单独运行。只读 MySQL 元数据，Redis 使用本次运行独有的键前缀。
 * 不启动 Spring 应用，避免调度器处理开发库的待补偿事件。 */
class LocalServicesIT {
    @Test
    void developmentSchema() throws Exception {
        var tables = Map.of(
                "app_user", "id,username,password,nickname,avatar_url,role,created_at,updated_at",
                "merchant_category", "id,name,sort_order",
                "merchant", "id,category_id,owner_user_id,name,city,address,description,longitude,latitude,status,created_at,updated_at",
                "merchant_application", "id,applicant_user_id,business_name,license_number,qualification_url,status,review_note,reviewer_user_id,created_at,reviewed_at,pending_applicant_user_id",
                "merchant_account", "user_id,business_name,license_number,application_id,created_at",
                "merchant_review", "id,merchant_id,user_id,rating,content,created_at,updated_at",
                "merchant_change_event", "id,merchant_id,old_city,old_category_id,created_at,processed_at");
        try (var conn = DriverManager.getConnection(
                System.getenv().getOrDefault("SPRING_DATASOURCE_URL",
                        "jdbc:mysql://127.0.0.1:3306/citylink?connectTimeout=3000&socketTimeout=5000"),
                System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "citylink_app"),
                System.getenv("CITYLINK_DB_PASSWORD"))) {
            conn.setReadOnly(true);
            try (var statement = conn.createStatement();
                 var columns = statement.executeQuery("""
                         SELECT table_name, column_name, column_default, is_nullable, extra
                         FROM information_schema.columns WHERE table_schema = DATABASE()
                         """)) {
                var found = new java.util.HashSet<String>();
                while (columns.next()) {
                    String column = columns.getString(1) + "." + columns.getString(2);
                    found.add(column);
                    if (column.equals("app_user.role")) {
                        assertEquals("USER", columns.getString(3));
                        assertEquals("NO", columns.getString(4));
                    }
                    if (column.equals("merchant_application.pending_applicant_user_id")) {
                        assertTrue(columns.getString(5).contains("STORED GENERATED"));
                    }
                }
                tables.forEach((table, fields) -> {
                    for (var field : fields.split(",")) {
                        assertTrue(found.contains(table + "." + field), table + "." + field);
                    }
                });
            }
            try (var statement = conn.createStatement();
                 var keys = statement.executeQuery("""
                         SELECT table_name, constraint_type, constraint_name
                         FROM information_schema.table_constraints
                         WHERE table_schema = DATABASE() AND enforced = 'YES'
                         """)) {
                var found = new java.util.HashSet<String>();
                while (keys.next()) {
                    found.add(keys.getString(2) + ":" + keys.getString(3) + ":" + keys.getString(1));
                }
                for (var table : tables.keySet()) assertTrue(found.contains("PRIMARY KEY:PRIMARY:" + table), table);
                for (var key : List.of("uk_app_user_username", "uk_merchant_category_name",
                        "uk_merchant_application_pending", "uk_merchant_account_license",
                        "uk_merchant_account_application", "uk_merchant_review_author")) {
                    assertTrue(found.stream().anyMatch(k -> k.startsWith("UNIQUE:" + key + ":")), key);
                }
                assertTrue(found.contains("CHECK:ck_merchant_review_rating:merchant_review"));
                for (var key : List.of("fk_merchant_category", "fk_merchant_owner",
                        "fk_merchant_application_applicant", "fk_merchant_application_reviewer",
                        "fk_merchant_account_user", "fk_merchant_account_application",
                        "fk_merchant_review_merchant", "fk_merchant_review_user", "fk_merchant_change_merchant")) {
                    assertTrue(found.stream().anyMatch(k -> k.startsWith("FOREIGN KEY:" + key + ":")), key);
                }
            }
        }
    }

    @Test
    void redisCacheAndGeo() {
        var env = System.getenv();
        var config = new RedisStandaloneConfiguration(env.getOrDefault("CITYLINK_REDIS_HOST", "127.0.0.1"),
                Integer.parseInt(env.getOrDefault("CITYLINK_REDIS_PORT", "6379")));
        if (env.containsKey("SPRING_DATA_REDIS_PASSWORD")) config.setPassword(env.get("SPRING_DATA_REDIS_PASSWORD"));
        var client = LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(4)).build();
        var factory = new LettuceConnectionFactory(config, client);
        factory.afterPropertiesSet();
        try {
            var redis = new StringRedisTemplate(factory);
            // 仅给键加前缀。集合成员、锁值、GEO 成员仍由默认字符串序列化器处理。
            String prefix = "citylink:it:" + UUID.randomUUID() + ":";
            Set<String> touched = ConcurrentHashMap.newKeySet();
            redis.setKeySerializer(new RedisSerializer<String>() {
                public byte[] serialize(String key) {
                    touched.add(key);
                    return RedisSerializer.string().serialize(prefix + key);
                }
                public String deserialize(byte[] bytes) {
                    return RedisSerializer.string().deserialize(bytes).substring(prefix.length());
                }
            });
            try {
                var cache = new MerchantCache(redis, JsonMapper.builder().build());
                var category = new MerchantCategory();
                category.setId(1L);
                category.setName("咖啡茶饮");
                cache.categories(() -> List.of(category));
                assertEquals("咖啡茶饮", cache.categories(() -> fail("分类未命中")).get(0).getName());
                assertTrue(redis.getExpire("citylink:merchant:categories:v1") > 0);
                var shop = new ManagedMerchant();
                shop.setId(7L);
                shop.setName("验收咖啡");
                shop.setStatus("PUBLISHED");
                shop.setCity("杭州");
                shop.setCategoryId(1L);
                shop.setLongitude(new BigDecimal("120.150000"));
                shop.setLatitude(new BigDecimal("30.251000"));
                cache.detail(7, id -> shop);
                assertEquals(shop.getName(), cache.detail(7, id -> fail("详情未命中")).getName());
                assertTrue(redis.getExpire("citylink:merchant:detail:v1:7:0") > 0);
                assertFalse(redis.hasKey("citylink:merchant:rebuild-lock:v1:citylink:merchant:detail:v1:7:0"));
                assertTrue(cache.invalidateNow(7));
                assertNull(cache.detail(7, id -> null));
                assertNull(cache.detail(7, id -> fail("空值未命中")));
                assertTrue(redis.getExpire("citylink:merchant:detail:v1:7:1") > 0);

                // 用固定门店代替业务库，实际调用 Redis GEOADD、GEOSEARCH 和 ZREM。
                var geo = new MerchantGeoIndex(redis, new MerchantGeoMapper() {
                    public List<ManagedMerchant> allPublishedCoordinates() {
                        return "PUBLISHED".equals(shop.getStatus()) ? List.of(shop) : List.of();
                    }
                    public List<NearbyMerchant> findPublishedIds(List<Long> ids, String city, Long category) {
                        assertEquals(List.of(7L), ids);
                        return new ArrayList<>(List.of(NearbyMerchant.of(shop, BigDecimal.ZERO)));
                    }
                    public List<NearbyMerchant> nearbyFromDatabase(double x, double y, double radius,
                            String city, Long category, int size, long offset) {
                        return fail("不应回退到 MySQL");
                    }
                });
                var hits = geo.search("杭州", 1L, 120.15, 30.25, 1, 10);
                assertNotNull(hits);
                assertEquals(1, hits.size());
                assertEquals(111, hits.get(0).getDistanceMeters().doubleValue(), 2);
                assertTrue(geo.search("杭州", null, 120.15, 30.25, 0.05, 10).isEmpty());
                shop.setCity("新城");
                shop.setCategoryId(2L);
                retryMove(redis, cache, geo, shop);
                String previous = redis.opsForValue().get("citylink:merchant:geo:active:v1");
                assertFalse(redis.hasKey("citylink:merchant:geo:v1:" + previous + ":杭州:1"));
                assertTrue(redis.hasKey("citylink:merchant:geo:v1:" + previous + ":新城:2"));
                assertTrue(geo.search("杭州", 1L, 120.15, 30.25, 1, 10).isEmpty());
                assertEquals(1, geo.search("新城", 2L, 120.15, 30.25, 1, 10).size());
                String generation = redis.opsForValue().get("citylink:merchant:geo:active:v1");
                redis.delete("citylink:merchant:geo:v1:" + generation + ":新城:2");
                assertEquals(1, geo.search("新城", 2L, 120.15, 30.25, 1, 10).size());
                assertNotEquals(generation, redis.opsForValue().get("citylink:merchant:geo:active:v1"));
                shop.setStatus("HIDDEN");
                assertTrue(geo.refresh("新城", 2L, shop));
                assertTrue(geo.search("新城", null, 120.15, 30.25, 1, 10).isEmpty());
            } finally {
                if (!touched.isEmpty()) redis.delete(List.copyOf(touched));
            }
        } finally {
            factory.destroy();
        }
    }

    // 不更改开发库。模拟事件仓储，在隔离的 Redis 版本键上制造一次 INCR 失败并重试。
    private void retryMove(StringRedisTemplate redis, MerchantCache cache, MerchantGeoIndex geo, ManagedMerchant shop) {
        var events = mock(MerchantChangeMapper.class);
        var merchants = mock(MerchantManagementMapper.class);
        var tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var event = new MerchantChangeEvent();
        event.setId(10L);
        event.setMerchantId(shop.getId());
        event.setOldCity("杭州");
        event.setOldCategoryId(1L);
        when(merchants.findById(7L)).thenReturn(shop);
        when(events.pendingCount()).thenReturn(1L, 0L);
        when(events.findPending(50)).thenReturn(List.of(event));
        when(events.markProcessed(10L)).thenReturn(1);
        var changes = new MerchantChangeService(events, merchants, cache, geo, tx);
        changes.loadPendingState();
        String version = "citylink:merchant:version:v1:7";
        redis.opsForValue().set(version, "invalid", Duration.ofMinutes(1));
        changes.retry();
        assertTrue(changes.hasPending());
        verify(events, never()).markProcessed(anyLong());
        redis.opsForValue().set(version, "1", Duration.ofMinutes(1));
        changes.retry();
        verify(events).markProcessed(10L);
        assertFalse(changes.hasPending());
        assertEquals("2", redis.opsForValue().get(version));
    }
}
