package kr.me.seesaw.api.sign.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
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

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class PasswordChangeSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;

    @Test
    void 변경은_기존_백오피스_토큰만_무효화한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "user").getSingleResult();
        user.changePassword(encoder.encode("old-pass"));
        var state = new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId());
        em.persist(state);
        em.flush();
        var backoffice = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"));
        var web = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(user));
        String body = "{\"currentPassword\":\"old-pass\",\"newPassword\":\"new-pass\"}";

        mvc.perform(post("/api/password/change").contentType("application/json").content("{\"currentPassword\":\"wrong\",\"newPassword\":\"new-pass\"}").header("Authorization", "Bearer " + backoffice.accessToken())).andExpect(status().isUnauthorized());
        assertThat(state.getTokenVersion()).isZero();
        mvc.perform(post("/api/password/change").contentType("application/json").content(body).header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/password/change").contentType("application/json").content(body).header("Authorization", "Bearer " + backoffice.accessToken())).andExpect(status().isNoContent());
        em.flush();
        assertThat(encoder.matches("new-pass", user.getPassword())).isTrue();
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + backoffice.accessToken())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + backoffice.refreshToken() + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/sign-in").contentType("application/json").content("{\"username\":\"user\",\"password\":\"new-pass\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isOk());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + web.refreshToken() + "\"}")).andExpect(status().isOk());
    }

    /** 웹 토큰은 회원인 사이트에만 유효하므로 시드 데이터의 실제 회원 사이트를 사용한다. */
    private String memberSite(User member) {
        return em.createQuery("select rm.site.id from RoleMapping rm where rm.user = :user", String.class).setParameter("user", member).setMaxResults(1).getSingleResult();
    }
}
