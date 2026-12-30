package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    // 注册成功：HTTP 状态为 201，data 中放新用户资料。
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserService.UserProfile>> register(
            @Valid @RequestBody RegisterRequest request) {
        UserService.UserProfile profile = userService.register(
                request.username(), request.password());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "注册成功", profile));
    }

    // 登录成功：HTTP 状态为 200，data 中放令牌信息。
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {
        String token = userService.login(
                request.username(), request.password());

        LoginResponse result = new LoginResponse(token, "Bearer", 7200);
        return ApiResponse.success(200, "登录成功", result);
    }

    public record RegisterRequest(
            @NotBlank
            @Size(min = 3, max = 50)
            @Pattern(regexp = "[A-Za-z0-9_]+")
            String username,

            @NotBlank
            @Size(min = 8, max = 64)
            String password
    ) {}

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record LoginResponse(
            String accessToken,
            String tokenType,
            long expiresIn
    ) {}
}