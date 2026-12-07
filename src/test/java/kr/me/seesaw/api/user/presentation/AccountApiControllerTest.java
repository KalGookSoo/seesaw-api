package kr.me.seesaw.api.user.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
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

    private String token(String username, String role, boolean admin, boolean web) {
        User user = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", username).getSingleResult();
        if (admin) em.persist(new SystemAdministrator(user));
        if (!web) em.persist(new BackofficeTokenState(user.getId()));
        em.flush();
        return "Bearer " + (web ? tokens.generateTokenInfo(username, user.getId(), List.of(role), JwtTokenProvider.Purpose.WEB, "site") : tokens.generateTokenInfo(username, user.getId(), List.of(role))).accessToken();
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
}
