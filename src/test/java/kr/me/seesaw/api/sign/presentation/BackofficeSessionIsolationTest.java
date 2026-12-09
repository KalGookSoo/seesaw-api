package kr.me.seesaw.api.sign.presentation;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.framework.web.filter.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test") @AutoConfigureMockMvc @Import(TestDataInitializerConfig.class) @SpringBootTest @Transactional
class BackofficeSessionIsolationTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtTokenProvider tokens;

    @Test void 허용되지_않은_출처와_누락된_요청_헤더를_거부한다() throws Exception {
        mvc.perform(post("/api/backoffice/sign-in").header("Origin", "https://seesaw-web-v2.vercel.app").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"x\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").contentType("application/json").content("{\"username\":\"user\",\"password\":\"x\"}")).andExpect(status().isBadRequest());
    }

    @Test void 패스워드_변경은_백오피스_쿠키만_만료한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        user.changePassword(encoder.encode("old-pass")); em.flush();
        var login = mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"old-pass\"}")).andExpect(status().isNoContent()).andReturn();
        Cookie access = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME);
        var changed = mvc.perform(post("/api/backoffice/password/change").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(access).contentType("application/json").content("{\"currentPassword\":\"old-pass\",\"newPassword\":\"new-pass\"}")).andExpect(status().isNoContent()).andReturn();
        assertThat(changed.getResponse().getHeaders("Set-Cookie")).hasSize(2).allMatch(value -> value.contains("Max-Age=0") && value.startsWith("SEESAW_BACKOFFICE_"));
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access)).andExpect(status().isUnauthorized());
    }

    @Test void 별도_쿠키와_전체_백오피스_종료가_웹을_유지한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        user.changePassword(encoder.encode("test-pass"));
        em.flush();
        var web = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(user));
        var login = mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"test-pass\"}")).andExpect(status().isNoContent()).andReturn();
        Cookie access = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME);
        Cookie refresh = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME);
        assertThat(access).isNotNull(); assertThat(refresh).isNotNull();
        Cookie webCookie = new Cookie(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE_NAME, web.accessToken());
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access, webCookie)).andExpect(status().isOk());
        var logout = mvc.perform(post("/api/backoffice/sign-out").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(refresh, webCookie)).andExpect(status().isNoContent()).andReturn();
        assertThat(logout.getResponse().getHeaders("Set-Cookie")).noneMatch(value -> value.startsWith(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE_NAME + "="));
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access, webCookie)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(refresh)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(webCookie)).andExpect(status().isOk());
        mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(new Cookie(JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME, web.refreshToken()))).andExpect(status().isUnauthorized());
    }
    @Test void 패스워드_만료_시_백오피스_인증과_갱신을_허용하고_변경을_권고한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        user.changePassword(encoder.encode("old-pass"));
        user.setCredentialsExpiredDate(java.time.LocalDateTime.now().minusDays(1));
        em.flush();
        var login = mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"old-pass\"}"))
                .andExpect(status().isNoContent()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Password-Change-Recommended", "true")).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Password-Expired", "true")).andReturn();
        Cookie access = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME);
        Cookie refresh = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME);
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access)).andExpect(status().isOk());
        mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(refresh)).andExpect(status().isNoContent());
        mvc.perform(post("/api/backoffice/password/change").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(access).contentType("application/json").content("{\"currentPassword\":\"old-pass\",\"newPassword\":\"new-pass\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(refresh)).andExpect(status().isUnauthorized());
    }

    @Test void 패스워드가_만료되어도_잘못된_패스워드와_잠긴_계정은_거부한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        user.changePassword(encoder.encode("old-pass")); user.setCredentialsExpiredDate(java.time.LocalDateTime.now().minusDays(1)); em.flush();
        mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"wrong\"}")).andExpect(status().isUnauthorized());
        user.setLockedDate(java.time.LocalDateTime.now().plusDays(1)); em.flush();
        mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"old-pass\"}")).andExpect(status().isUnauthorized());
    }

    @Test void 본인_만료일_연장은_현재_패스워드를_확인하고_백오피스_세션만_종료한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        user.changePassword(encoder.encode("old-pass")); user.setCredentialsExpiredDate(java.time.LocalDateTime.now().minusDays(1)); em.flush();
        var web = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(user));
        var login = mvc.perform(post("/api/backoffice/sign-in").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"username\":\"user\",\"password\":\"old-pass\"}")).andExpect(status().isNoContent()).andReturn();
        Cookie access = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME);
        Cookie refresh = login.getResponse().getCookie(JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME);
        String hash = user.getPassword();
        mvc.perform(post("/api/backoffice/password-expiration/extend").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(access).contentType("application/json").content("{\"currentPassword\":\"wrong\"}")).andExpect(status().isUnprocessableEntity());
        assertThat(user.getCredentialsExpiredDate()).isBefore(java.time.LocalDateTime.now());
        var result = mvc.perform(post("/api/backoffice/password-expiration/extend").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(access).contentType("application/json").content("{\"currentPassword\":\"old-pass\"}")).andExpect(status().isNoContent()).andReturn();
        assertThat(user.getPassword()).isEqualTo(hash);
        assertThat(user.getCredentialsExpiredDate()).isBetween(java.time.LocalDateTime.now().plusMonths(6).minusMinutes(1), java.time.LocalDateTime.now().plusMonths(6).plusMinutes(1));
        assertThat(result.getResponse().getHeaders("Set-Cookie")).hasSize(2).allMatch(value -> value.contains("Max-Age=0") && value.startsWith("SEESAW_BACKOFFICE_"));
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").cookie(access)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").cookie(refresh)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isOk());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + web.refreshToken() + "\"}")).andExpect(status().isOk());
    }

    @Test void 본인_연장은_웹토큰과_인증없는_요청을_거부한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        var web = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(user));
        mvc.perform(post("/api/backoffice/password-expiration/extend").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").contentType("application/json").content("{\"currentPassword\":\"x\"}")).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/backoffice/password-expiration/extend").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", "Bearer " + web.accessToken()).contentType("application/json").content("{\"currentPassword\":\"x\"}")).andExpect(status().is4xxClientError());
    }

    /** 웹 토큰은 회원인 사이트에만 유효하므로 시드 데이터의 실제 회원 사이트를 사용한다. */
    private String memberSite(User member) {
        return em.createQuery("select rm.site.id from RoleMapping rm where rm.user = :user", String.class).setParameter("user", member).setMaxResults(1).getSingleResult();
    }
}
