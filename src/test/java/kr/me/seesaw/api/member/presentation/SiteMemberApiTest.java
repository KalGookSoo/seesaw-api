package kr.me.seesaw.api.member.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test") @AutoConfigureMockMvc @Import(TestDataInitializerConfig.class) @SpringBootTest @Transactional
class SiteMemberApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired kr.me.seesaw.api.site.event.SiteCreateEventListener siteCreateListener;
    String site1, site2, managerToken, staffToken, userToken, adminToken, webToken;
    static final String ORIGIN = "http://localhost:5173";
    User user(String name) { return em.createQuery("select u from User u where u.username=:name", User.class).setParameter("name",name).getSingleResult(); }
    Role role(String name) { return em.createQuery("select r from Role r where r.name=:name", Role.class).setParameter("name",name).getSingleResult(); }
    String token(User user, List<String> roles) { return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), roles).accessToken(); }
    void map(User user, Site site, Role role) { RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping); }
    @BeforeEach void setup() {
        Site one = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        Site two = em.createQuery("select s from Site s where s.domainName='test2.local'", Site.class).getSingleResult();
        site1 = one.getId(); site2 = two.getId();
        User admin = user("admin"), manager = user("manager"), member = user("user");
        if (em.createQuery("select r from Role r where r.name='ROLE_STAFF'", Role.class).getResultList().isEmpty()) { Role r = new Role(); r.setName("ROLE_STAFF"); r.setAlias("스태프"); em.persist(r); em.flush(); }
        map(manager, one, role("ROLE_USER")); map(member, one, role("ROLE_STAFF"));
        em.persist(new SystemAdministrator(admin));
        for (User u : List.of(admin,manager,member)) em.persist(new BackofficeTokenState(u.getId()));
        em.flush();
        managerToken = token(manager,List.of("ROLE_MANAGER")); staffToken = token(member,List.of("ROLE_USER","ROLE_STAFF"));
        userToken = token(member,List.of("ROLE_USER")); adminToken = token(admin,List.of("ROLE_ADMIN"));
        webToken = "Bearer " + tokens.generateTokenInfo(manager.getUsername(), manager.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, site1).accessToken();
    }
    @Test void 매니저와_스태프는_사이트_가입회원만_중복없이_조회한다() throws Exception {
        for (String token : List.of(managerToken, staffToken, adminToken)) {
            mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",token).param("siteId",site1))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                    .andExpect(jsonPath("$.members[0].roles.length()").value(2))
                    .andExpect(jsonPath("$.members[0].password").doesNotExist()).andExpect(jsonPath("$.members[0].contactNumber").doesNotExist());
        }
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",staffToken).param("siteId",site1)).andExpect(status().isOk()).andExpect(jsonPath("$.canManageStaff").value(false));
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",managerToken).param("siteId",site1)).andExpect(status().isOk()).andExpect(jsonPath("$.canManageStaff").value(true));
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",managerToken).param("siteId",site1).param("keyword","user@test.local").param("size","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.members[0].email").value("user@test.local"));
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",adminToken).param("siteId",site2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test void 관리자_역할_관리_가능_여부는_전역_최고관리자만_참이다() throws Exception {
        mvc.perform(get("/api/backoffice/members").header("Origin", ORIGIN).header("Authorization", adminToken).param("siteId", site1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canManageManager").value(true));
        mvc.perform(get("/api/backoffice/members").header("Origin", ORIGIN).header("Authorization", managerToken).param("siteId", site1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canManageManager").value(false));
    }

    @Test void 백오피스_카테고리는_사이트별_관리자만_비노출_항목까지_계층으로_조회한다() throws Exception {
        Site site = em.find(Site.class, site1);
        Category parent = new Category();
        parent.setName("숨긴 그룹"); parent.setType(CategoryType.NONE); parent.setSite(site); parent.setSequence(0); parent.setExposed(false);
        em.persist(parent);
        Category child = new Category();
        child.setName("숨긴 게시판"); child.setType(CategoryType.BOARD); child.setSite(site); child.setParent(parent); child.setSequence(0); child.setExposed(false);
        em.persist(child); em.flush();
        String parentId = parent.getId();
        em.clear();

        for (String token : List.of(managerToken, adminToken)) {
            mvc.perform(get("/api/backoffice/sites/{siteId}/categories", site1).header("Origin", ORIGIN)
                            .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", token.substring(7))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.categories[?(@.id == '" + parentId + "')].children[0].name").value("숨긴 게시판"));
        }
        mvc.perform(get("/api/categories/by-site-id/{siteId}", site1).header("Origin", ORIGIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categories[?(@.id == '" + parentId + "')]").isEmpty());
        mvc.perform(get("/api/backoffice/sites/{siteId}/categories", site2).header("Origin", ORIGIN).header("Authorization", managerToken)).andExpect(status().is4xxClientError());
        for (String token : List.of(staffToken, userToken, webToken)) {
            mvc.perform(get("/api/backoffice/sites/{siteId}/categories", site1).header("Origin", ORIGIN).header("Authorization", token)).andExpect(status().is4xxClientError());
        }
        mvc.perform(get("/api/backoffice/sites/{siteId}/categories", site1).header("Origin", ORIGIN)).andExpect(status().is4xxClientError());
    }

    @Test void 카테고리_수정은_실제_사이트_관리자만_허용하고_부모와_사이트를_유지한다() throws Exception {
        Site one = em.find(Site.class, site1);
        Site two = em.find(Site.class, site2);
        Category parent = new Category(); parent.setName("그룹"); parent.setType(CategoryType.NONE); parent.setSite(one); parent.setSequence(0); em.persist(parent);
        Category child = new Category(); child.setName("기존"); child.setType(CategoryType.BOARD); child.setSite(one); child.setParent(parent); child.setSequence(0); em.persist(child);
        Category other = new Category(); other.setName("다른 사이트"); other.setType(CategoryType.BOARD); other.setSite(two); other.setSequence(0); em.persist(other);
        em.flush();
        String childId = child.getId(), parentId = parent.getId(), otherId = other.getId();
        em.clear();
        String json = "{\"name\":\"수정됨\",\"description\":\"설명\",\"type\":\"BOARD\",\"siteExposed\":true,\"siteExposedOrder\":2,\"exposed\":false,\"sequence\":3,\"siteId\":\"" + site2 + "\",\"parentId\":null}";
        for (String token : List.of(staffToken, userToken, webToken)) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site1, childId)
                    .header("Origin", ORIGIN).header("Authorization", token).contentType("application/json").content(json)).andExpect(status().is4xxClientError());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site1, otherId)
                .header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(json)).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site2, childId)
                .header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(json)).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site1, childId)
                .header("Origin", ORIGIN).cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", managerToken.substring(7))).contentType("application/json").content(json))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category.name").value("수정됨"))
                .andExpect(jsonPath("$.category.siteId").value(site1)).andExpect(jsonPath("$.category.parentId").value(parentId));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site1, childId)
                .header("Origin", ORIGIN).header("Authorization", adminToken).contentType("application/json").content(json.replace("수정됨", "최고관리자 수정")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category.name").value("최고관리자 수정"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}", site1, childId)
                .header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(json.replace("수정됨", "   "))).andExpect(status().is4xxClientError());
        em.flush(); em.clear();
        Category saved = em.find(Category.class, childId);
        org.assertj.core.api.Assertions.assertThat(saved.getSite().getId()).isEqualTo(site1);
        org.assertj.core.api.Assertions.assertThat(saved.getParent().getId()).isEqualTo(parentId);
    }

    @Test void 카테고리_생성은_해당_사이트_관리자만_허용하고_부모_사이트를_검증한다() throws Exception {
        Category parent = new Category(); parent.setName("상위"); parent.setType(CategoryType.NONE); parent.setSite(em.find(Site.class, site1)); parent.setSequence(0); em.persist(parent);
        Category other = new Category(); other.setName("다른 사이트"); other.setType(CategoryType.NONE); other.setSite(em.find(Site.class, site2)); other.setSequence(0); em.persist(other);
        em.flush(); String parentId = parent.getId(), otherId = other.getId(); em.clear();
        String json = "{\"name\":\"새 게시판\",\"type\":\"BOARD\",\"siteExposed\":false,\"siteExposedOrder\":0,\"exposed\":true,\"sequence\":0,\"parentId\":\"" + parentId + "\"}";
        for (String token : List.of(staffToken, userToken, webToken)) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/backoffice/sites/{site}/categories", site1).header("Origin", ORIGIN).header("Authorization", token).contentType("application/json").content(json)).andExpect(status().is4xxClientError());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/backoffice/sites/{site}/categories", site2).header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(json)).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/backoffice/sites/{site}/categories", site1).header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(json.replace(parentId, otherId))).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/backoffice/sites/{site}/categories", site1).header("Origin", ORIGIN).cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", managerToken.substring(7))).contentType("application/json").content(json))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category.name").value("새 게시판")).andExpect(jsonPath("$.category.siteId").value(site1));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/backoffice/sites/{site}/categories", site1).header("Origin", ORIGIN).header("Authorization", adminToken).contentType("application/json").content(json.replace("새 게시판", "관리자 생성")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category.name").value("관리자 생성"));
    }

    @Test void 카테고리_접근설정은_관리자만_사이트를_검증해_원자적으로_저장한다() throws Exception {
        Category category = new Category(); category.setName("권한 테스트"); category.setType(CategoryType.BOARD);
        category.setSite(em.find(Site.class, site1)); category.setSequence(0); em.persist(category); em.flush();
        String categoryId = category.getId(); em.clear();
        String path = "/api/backoffice/sites/" + site1 + "/categories/" + categoryId + "/access-settings";
        mvc.perform(get(path).header("Origin", ORIGIN).header("Authorization", managerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userRead").value(false)).andExpect(jsonPath("$.anonymousRead").value(false));
        String valid = "{\"userRead\":true,\"userCreate\":true,\"anonymousRead\":true}";
        for (String token : List.of(staffToken, userToken, webToken)) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path).header("Origin", ORIGIN).header("Authorization", token).contentType("application/json").content(valid)).andExpect(status().is4xxClientError());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/backoffice/sites/{site}/categories/{id}/access-settings", site2, categoryId)
                .header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(valid)).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path).header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(valid))
                .andExpect(status().isOk()).andExpect(jsonPath("$.anonymousRead").value(true));
        String invalid = "{\"userRead\":false,\"userCreate\":false,\"anonymousRead\":true}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path).header("Origin", ORIGIN).header("Authorization", managerToken).contentType("application/json").content(invalid)).andExpect(status().is4xxClientError());
        mvc.perform(get(path).header("Origin", ORIGIN).header("Authorization", adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userRead").value(true)).andExpect(jsonPath("$.userCreate").value(true)).andExpect(jsonPath("$.anonymousRead").value(true));
        String denied = "{\"userRead\":false,\"userCreate\":false,\"anonymousRead\":false}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path).header("Origin", ORIGIN).header("Authorization", adminToken).contentType("application/json").content(denied)).andExpect(status().isOk());
        mvc.perform(get(path).header("Origin", ORIGIN).header("Authorization", adminToken)).andExpect(jsonPath("$.userRead").value(false));
    }

    @Test void 전역_사이트_상세는_백오피스_최고관리자에게만_허용한다() throws Exception {
        var profile = new kr.me.seesaw.core.domain.attachment.Attachment();
        profile.setReferenceId(site1); profile.setPathName("/images"); profile.setName("profile.png"); profile.setOriginalName("profile.png"); profile.setMimeType("image/png"); em.persist(profile);
        var background = new kr.me.seesaw.core.domain.attachment.Attachment();
        background.setReferenceId(site1); background.setPathName("/backgroundImages"); background.setName("background.png"); background.setOriginalName("background.png"); background.setMimeType("image/png"); em.persist(background); em.flush();
        mvc.perform(get("/api/backoffice/sites/{id}/details", site1).header("Origin", ORIGIN)
                        .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", adminToken.substring(7))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(site1))
                .andExpect(jsonPath("$.profileImage.id").value(profile.getId()))
                .andExpect(jsonPath("$.backgroundImage.id").value(background.getId()));
        mvc.perform(get("/api/backoffice/sites").header("Origin", ORIGIN)
                        .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", adminToken.substring(7))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + site1 + "')].profileImage.id").value(profile.getId()));
        mvc.perform(get("/api/backoffice/sites/{id}/details", site1).header("Origin", ORIGIN)
                        .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", managerToken.substring(7))))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/sites/{id}/details", site1).header("Origin", ORIGIN)
                        .header("Authorization", webToken))
                .andExpect(status().is4xxClientError());
    }

    @Test void 백오피스_사이트_수정은_해당_사이트_관리자만_허용한다() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites/{id}", site1)
                        .param("name", "수정한 사이트").param("domainName", "test1.local")
                        .param("distributionCode", "분류").param("searchEngineExposed", "true").param("imageExposed", "false").header("Origin", ORIGIN)
                        .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", managerToken.substring(7))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("수정한 사이트"))
                .andExpect(jsonPath("$.distributionCode").value("분류"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites/{id}", site2)
                        .param("name", "수정한 사이트").param("domainName", "test2.local").param("searchEngineExposed", "false").param("imageExposed", "false").header("Origin", ORIGIN)
                        .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", managerToken.substring(7))))
                .andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites/{id}", site1)
                        .param("name", "수정한 사이트").param("domainName", "test1.local").param("searchEngineExposed", "false").param("imageExposed", "false").header("Origin", ORIGIN)
                        .header("Authorization", webToken)).andExpect(status().is4xxClientError());
    }

    @Test void 사이트_역할이_없는_백오피스_계정도_사이트를_생성하고_회원과_관리자가_된다() throws Exception {
        User member = new User(); member.setUsername("new-site-owner"); em.persist(member); em.flush();
        em.persist(new BackofficeTokenState(member.getId())); em.flush();
        String noRoles = token(member, List.of());
        var result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites")
                        .param("name", "새 사이트").param("domainName", "new-site.test").param("searchEngineExposed", "false").param("imageExposed", "false").param("address.value", "대전").param("address.zipcode", "12345")
                        .header("Origin", ORIGIN).cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_ACCESS_TOKEN", noRoles.substring(7))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("새 사이트")).andExpect(jsonPath("$.address.value").value("대전")).andExpect(jsonPath("$.address.zipcode").value("12345")).andReturn();
        String id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getResponse().getContentAsString()).get("id").asText();
        em.flush(); em.clear();
        var roles = em.createQuery("select m.role.name from RoleMapping m where m.user.id = :userId and m.site.id = :siteId", String.class)
                .setParameter("userId", member.getId()).setParameter("siteId", id).getResultList();
        org.assertj.core.api.Assertions.assertThat(roles).containsExactlyInAnyOrder("ROLE_USER", "ROLE_MANAGER");
        mvc.perform(get("/api/backoffice/sites").header("Origin", ORIGIN).header("Authorization", noRoles))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + id + "')]").exists());
        mvc.perform(get("/api/sites/{id}", id).header("Origin", ORIGIN).header("Authorization", noRoles)).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites")
                        .param("name", "중복 사이트").param("domainName", "new-site.test").param("searchEngineExposed", "false").param("imageExposed", "false")
                        .header("Origin", ORIGIN).header("Authorization", noRoles)).andExpect(status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites")
                        .param("name", "차단 사이트").param("domainName", "denied.test").param("searchEngineExposed", "false").param("imageExposed", "false")
                        .header("Origin", ORIGIN).header("Authorization", webToken)).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/backoffice/sites")
                        .param("name", "차단 사이트").param("domainName", "denied.test").param("searchEngineExposed", "false").param("imageExposed", "false")
                        .header("Origin", ORIGIN).cookie(new jakarta.servlet.http.Cookie("SEESAW_ACCESS_TOKEN", webToken.substring(7)))).andExpect(status().is4xxClientError());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/sites")
                        .param("name", "차단 사이트").param("domainName", "denied.test").param("searchEngineExposed", "false").param("imageExposed", "false")
                        .header("Origin", ORIGIN).header("Authorization", adminToken)).andExpect(status().is4xxClientError());
    }
    @Test void 다른_사이트와_일반회원_웹토큰_사이트누락을_거부한다() throws Exception {
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",managerToken).param("siteId",site2)).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",webToken).param("siteId",site1)).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",token(user("admin"), List.of("ROLE_USER"))).param("siteId",site1)).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",userToken).param("siteId",site2)).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/backoffice/members").header("Origin",ORIGIN).header("Authorization",adminToken)).andExpect(status().is4xxClientError());
    }
    @Test void 사이트_생성자는_USER와_MANAGER를_함께_부여받는다() {
        siteCreateListener.onSiteCreated(new kr.me.seesaw.api.site.SiteCreatedEvent(site2, "manager"));
        em.flush();
        var roleNames = em.createQuery("select m.role.name from RoleMapping m where m.site.id=:site and m.user.username='manager'", String.class).setParameter("site", site2).getResultList();
        org.assertj.core.api.Assertions.assertThat(roleNames).containsExactlyInAnyOrder("ROLE_USER", "ROLE_MANAGER");
    }

}
