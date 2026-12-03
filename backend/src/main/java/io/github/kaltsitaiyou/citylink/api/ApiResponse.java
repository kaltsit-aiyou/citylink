package io.github.kaltsitaiyou.citylink.api;

// T 表示 data 的类型由使用它的接口决定，例如用户资料或登录结果。
public record ApiResponse<T>(int code, String message, T data) {

    // 创建成功响应；code 应与实际 HTTP 状态码一致。
    public static <T> ApiResponse<T> success(
            int code, String message, T data) {
        return new ApiResponse<>(code, message, data);
    }

    // 创建失败响应；失败时没有业务数据，所以 data 为 null。
    public static ApiResponse<Void> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}