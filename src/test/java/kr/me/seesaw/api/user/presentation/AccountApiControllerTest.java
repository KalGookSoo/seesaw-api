package kr.me.seesaw.api.user.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class AccountApiControllerTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper mapper;

    @Test void 연결_사이트는_최고관리자만_조회하며_없는_계정은_404이다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "manager").getSingleResult();
        mvc.perform(get("/api/backoffice/accounts/{id}/sites", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ROLE_ADMIN"))));
        mvc.perform(get("/api/backoffice/accounts/{id}/sites", "00000000-0000-4000-8000-000000000000").header("Origin", "http://localhost:5173").header("Authorization", admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/backoffice/accounts/{id}/sites", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", token("user", "ROLE_USER", false, true))).andExpect(status().is4xxClientError());
    }

    @Test void 계정별_사이트는_실제_매핑된_역할만_사이트별로_묶는다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        User target = em.createQuery("select u from User u where u.username = 'manager'", User.class).getSingleResult();
        var site = em.createQuery("select s from Site s where s.domainName = 'test2.local'", kr.me.seesaw.core.domain.site.Site.class).getSingleResult();
        var role = em.createQuery("select r from Role r where r.name = 'ROLE_USER'", kr.me.seesaw.core.domain.role.Role.class).getSingleResult();
        var mapping = new kr.me.seesaw.core.domain.mapping.RoleMapping();
        mapping.setUser(target); mapping.setSite(site); mapping.setRole(role); em.persist(mapping); em.flush();
        var result = mvc.perform(get("/api/backoffice/accounts/{id}/sites", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn();
        var entries = mapper.readTree(result.getResponse().getContentAsString());
        long count = 0;
        for (var entry : entries) {
            if (site.getId().equals(entry.get("id").asText())) {
                count++;
                assertThat(entry.get("roles").toString()).contains("ROLE_USER").doesNotContain("ROLE_ADMIN");
            }
        }
        assertThat(count).isEqualTo(1);
    }

    private String token(String username, String role, boolean admin, boolean web) {
        User user = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", username).getSingleResult();
        if (admin) em.persist(new SystemAdministrator(user));
        if (!web) em.persist(new BackofficeTokenState(user.getId()));
        em.flush();
        return "Bearer " + (web ? tokens.generateTokenInfo(username, user.getId(), List.of(role), JwtTokenProvider.Purpose.WEB, memberSite(user)) : tokens.generateTokenInfo(username, user.getId(), List.of(role))).accessToken();
    }

    @Test void 최고관리자만_계정목록을_검색하고_민감한_패스워드는_반환하지_않는다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", admin).param("field", "username").param("keyword", "manager").param("from", LocalDate.now().minusDays(1).toString()).param("to", LocalDate.now().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.accounts[0].username").value("manager"))
                .andExpect(jsonPath("$.accounts[0].password").doesNotExist());
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", admin).param("keyword", "no-such-account"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", admin).param("field", "email").param("keyword", "manager@test.local").param("size", "1").param("order", "id"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.accounts[0].username").value("manager"));
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", admin).param("field", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test void 비인증_일반관리자_웹토큰은_거부한다() throws Exception {
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173")).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", token("manager", "ROLE_MANAGER", false, false))).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", token("user", "ROLE_ADMIN", false, false))).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/accounts").header("Origin", "http://localhost:5173").header("Authorization", token("user", "ROLE_USER", false, true))).andExpect(status().is4xxClientError());
    }

    @Test void 최고관리자는_계정_상세를_조회하며_패스워드는_노출되지_않는다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "manager").getSingleResult();
        mvc.perform(get("/api/backoffice/accounts/{id}", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("manager"))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/backoffice/accounts/{id}", "00000000-0000-4000-8000-000000000000").header("Origin", "http://localhost:5173").header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    @Test void 계정_상세는_다른_역할과_웹_토큰을_거부한다() throws Exception {
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "admin").getSingleResult();
        mvc.perform(get("/api/backoffice/accounts/{id}", target.getId()).header("Origin", "http://localhost:5173")).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/accounts/{id}", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", token("manager", "ROLE_MANAGER", false, false))).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/accounts/{id}", target.getId()).header("Origin", "http://localhost:5173").header("Authorization", token("user", "ROLE_USER", false, true))).andExpect(status().is4xxClientError());
    }
    @Test void 임시_패스워드_발급은_백오피스_세션만_무효화한다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        String targetToken = token("manager", "ROLE_MANAGER", false, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "manager").getSingleResult();
        var web = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(target));
        var result = mvc.perform(post("/api/backoffice/accounts/{id}/temporary-password", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        String password = mapper.readTree(result.getResponse().getContentAsString()).get("password").asText();
        em.flush();
        assertThat(encoder.matches(password, target.getPassword())).isTrue();
        assertThat(new kr.me.seesaw.api.sign.application.BackofficePasswordService.IssuedPassword(password, target.getCredentialsExpiredDate()).toString()).doesNotContain(password);
        assertThat(target.getCredentialsExpiredDate()).isBetween(LocalDateTime.now().plusMonths(1).minusMinutes(1), LocalDateTime.now().plusMonths(1).plusMinutes(1));
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").header("Authorization", targetToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isOk());
    }

    @Test void 임시_패스워드_발급은_관리자와_웹토큰을_거부한다() throws Exception {
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "admin").getSingleResult();
        mvc.perform(post("/api/backoffice/accounts/{id}/temporary-password", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", token("manager", "ROLE_MANAGER", false, false))).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/backoffice/accounts/{id}/temporary-password", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", token("user", "ROLE_USER", false, true))).andExpect(status().is4xxClientError());
    }

    @Test void 세션_강제종료는_백오피스만_무효화하며_반복할_수_있다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        String targetToken = token("manager", "ROLE_MANAGER", false, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "manager").getSingleResult();
        var backoffice = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_MANAGER"));
        var web = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(target));
        for (int i = 0; i < 2; i++) mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").header("Authorization", targetToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + backoffice.refreshToken() + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isOk());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + web.refreshToken() + "\"}")).andExpect(status().isOk());
    }

    @Test void 세션_강제종료는_최고관리자만_허용하고_없는_계정은_404다() throws Exception {
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "admin").getSingleResult();
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice")).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", token("manager", "ROLE_MANAGER", false, false))).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", token("user", "ROLE_USER", false, true))).andExpect(status().is4xxClientError());
        String admin = token("admin", "ROLE_ADMIN", true, false);
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", "00000000-0000-4000-8000-000000000000").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isNotFound());
    }

    @Test void 세션_기록이_없어도_종료하고_자기_세션도_무효화한다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "user").getSingleResult();
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isNoContent());
        User self = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "admin").getSingleResult();
        mvc.perform(post("/api/backoffice/accounts/{id}/sessions/invalidate", self.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").header("Authorization", admin)).andExpect(status().isUnauthorized());
    }

    @Test void 만료된_패스워드_연장은_패스워드를_유지하고_백오피스_세션만_종료한다() throws Exception {
        String admin = token("admin", "ROLE_ADMIN", true, false);
        String targetToken = token("manager", "ROLE_MANAGER", false, false);
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "manager").getSingleResult();
        target.setPassword(encoder.encode("previous-password"));
        target.setCredentialsExpiredDate(LocalDateTime.now().minusDays(1));
        String passwordHash = target.getPassword();
        var backoffice = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_MANAGER"));
        var web = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, memberSite(target));
        mvc.perform(post("/api/backoffice/accounts/{id}/password-expiration/extend", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").exists());
        assertThat(target.getPassword()).isEqualTo(passwordHash);
        assertThat(target.getCredentialsExpiredDate()).isBetween(LocalDateTime.now().plusMonths(6).minusMinutes(1), LocalDateTime.now().plusMonths(6).plusMinutes(1));
        mvc.perform(get("/api/backoffice/me").header("Origin", "http://localhost:5173").header("Authorization", targetToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + backoffice.refreshToken() + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + web.accessToken())).andExpect(status().isOk());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + web.refreshToken() + "\"}")).andExpect(status().isOk());
    }

    @Test void 만료일_연장은_최고관리자만_가능하고_미설정_패스워드는_거부한다() throws Exception {
        User target = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", "user").getSingleResult();
        target.setPassword(null);
        String manager = token("manager", "ROLE_MANAGER", false, false);
        mvc.perform(post("/api/backoffice/accounts/{id}/password-expiration/extend", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", manager)).andExpect(status().is4xxClientError());
        String admin = token("admin", "ROLE_ADMIN", true, false);
        mvc.perform(post("/api/backoffice/accounts/{id}/password-expiration/extend", target.getId()).header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isConflict());
        mvc.perform(post("/api/backoffice/accounts/{id}/password-expiration/extend", "00000000-0000-4000-8000-000000000000").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice").header("Authorization", admin)).andExpect(status().isNotFound());
    }

    /** 웹 토큰은 회원인 사이트에만 유효하므로 시드 데이터의 실제 회원 사이트를 사용한다. */
    private String memberSite(User member) {
        return em.createQuery("select rm.site.id from RoleMapping rm where rm.user = :user", String.class).setParameter("user", member).setMaxResults(1).getSingleResult();
    }
}
