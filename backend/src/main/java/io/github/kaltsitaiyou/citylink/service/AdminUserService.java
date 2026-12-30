package io.github.kaltsitaiyou.citylink.service;

import io.github.kaltsitaiyou.citylink.mapper.RoleMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminUserService {

    private final RoleMapper roleMapper;

    public AdminUserService(RoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    public long countUsers() {
        return roleMapper.countUsers();
    }

    public void updateRole(long userId, String role) {
        // 业务层再次检查，避免其他调用方绕过控制器的参数校验。
        if (!"USER".equals(role) && !"ADMIN".equals(role)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "角色必须是 USER 或 ADMIN");
        }

        int changedRows = roleMapper.updateRole(userId, role);
        if (changedRows == 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "用户不存在");
        }
    }
}