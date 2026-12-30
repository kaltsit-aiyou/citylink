package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.entity.MerchantApplication;
import io.github.kaltsitaiyou.citylink.service.MerchantApplicationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merchant-applications")
public class MerchantApplicationController {

    private final MerchantApplicationService service;

    public MerchantApplicationController(MerchantApplicationService service) {
        this.service = service;
    }

    /**
     * POST /api/merchant-applications
     * 申请人 ID 来自已验证的 JWT，不接受请求体自称某个用户 ID。
     */
    @PostMapping
    public ResponseEntity<ApiResponse<MerchantApplication>> apply(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ApplyRequest request) {

        long userId = Long.parseLong(jwt.getSubject());
        MerchantApplication application = service.apply(
                userId,
                request.businessName(),
                request.licenseNumber(),
                request.qualificationUrl());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        201, "入驻申请已提交", application));
    }

    /**
     * GET /api/merchant-applications/mine
     * 只按令牌中的用户 ID 查询自己的申请历史。
     */
    @GetMapping("/mine")
    public ApiResponse<List<MerchantApplication>> mine(
            @AuthenticationPrincipal Jwt jwt) {

        long userId = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "查询成功", service.mine(userId));
    }

    /**
     * @Valid 会根据这些约束检查请求体。
     * qualificationUrl 先存材料地址；本步不实现文件上传。
     */
    public record ApplyRequest(
            @NotBlank @Size(min = 2, max = 100)
            String businessName,

            @NotBlank @Size(min = 5, max = 64)
            String licenseNumber,

            @NotBlank @Size(max = 512)
            String qualificationUrl
    ) {}
}