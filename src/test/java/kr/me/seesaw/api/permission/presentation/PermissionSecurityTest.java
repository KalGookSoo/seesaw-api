package kr.me.seesaw.api.permission.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.core.domain.user.User;
import java.util.List;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class PermissionSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;

    private String token(String username, String role) {
        User user = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", username).getSingleResult();
        em.persist(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId()));
        em.flush();
        return "Bearer " + tokens.generateTokenInfo(username, user.getId(), List.of(role)).accessToken();
    }

    private Category category(String name) {
        return em.createQuery("select c from Category c where c.name = :name", Category.class).setParameter("name", name).getSingleResult();
    }
    private String body() {
        String role = em.createQuery("select r from Role r where r.name = :name", Role.class).setParameter("name", "ROLE_USER").getSingleResult().getId();
        return "{\"targetId\":\"" + category("자유").getId() + "\",\"roleId\":\"" + role + "\",\"mask\":1}";
    }
    @Test void 비로그인_권한변경_거부() throws Exception {
        mvc.perform(post("/api/permissions").contentType("application/json").content(body())).andExpect(status().isUnauthorized());
    }
    @Test void 일반사용자_권한변경_거부() throws Exception {
        mvc.perform(post("/api/permissions").contentType("application/json").content(body()).header("Authorization", token("user", "ROLE_USER"))).andExpect(status().isUnauthorized());
    }
    @Test void 다른사이트_권한조회_거부() throws Exception {
        mvc.perform(get("/api/permissions").param("targetId",category("소개").getId()).header("Authorization", token("manager", "ROLE_MANAGER"))).andExpect(status().isUnauthorized());
    }
    @Test void 사이트관리자_권한변경_허용() throws Exception {
        mvc.perform(post("/api/permissions").contentType("application/json").content(body()).header("Authorization", token("manager", "ROLE_MANAGER"))).andExpect(status().isOk());
    }
    @Test void 권한_조회는_웹_토큰을_허용하고_저장은_백오피스_토큰만_허용한다() throws Exception {
        String web = webToken("manager", category("자유").getSite().getId());
        mvc.perform(get("/api/permissions").param("targetId", category("자유").getId()).header("Authorization", web)).andExpect(status().isOk());
        mvc.perform(post("/api/permissions").contentType("application/json").content(body()).header("Authorization", web)).andExpect(status().isUnauthorized());
    }
    private String webToken(String username, String siteId) {
        User user = em.createQuery("select u from User u where u.username = :name", User.class).setParameter("name", username).getSingleResult();
        return "Bearer " + tokens.generateTokenInfo(username, user.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
    }
}
