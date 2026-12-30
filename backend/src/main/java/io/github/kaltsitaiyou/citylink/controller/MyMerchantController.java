package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.dto.MerchantWriteRequest;
import io.github.kaltsitaiyou.citylink.entity.ManagedMerchant;
import io.github.kaltsitaiyou.citylink.service.MerchantManagementService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/my/merchants")
public class MyMerchantController {

    private final MerchantManagementService service;

    public MyMerchantController(MerchantManagementService service) {
        this.service = service;
    }

    /**
     * POST /api/my/merchants
     * 创建门店草稿，成功时返回 HTTP 201。
     */
    @PostMapping
    public ResponseEntity<ApiResponse<ManagedMerchant>> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MerchantWriteRequest request) {

        long userId = Long.parseLong(jwt.getSubject());
        ManagedMerchant merchant = service.create(userId, request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        201, "门店草稿已创建", merchant));
    }

    // GET /api/my/merchants：查看自己名下的全部门店和状态。
    @GetMapping
    public ApiResponse<List<ManagedMerchant>> mine(
            @AuthenticationPrincipal Jwt jwt) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "查询成功", service.mine(userId));
    }

    // GET /api/my/merchants/{id}：查看自己的一家门店。
    @GetMapping("/{id}")
    public ApiResponse<ManagedMerchant> detail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "查询成功", service.detail(userId, id));
    }

    // PUT 是完整修改：请求体重新提供分类、名称、地址和经纬度等字段。
    @PutMapping("/{id}")
    public ApiResponse<ManagedMerchant> update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody MerchantWriteRequest request) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "门店资料已更新",
                service.update(userId, id, request));
    }

    // 发布后，原有匿名门店列表和详情接口才能查到它。
    @PutMapping("/{id}/publish")
    public ApiResponse<ManagedMerchant> publish(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "门店已发布",
                service.publish(userId, id));
    }

    // 下架后，匿名接口查不到它，商户自己的管理接口仍能查到。
    @PutMapping("/{id}/hide")
    public ApiResponse<ManagedMerchant> hide(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "门店已下架",
                service.hide(userId, id));
    }
}