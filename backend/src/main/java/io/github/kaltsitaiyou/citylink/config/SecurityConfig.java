package io.github.kaltsitaiyou.citylink.config;

import io.github.kaltsitaiyou.citylink.security.SecurityJsonHandler;
import jakarta.servlet.DispatcherType;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

@EnableMethodSecurity
@Configuration
public class SecurityConfig {

    // 定义哪些请求可以访问，以及如何识别携带 JWT 的请求。
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityJsonHandler securityJsonHandler)
            throws Exception {
        http
                // 本阶段通过请求头传令牌，不使用浏览器 Cookie 会话。
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        // 允许 Spring Boot 生成原本的错误响应。
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // 页面和静态资源允许匿名读取；个人资料接口仍要求登录。
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**").permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/register",
                                "/api/auth/login"
                        ).permitAll()
                        // 评价列表可匿名阅读；发表、修改和删除仍需要 JWT。
                        .requestMatchers(HttpMethod.GET, "/api/merchants/*/reviews").permitAll()
                        // 门店发现属于公开内容：未登录用户也能读取分类、列表和详情。
                        // 这里只放行 GET；以后申请入驻、审核、修改门店不能因此匿名访问。
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/merchant-categories",
                                "/api/merchants",
                                "/api/merchants/search",
                                "/api/merchants/nearby",
                                "/api/merchants/*"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(securityJsonHandler)
                        .accessDeniedHandler(securityJsonHandler))
                .oauth2ResourceServer(oauth2 ->
                        oauth2.authenticationEntryPoint(securityJsonHandler)
                                .accessDeniedHandler(securityJsonHandler)
                                .jwt(Customizer.withDefaults()));

        return http.build();
    }

    // 读取并检查本机环境变量中的 JWT 密钥。
    @Bean
    SecretKey jwtKey(@Value("${citylink.jwt.secret}") String base64Secret) {
        byte[] bytes = Base64.getDecoder().decode(base64Secret);
        if (bytes.length < 32) {
            throw new IllegalArgumentException(
                    "CITYLINK_JWT_SECRET 至少需要 32 字节");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    // 登录成功时，用密钥签发令牌。
    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return NimbusJwtEncoder.withSecretKey(jwtKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    // 收到令牌时，验证签名、过期时间和签发者。
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(jwtKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(
                JwtValidators.createDefaultWithIssuer("citylink"));
        return decoder;
    }
}
