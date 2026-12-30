package io.github.kaltsitaiyou.citylink.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class SecurityJsonHandler
        implements AuthenticationEntryPoint, AccessDeniedHandler {

    // 未登录，或令牌无效：返回 401。
    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        writeError(response, 401, "请先登录");
    }

    // 已登录但权限不足：返回 403。
    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception) throws IOException {
        writeError(response, 403, "没有操作权限");
    }

    private void writeError(
            HttpServletResponse response,
            int status,
            String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");

        // 这里的 message 只来自上面两个固定字符串。
        response.getWriter().write(
                "{\"code\":" + status
                        + ",\"message\":\"" + message
                        + "\",\"data\":null}");
    }
}