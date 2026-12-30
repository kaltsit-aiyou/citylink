package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.dto.MerchantReviewRequest;
import io.github.kaltsitaiyou.citylink.entity.MerchantReview;
import io.github.kaltsitaiyou.citylink.service.MerchantReviewService;
import io.github.kaltsitaiyou.citylink.service.MerchantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merchants/{id}/reviews")
public class MerchantReviewController {
    private final MerchantReviewService service;

    public MerchantReviewController(MerchantReviewService service) { this.service = service; }

    @GetMapping
    public ApiResponse<MerchantService.PageResult<MerchantReview>> list(@PathVariable long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.success(200, "查询成功", service.list(id, page, size));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MerchantReview>> create(@PathVariable long id,
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MerchantReviewRequest request) {
        MerchantReview review = service.create(id, Long.parseLong(jwt.getSubject()), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "评价成功", review));
    }

    @PutMapping("/mine")
    public ApiResponse<MerchantReview> update(@PathVariable long id,
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MerchantReviewRequest request) {
        return ApiResponse.success(200, "评价已修改",
                service.update(id, Long.parseLong(jwt.getSubject()), request));
    }

    @DeleteMapping("/mine")
    public ApiResponse<Void> delete(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(id, Long.parseLong(jwt.getSubject()));
        return ApiResponse.success(200, "评价已删除", null);
    }
}
