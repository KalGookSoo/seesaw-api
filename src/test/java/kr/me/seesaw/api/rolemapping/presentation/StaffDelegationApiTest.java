package kr.me.seesaw.api.rolemapping.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test") @AutoConfigureMockMvc @Import(TestDataInitializerConfig.class) @SpringBootTest @Transactional
class StaffDelegationApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    String site1, site2, userId;
    String manager, admin, userToken, web;
    static final String ORIGIN = "http://localhost:5173";

    @BeforeEach void setup() {
        site1 = em.createQuery("select s.id from Site s where s.domainName='test1.local'", String.class).getSingleResult();
        site2 = em.createQuery("select s.id from Site s where s.domainName='test2.local'", String.class).getSingleResult();
        User managerUser = user("manager"), adminUser = user("admin"), target = user("user");
        userId = target.getId();
        em.persist(new SystemAdministrator(adminUser));
        for (User u : List.of(managerUser, adminUser, target)) em.persist(new BackofficeTokenState(u.getId()));
        if (em.createQuery("select r from Role r where r.name='ROLE_STAFF'", Role.class).getResultList().isEmpty()) {
            Role staff = new Role(); staff.setName("ROLE_STAFF"); staff.setAlias("스태프"); em.persist(staff);
        }
        em.flush();
        manager = "Bearer " + tokens.generateTokenInfo(managerUser.getUsername(), managerUser.getId(), List.of("ROLE_MANAGER")).accessToken();
        admin = "Bearer " + tokens.generateTokenInfo(adminUser.getUsername(), adminUser.getId(), List.of("ROLE_ADMIN")).accessToken();
        userToken = "Bearer " + tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER")).accessToken();
        web = "Bearer " + tokens.generateTokenInfo(managerUser.getUsername(), managerUser.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, site1).accessToken();
    }
    User user(String name) { return em.createQuery("select u from User u where u.username=:name", User.class).setParameter("name", name).getSingleResult(); }
    String path(String site, String user) { return "/api/backoffice/sites/" + site + "/members/" + user + "/staff"; }
    String managerPath(String site, String user) { return "/api/backoffice/sites/" + site + "/members/" + user + "/manager"; }
    long count(String role) { return em.createQuery("select count(m) from RoleMapping m where m.user.id=:user and m.site.id=:site and m.role.name=:role", Long.class).setParameter("user", userId).setParameter("site", site1).setParameter("role", role).getSingleResult(); }

    @Test void 최고관리자만_관리자를_위임하고_회수하며_USER와_웹_세션은_유지한다() throws Exception {
        mvc.perform(put(managerPath(site1, userId)).header("Origin", ORIGIN).header("Authorization", manager)).andExpect(status().is4xxClientError());
        mvc.perform(put(managerPath(site1, userId)).header("Origin", ORIGIN).header("Authorization", web)).andExpect(status().is4xxClientError());
        mvc.perform(put(managerPath(site2, userId)).header("Origin", ORIGIN).header("Authorization", admin)).andExpect(status().isConflict());
        var target = user("user");
        var targetWeb = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, site1);
        mvc.perform(put(managerPath(site1, userId)).header("Origin", ORIGIN).header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(put(managerPath(site1, userId)).header("Origin", ORIGIN).header("Authorization", admin)).andExpect(status().isNoContent());
        em.flush(); assertThat(count("ROLE_MANAGER")).isEqualTo(1);
        mvc.perform(delete(managerPath(site1, userId)).header("Origin", ORIGIN).header("Authorization", admin)).andExpect(status().isNoContent());
        em.flush(); assertThat(count("ROLE_MANAGER")).isZero(); assertThat(count("ROLE_USER")).isEqualTo(1);
        mvc.perform(get("/api/backoffice/me").header("Origin", ORIGIN).header("Authorization", userToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + targetWeb.accessToken())).andExpect(status().isOk());
    }

    @Test void 마지막_관리자의_회수와_사이트_탈퇴를_막는다() throws Exception {
        String managerId = user("manager").getId();
        mvc.perform(delete(managerPath(site1, managerId)).header("Origin", ORIGIN).header("Authorization", admin)).andExpect(status().isConflict());
        mvc.perform(delete("/api/role-mappings/me").param("siteId", site1).header("Origin", ORIGIN).header("Authorization", manager)).andExpect(status().isConflict());
    }

    @Test void 매니저는_기존_회원에게_중복없이_부여하고_USER를_유지하며_회수한다() throws Exception {
        User target = user("user");
        var backoffice = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER", "ROLE_STAFF"));
        var webToken = tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, site1);
        for (int i=0;i<2;i++) mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",manager)).andExpect(status().isNoContent());
        em.flush(); assertThat(count("ROLE_STAFF")).isEqualTo(1); assertThat(count("ROLE_USER")).isEqualTo(1);
        mvc.perform(delete(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",manager)).andExpect(status().isNoContent());
        em.flush(); assertThat(count("ROLE_STAFF")).isZero(); assertThat(count("ROLE_USER")).isEqualTo(1);
        mvc.perform(get("/api/backoffice/me").header("Origin",ORIGIN).header("Authorization",userToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + backoffice.refreshToken() + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + webToken.accessToken())).andExpect(status().isOk());
        mvc.perform(delete(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",manager)).andExpect(status().isNoContent());
    }
    @Test void 대상_사이트_회원이_아니면_최고관리자도_부여할_수_없다() throws Exception {
        mvc.perform(put(path(site2,userId)).header("Origin",ORIGIN).header("Authorization",admin)).andExpect(status().isConflict());
    }
    @Test void 다른_사이트_일반회원_웹토큰은_위임할_수_없다() throws Exception {
        mvc.perform(put(path(site2,userId)).header("Origin",ORIGIN).header("Authorization",manager)).andExpect(status().is4xxClientError());
        mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",userToken)).andExpect(status().is4xxClientError());
        mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",web)).andExpect(status().is4xxClientError());
        mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN)).andExpect(status().is4xxClientError());
    }
    @Test void 최고관리자는_사이트_매핑없이_회원에게_부여할_수_있다() throws Exception {
        mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",admin)).andExpect(status().isNoContent());
        em.flush(); assertThat(count("ROLE_STAFF")).isEqualTo(1);
    }
    @Test void 스태프는_다른_회원에게_역할을_위임할_수_없다() throws Exception {
        mvc.perform(put(path(site1,userId)).header("Origin",ORIGIN).header("Authorization",manager)).andExpect(status().isNoContent());
        User target = user("user");
        String staffToken = "Bearer " + tokens.generateTokenInfo(target.getUsername(), target.getId(), List.of("ROLE_USER", "ROLE_STAFF")).accessToken();
        mvc.perform(put(path(site1,user("manager").getId())).header("Origin",ORIGIN).header("Authorization",staffToken)).andExpect(status().is4xxClientError());
        mvc.perform(delete(path(site1,user("manager").getId())).header("Origin",ORIGIN).header("Authorization",staffToken)).andExpect(status().is4xxClientError());
    }

    @Test void 엔터티_고유_인덱스는_동일한_사용자_사이트_역할의_중복을_막는다() {
        var role = em.createQuery("select r from Role r where r.name='ROLE_STAFF'", Role.class).getSingleResult();
        var site = em.find(kr.me.seesaw.core.domain.site.Site.class, site1);
        var target = user("user");
        var first = new kr.me.seesaw.core.domain.mapping.RoleMapping(); first.setUser(target); first.setSite(site); first.setRole(role);
        var second = new kr.me.seesaw.core.domain.mapping.RoleMapping(); second.setUser(target); second.setSite(site); second.setRole(role);
        em.persist(first); em.persist(second);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> em.flush()).isInstanceOf(jakarta.persistence.PersistenceException.class);
    }

}
