package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.cache.MerchantCache;
import io.github.kaltsitaiyou.citylink.entity.Merchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantCategory;
import io.github.kaltsitaiyou.citylink.mapper.MerchantMapper;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MerchantService {

    private final MerchantMapper merchantMapper;
    private final MerchantCache merchantCache;
    private final MerchantChangeService changes;

    // 构造方法注入：Spring 把 MyBatis 创建的 Mapper 对象交给 Service。
    public MerchantService(MerchantMapper merchantMapper, MerchantCache merchantCache,
            MerchantChangeService changes) {
        this.merchantMapper = merchantMapper;
        this.merchantCache = merchantCache;
        this.changes = changes;
    }

    public List<MerchantCategory> categories() {
        // 分类长期少变，缓存整个列表；缓存未命中时才查询 MySQL。
        return merchantCache.categories(merchantMapper::findCategories);
    }

    public PageResult<Merchant> list(
            int page, int size, Long categoryId, String city) {

        // 页码从 1 开始；限制单页大小，防止一次请求取出过多数据。
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "page 或 size 超出范围");
        }

        // 分类 ID 由数据库生成，0 和负数不是有效的门店分类 ID。
        if (categoryId != null && categoryId < 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "分类 ID 必须大于 0");
        }

        // 不填城市或只输入空格，都表示“不按城市筛选”。
        String normalizedCity =
                city == null || city.isBlank() ? null : city.trim();

        // total 用于告诉调用方筛选结果总共有多少条。
        long total =
                merchantMapper.countPublished(categoryId, normalizedCity);

        // 第 1 页跳过 0 条，第 2 页跳过 size 条，以此类推。
        int offset = (page - 1) * size;
        List<Merchant> items = merchantMapper.findPublishedPage(
                categoryId, normalizedCity, size, offset);

        return new PageResult<>(items, total, page, size);
    }

    public Merchant detail(long id) {
        // 只缓存公开可见的门店；查不到时短暂缓存空值，避免无效 ID 反复查询 MySQL。
        // Redis 故障期间若有待处理写入，只对相关门店临时直查 MySQL。
        Merchant merchant = changes.hasPendingFor(id)
                ? merchantMapper.findPublishedById(id)
                : merchantCache.detail(id, merchantMapper::findPublishedById);

        // Mapper 返回 null 代表查不到公开可见的这家门店。
        if (merchant == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "门店不存在");
        }
        return merchant;
    }

    public PageResult<Merchant> search(String keyword, int page, int size,
            Long categoryId, String city) {
        // INSTR 按普通文本匹配，用户输入 % 或 _ 不会变成 SQL 通配符。
        if (keyword == null || keyword.isBlank() || keyword.trim().length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "关键词长度必须为 1～50");
        }
        if (page < 1 || page > 10000 || size < 1 || size > 50
                || (categoryId != null && categoryId < 1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分页或分类参数不合法");
        }
        String normalizedCity = city == null || city.isBlank() ? null : city.trim();
        String word = keyword.trim();
        long total = merchantMapper.countSearch(word, categoryId, normalizedCity);
        List<Merchant> items = merchantMapper.search(word, categoryId, normalizedCity,
                size, (long) (page - 1) * size);
        return new PageResult<>(items, total, page, size);
    }

    /**
     * 分页响应：items 是本页数据，total 是全部匹配记录数。
     * record 自动提供构造方法和 JSON 可读取的字段访问方法。
     */
    public record PageResult<T>(
            List<T> items, long total, int page, int size) {}
}
