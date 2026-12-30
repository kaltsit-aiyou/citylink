package io.github.kaltsitaiyou.citylink;

import io.github.kaltsitaiyou.citylink.mapper.RoleMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 经过真实安全过滤器和 MyBatis，每个用例结束后回滚测试账户。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountApiTest {
    @Autowired MockMvc mvc;
    @Autowired RoleMapper roles;
    @Autowired JsonMapper json;

    private JsonNode expect(MockHttpServletRequestBuilder request, int status) throws Exception {
        var response = mvc.perform(request).andReturn().getResponse();
        assertEquals(status, response.getStatus());
        var body = json.readTree(response.getContentAsByteArray());
        assertEquals(status, body.path("code").asInt());
        assertFalse(body.path("message").asString().isBlank());
        assertTrue(body.has("data"));
        if (status >= 400) assertTrue(body.get("data").isNull());
        return body.get("data");
    }

    @Test
    void authenticationAndMvcErrorsUseSameEnvelope() throws Exception {
        expect(get("/api/users/me"), 401);
        expect(get("/api/users/me").header("Authorization", "Bearer invalid"), 401);
        expect(post("/api/auth/register").contentType("application/json").content("{"), 400);
        expect(post("/api/auth/login").contentType("text/plain").content("bad"), 415);
        expect(get("/api/merchants").param("page", "abc"), 400);
    }

    @Test
    void roleChangesTakeEffectOnExistingToken() throws Exception {
        String user = "test_" + UUID.randomUUID().toString().replace("-", "");
        String credentials = json.writeValueAsString(java.util.Map.of("username", user, "password", "城".repeat(25)));
        var profile = expect(post("/api/auth/register").contentType("application/json").content(credentials), 201);
        assertFalse(profile.has("password"));
        expect(post("/api/auth/register").contentType("application/json").content(credentials), 409);
        var login = expect(post("/api/auth/login").contentType("application/json").content(credentials), 200);
        String auth = "Bearer " + login.get("accessToken").asString();
        long id = profile.get("id").asLong();
        String count = "/api/admin/users/count";
        expect(get(count).header("Authorization", auth), 403);
        expect(put("/api/admin/users/{id}/role", id).header("Authorization", auth)
                .contentType("application/json").content("{\"role\":\"ADMIN\"}"), 403);
        // 同一测试事务中通过 Mapper 更新，保证 MyBatis 一级缓存也同步失效。
        assertEquals(1, roles.updateRole(id, "ADMIN"));
        expect(get(count).header("Authorization", auth), 200);
        expect(put("/api/admin/users/{id}/role", id).header("Authorization", auth)
                .contentType("application/json").content("{\"role\":\"USER\"}"), 200);
        expect(get(count).header("Authorization", auth), 403);
        expect(post("/api/users/me").header("Authorization", auth), 405);
        expect(get("/api/unknown").header("Authorization", auth), 404);
        expect(post("/api/merchants/1001/reviews").header("Authorization", auth)
                .contentType("application/json").content("{\"rating\":4.7,\"content\":\"测试\"}"), 400);
    }
}
