package com.sisco_e.escola.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuthCookieServiceTest {

    private final AuthCookieService service = new AuthCookieService(
            true,
            "Strict",
            "example.org",
            "/api",
            "/api/auth"
    );

    @Test
    void writeCookieUsesSeparateMaxAgeAndCookieSettings() {
        ResponseCookie accessCookie = service.writeAccessCookie("access", Duration.ofSeconds(30));
        ResponseCookie refreshCookie = service.writeRefreshCookie("refresh", Duration.ofMillis(1_501));

        assertThat(accessCookie.getMaxAge()).isEqualTo(Duration.ofSeconds(30));
        assertThat(refreshCookie.getMaxAge()).isEqualTo(Duration.ofSeconds(2));
        assertThat(accessCookie.toString())
                .contains("access_token=access", "Path=/api", "Domain=example.org", "SameSite=Strict", "HttpOnly", "Secure");
        assertThat(refreshCookie.toString())
                .contains("refresh_token=refresh", "Path=/api/auth", "SameSite=Strict", "HttpOnly", "Secure");
    }

    @Test
    void readReturnsRequestedCookieValue() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie(AuthCookieService.ACCESS_COOKIE, "access-value"),
                new Cookie(AuthCookieService.REFRESH_COOKIE, "refresh-value")
        );

        assertThat(service.read(request, AuthCookieService.REFRESH_COOKIE)).isEqualTo("refresh-value");
        assertThat(service.read(new MockHttpServletRequest(), AuthCookieService.ACCESS_COOKIE)).isNull();
    }

    @Test
    void clearCookiesExpiresBothWithTheirOriginalPaths() {
        List<ResponseCookie> cookies = service.clearCookies();

        assertThat(cookies).hasSize(2);
        assertThat(cookies.get(0).getMaxAge()).isZero();
        assertThat(cookies.get(0).toString()).contains("access_token=", "Path=/api");
        assertThat(cookies.get(1).getMaxAge()).isZero();
        assertThat(cookies.get(1).toString()).contains("refresh_token=", "Path=/api/auth");
    }
}
