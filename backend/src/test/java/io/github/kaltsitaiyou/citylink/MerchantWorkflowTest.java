package io.github.kaltsitaiyou.citylink;

import io.github.kaltsitaiyou.citylink.dto.MerchantReviewRequest;
import io.github.kaltsitaiyou.citylink.dto.MerchantWriteRequest;
import io.github.kaltsitaiyou.citylink.mapper.MerchantChangeMapper;
import io.github.kaltsitaiyou.citylink.service.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

/** 业务层回归。沿用 002 中的分类，测试结束回滚，提交后的 Redis 同步单独验收。 */
@SpringBootTest
@Transactional
class MerchantWorkflowTest {
    @Autowired UserService users;
    @Autowired MerchantApplicationService applications;
    @Autowired MerchantManagementService management;
    @Autowired MerchantService merchants;
    @Autowired MerchantReviewService reviews;
    @Autowired MerchantChangeMapper events;

    @Test
    void approvalOwnershipVisibilityAndRating() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long owner = users.register("owner_" + suffix, suffix).id();
        long other = users.register("other_" + suffix, suffix).id();
        long reviewer = users.register("admin_" + suffix, suffix).id();
        // 此处直接调用业务服务，管理员鉴权由 HTTP 层验收。
        String material = "https://example.org/license";
        var rejected = applications.apply(owner, "验收咖啡", suffix, material);
        applications.review(rejected.getId(), reviewer, false, "材料不完整");
        var second = applications.apply(owner, "验收咖啡", suffix, material);
        applications.review(second.getId(), reviewer, true, null);
        assertEquals(2, applications.mine(owner).size());
        var approved = applications.apply(other, "验收茶社", suffix + "b", material);
        applications.review(approved.getId(), reviewer, true, null);

        var form = new MerchantWriteRequest();
        form.setName(suffix);
        form.setCategoryId(1L);
        form.setCity("杭州");
        form.setAddress("验收街 1 号");
        form.setLongitude(new BigDecimal("120.150000"));
        form.setLatitude(new BigDecimal("30.250000"));
        form.setDescription("流程验收");
        long id = management.create(owner, form).getId();
        assertEquals(0, merchants.search(suffix, 1, 10, null, null).total());
        var denied = assertThrows(ResponseStatusException.class, () -> management.update(other, id, form));
        assertEquals(403, denied.getStatusCode().value());
        management.publish(owner, id);
        assertEquals(1, merchants.search(suffix, 1, 10, 1L, "杭州").total());
        reviews.create(id, other, new MerchantReviewRequest(5, "很好"));
        reviews.create(id, reviewer, new MerchantReviewRequest(2, "一般"));
        assertEquals(3.5, merchants.detail(id).getAverageRating().doubleValue());
        reviews.update(id, other, new MerchantReviewRequest(4, "还不错"));
        assertEquals(3, merchants.detail(id).getAverageRating().intValueExact());
        reviews.delete(id, reviewer);
        reviews.delete(id, other);
        assertEquals(0L, merchants.detail(id).getReviewCount());
        assertEquals(0, merchants.detail(id).getAverageRating().signum());

        form.setCity("南京");
        form.setCategoryId(2L);
        management.update(owner, id, form);
        assertEquals(0, merchants.search(suffix, 1, 10, 1L, "杭州").total());
        assertEquals(1, merchants.search(suffix, 1, 10, 2L, "南京").total());
        management.hide(owner, id);
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> merchants.detail(id)).getStatusCode().value());
        management.publish(owner, id);
        assertEquals(9, events.pendingFor(id));
    }
}
