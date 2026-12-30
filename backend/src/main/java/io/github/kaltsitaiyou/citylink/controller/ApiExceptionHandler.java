package io.github.kaltsitaiyou.citylink.controller;

import io.github.kaltsitaiyou.citylink.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(ApiExceptionHandler.class);

    // 处理 @Valid 检查失败，例如用户名太短。
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> invalidArgument(
            MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error -> error.getField() + "：" + error.getDefaultMessage())
                .orElse("请求参数不合法");

        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, message));
    }

    // 处理无法解析的请求 JSON。
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> invalidJson() {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "请求内容格式不正确"));
    }

    // 缺少 city/坐标或参数无法转成数字时，明确返回 400 而不是服务器错误。
    @ExceptionHandler({MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalidQueryParameter(Exception exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "查询参数不合法"));
    }

    // 保留业务代码指定的状态，例如 404 或 409。
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> businessError(
            ResponseStatusException exception) {
        HttpStatusCode status = exception.getStatusCode();
        String message = exception.getReason() == null
                ? "请求失败"
                : exception.getReason();

        return ResponseEntity.status(status)
                .body(ApiResponse.error(status.value(), message));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> accessDenied(AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error(403, "没有操作权限"));
    }

    // 未预料的错误只给前端简短提示，详细信息记录在后端日志。
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpectedError(
            Exception exception) {
        // Spring MVC 已确定的客户端错误应保留原状态和 Allow 等响应头。
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            int code = error.getStatusCode().value();
            String message = switch (code) {
                case 404 -> "请求的资源不存在";
                case 405 -> "请求方法不支持";
                case 415 -> "请求内容类型不支持";
                default -> "请求不合法";
            };
            return ResponseEntity.status(code).headers(error.getHeaders())
                    .body(ApiResponse.error(code, message));
        }
        log.error("请求处理失败", exception);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(500, "服务器处理失败"));
    }
}
