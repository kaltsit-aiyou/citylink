package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.entity.Merchant;
import io.github.kaltsitaiyou.citylink.entity.MerchantCategory;
import io.github.kaltsitaiyou.citylink.service.MerchantService;
import io.github.kaltsitaiyou.citylink.service.MerchantNearbyService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MerchantController {

    private final MerchantService merchantService;
    private final MerchantNearbyService nearbyService;

    public MerchantController(MerchantService merchantService,
            MerchantNearbyService nearbyService) {
        this.merchantService = merchantService;
        this.nearbyService = nearbyService;
    }

    /**
     * GET /api/merchant-categories
     * 不需要请求参数，返回全部分类。
     */
    @GetMapping("/merchant-categories")
    public ApiResponse<List<MerchantCategory>> categories() {
        return ApiResponse.success(
                200, "查询成功", merchantService.categories());
    }

    /**
     * GET /api/merchants
     *
     * @RequestParam 从 URL 的 ?page=...&size=... 中取参数。
     * 没传 page、size 时分别使用 1、10；
     * categoryId、city 可以不传。
     */
    @GetMapping("/merchants")
    public ApiResponse<MerchantService.PageResult<Merchant>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city) {

        // Controller 接收 HTTP 参数，具体筛选和分页交给 Service。
        return ApiResponse.success(
                200, "查询成功",
                merchantService.list(page, size, categoryId, city));
    }

    /** 公开关键词搜索；与普通列表共用分页形状，但必须提供非空关键词。 */
    @GetMapping("/merchants/search")
    public ApiResponse<MerchantService.PageResult<Merchant>> search(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city) {
        return ApiResponse.success(200, "查询成功",
                merchantService.search(keyword, page, size, categoryId, city));
    }

    /** 经纬度来自请求者的位置；只展示本市公开门店并按距离升序排列。 */
    @GetMapping("/merchants/nearby")
    public ApiResponse<MerchantNearbyService.NearbyPage> nearby(
            @RequestParam String city, @RequestParam double longitude,
            @RequestParam double latitude,
            @RequestParam(defaultValue = "3") double radiusKm,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.success(200, "查询成功", nearbyService.nearby(
                city, longitude, latitude, radiusKm, categoryId, page, size));
    }

    /**
     * GET /api/merchants/1001
     * @PathVariable 把 URL 最后一段 1001 取出作为 id。
     */
    @GetMapping("/merchants/{id}")
    public ApiResponse<Merchant> detail(@PathVariable long id) {
        return ApiResponse.success(
                200, "查询成功", merchantService.detail(id));
    }
}
