package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.entity.NearbyMerchant;
import io.github.kaltsitaiyou.citylink.mapper.MerchantGeoMapper;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MerchantNearbyService {
    private final MerchantGeoIndex geo;
    private final MerchantGeoMapper mapper;
    private final MerchantChangeService changes;

    public MerchantNearbyService(MerchantGeoIndex geo, MerchantGeoMapper mapper,
            MerchantChangeService changes) {
        this.geo = geo;
        this.mapper = mapper;
        this.changes = changes;
    }

    public NearbyPage nearby(String city, double longitude, double latitude,
            double radiusKm, Long categoryId, int page, int size) {
        if (city == null || city.isBlank() || city.trim().length() > 50
                || !Double.isFinite(longitude) || longitude <= -180 || longitude > 180
                || !Double.isFinite(latitude) || Math.abs(latitude) > 85.05112878
                || !Double.isFinite(radiusKm) || radiusKm <= 0 || radiusKm > 20
                || (categoryId != null && categoryId < 1)
                || page < 1 || page > 20 || size < 1 || size > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "附近门店参数不合法");
        }
        String normalizedCity = city.trim();
        // 写入事务已提交但 Redis 尚未同步时，整次查询使用数据库真值。
        List<NearbyMerchant> all = changes.hasPending() ? null
                : geo.search(normalizedCity, categoryId, longitude, latitude, radiusKm, 500);
        int offset = (page - 1) * size;
        if (all == null) {
            List<NearbyMerchant> rows = mapper.nearbyFromDatabase(longitude, latitude,
                    radiusKm * 1000, normalizedCity, categoryId, size + 1, offset);
            boolean more = rows.size() > size;
            return new NearbyPage(more ? rows.subList(0, size) : rows, more, page, size);
        }
        // 不提供假装精确的 total；只读取本页及下一条以判断 hasMore。
        if (offset >= all.size()) { return new NearbyPage(List.of(), false, page, size); }
        int end = Math.min(all.size(), offset + size);
        boolean more = all.size() > end;
        return new NearbyPage(all.subList(offset, end), more, page, size);
    }

    public record NearbyPage(List<NearbyMerchant> items, boolean hasMore,
            int page, int size) {}
}
