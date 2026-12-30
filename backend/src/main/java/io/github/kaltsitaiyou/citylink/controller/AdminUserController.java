package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import io.github.kaltsitaiyou.citylink.service.AdminUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    // 只有管理员可以查看用户总数。
    @PreAuthorize("@accountAuthorization.isAdmin(authentication)")
    @GetMapping("/count")
    public ApiResponse<Long> countUsers() {
        return ApiResponse.success(
                200, "查询成功", adminUserService.countUsers());
    }

    // 只有管理员可以修改指定用户的角色。
    @PreAuthorize("@accountAuthorization.isAdmin(authentication)")
    @PutMapping("/{id}/role")
    public ApiResponse<Void> updateRole(
            @PathVariable long id,
            @Valid @RequestBody UpdateRoleRequest request) {
        adminUserService.updateRole(id, request.role());
        return ApiResponse.success(200, "角色更新成功", null);
    }

    public record UpdateRoleRequest(
            @NotBlank
            @Pattern(regexp = "USER|ADMIN")
            String role
    ) {}
}