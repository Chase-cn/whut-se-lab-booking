package com.whut.labbooking;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JWT 单元测试：签发-解析往返、篡改拒绝、错误密钥拒绝。
 * 覆盖 NFR-01 的"凭证有效性"部分。
 */
class JwtServiceTest {

    private static final String SECRET = "whut-lab-booking-dev-secret-key-change-me-2026-0123456789";
    private final JwtService jwt = new JwtService(SECRET, 480);

    private User user() {
        User u = new User();
        u.setId(42L);
        u.setRole("admin");
        u.setRealName("吴明洲");
        return u;
    }

    @Test
    @DisplayName("签发后能解析回同一 userId")
    void issueAndParse() {
        String token = jwt.issue(user());
        assertNotNull(token);
        assertTrue(token.split("\\.").length == 3);
        assertEquals(42L, jwt.parseUserId(token));
    }

    @Test
    @DisplayName("token 被篡改后解析失败，抛 401")
    void tamperedToken() {
        String token = jwt.issue(user());
        String tampered = token.substring(0, token.length() - 3) + "abc";
        BizException e = assertThrows(BizException.class, () -> jwt.parseUserId(tampered));
        assertEquals(401, e.getCode());
    }

    @Test
    @DisplayName("换密钥签发的 token 不被接受")
    void foreignKey() {
        JwtService other = new JwtService("another-secret-key-that-is-long-enough-1234567890", 60);
        String token = other.issue(user());
        assertThrows(BizException.class, () -> jwt.parseUserId(token));
    }

    @Test
    @DisplayName("空/乱码 token 抛 401 而不是 500")
    void garbageToken() {
        assertThrows(BizException.class, () -> jwt.parseUserId("not-a-jwt"));
        assertThrows(BizException.class, () -> jwt.parseUserId(""));
    }
}
