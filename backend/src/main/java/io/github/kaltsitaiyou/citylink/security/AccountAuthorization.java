package io.github.kaltsitaiyou.citylink.security;

import io.github.kaltsitaiyou.citylink.mapper.RoleMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component("accountAuthorization")
public class AccountAuthorization {

    private final RoleMapper roleMapper;

    public AccountAuthorization(RoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    public boolean isAdmin(Authentication authentication) {
        // 已通过 JWT 验证的请求，principal 才应是 Jwt。
        if (authentication == null
                || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }

        try {
            long userId = Long.parseLong(jwt.getSubject());
            return "ADMIN".equals(roleMapper.findRoleById(userId));
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}