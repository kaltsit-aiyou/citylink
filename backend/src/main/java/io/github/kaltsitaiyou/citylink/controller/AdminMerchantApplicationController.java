package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.entity.MerchantApplication;
import io.github.kaltsitaiyou.citylink.service.MerchantApplicationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 类上的权限规则作用于本控制器的方法。
 * 沿用已有 AccountAuthorization：按 JWT 用户 ID 查询数据库当前角色。
 */
@PreAuthorize("@accountAuthorization.isAdmin(authentication)")
@RestController
@RequestMapping("/api/admin/merchant-applications")
public class AdminMerchantApplicationController {

    private final MerchantApplicationService service;

    public AdminMerchantApplicationController(
            MerchantApplicationService service) {
        this.service = service;
    }

    // 管理员分页查看待审核申请。
    @GetMapping
    public ApiResponse<MerchantApplicationService.PageResult<MerchantApplication>>
    pending(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ApiResponse.success(
                200, "查询成功", service.pending(page, size));
    }

    /**
     * PUT /api/admin/merchant-applications/{id}/review
     * approved=true 表示通过；false 表示驳回。
     */
    @PutMapping("/{id}/review")
    public ApiResponse<MerchantApplication> review(
            @PathVariable long id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ReviewRequest request) {

        long reviewerId = Long.parseLong(jwt.getSubject());
        MerchantApplication result = service.review(
                id, reviewerId,
                request.approved(), request.note());

        return ApiResponse.success(200, "审核完成", result);
    }

    public record ReviewRequest(
            @NotNull Boolean approved,
            @Size(max = 500) String note
    ) {}
}