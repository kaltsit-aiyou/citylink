package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // 查询当前登录用户的资料。
    @GetMapping("/me")
    public ApiResponse<UserService.UserProfile> me(
            @AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        return ApiResponse.success(
                200, "查询成功", userService.getProfile(id));
    }

    // 修改当前登录用户的昵称和头像。
    @PutMapping("/me")
    public ApiResponse<UserService.UserProfile> updateMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        long id = Long.parseLong(jwt.getSubject());

        UserService.UserProfile profile = userService.updateProfile(
                id, request.nickname(), request.avatarUrl());

        return ApiResponse.success(200, "保存成功", profile);
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 50) String nickname,
            @Size(max = 512) String avatarUrl
    ) {}
}