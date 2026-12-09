package kr.me.seesaw.api.rolemapping.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.sign.AuthenticationService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class SiteLeaveTokenApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired AuthenticationService authenticationService;

    private Site site;
    private Site site2;
    private Role role;
    private User member;
    private String articleId;
    private String replyId;

    @BeforeEach
    void setUp() {
        site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        site2 = em.createQuery("select s from Site s where s.domainName='test2.local'", Site.class).getSingleResult();
        role = em.createQuery("select r from Role r where r.name='ROLE_USER'", Role.class).getSingleResult();
        member = new User(); member.setUsername("leaving-member"); em.persist(member);
        join(site); join(site2);
        Category category = new Category(); category.setSite(site); category.setName("자유"); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        Article article = new Article(); article.setCategory(category); article.setTitle("내 글"); article.setContent("본문"); article.setExposed(true); em.persist(article);
        Reply reply = new Reply(); reply.setArticle(article); reply.setContent("내 댓글"); reply.setExposed(true); em.persist(reply);
        em.flush();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id").setParameter("author", member.getUsername()).setParameter("id", article.getId()).executeUpdate();
        em.createNativeQuery("update tb_reply set created_by = :author where id = :id").setParameter("author", member.getUsername()).setParameter("id", reply.getId()).executeUpdate();
        articleId = article.getId();
        replyId = reply.getId();
        em.clear();
    }

    @Test
    void 사이트를_탈퇴하면_기존_액세스와_리프레시_토큰이_거부된다() throws Exception {
        var issued = webToken(site);
        mvc.perform(get("/api/me").header("Authorization", bearer(issued.accessToken()))).andExpect(status().isOk());

        mvc.perform(delete("/api/role-mappings/me").param("siteId", site.getId()).header("Authorization", bearer(issued.accessToken()))).andExpect(status().isNoContent());

        mvc.perform(get("/api/me").header("Authorization", bearer(issued.accessToken()))).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/articles/{id}", articleId).header("Authorization", bearer(issued.accessToken()))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + issued.refreshToken() + "\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void 탈퇴_후_재로그인으로_받은_새_토큰은_정상_동작한다() throws Exception {
        var before = webToken(site);
        mvc.perform(delete("/api/role-mappings/me").param("siteId", site.getId()).header("Authorization", bearer(before.accessToken()))).andExpect(status().isNoContent());

        em.flush(); // 탈퇴 요청의 삭제를 먼저 반영한다
        join(site); // 재로그인 시 자동 재가입(DefaultNaverAccessTokenService.assignUserRole)과 같은 상태
        em.flush(); em.clear();
        var after = webToken(site);

        mvc.perform(get("/api/me").header("Authorization", bearer(after.accessToken()))).andExpect(status().isOk());
        mvc.perform(post("/api/token/refresh").contentType("application/json").content("{\"refreshToken\":\"" + after.refreshToken() + "\"}")).andExpect(status().isOk());
        mvc.perform(delete("/api/articles/{id}", articleId).header("Authorization", bearer(after.accessToken()))).andExpect(status().isOk());
    }

    @Test
    void 다른_사이트_토큰으로는_본인_글과_댓글을_수정_삭제할_수_없다() throws Exception {
        String otherSite = bearer(webToken(site2).accessToken());
        String ownSite = bearer(webToken(site).accessToken());

        // 기존 SeesawApiControllerAdvice는 @PreAuthorize 거부(AuthorizationDeniedException)를 401로 응답한다.
        mvc.perform(delete("/api/replies/{id}", replyId).header("Authorization", otherSite)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/articles/{id}", articleId).header("Authorization", otherSite)).andExpect(status().isUnauthorized());

        mvc.perform(delete("/api/replies/{id}", replyId).header("Authorization", ownSite)).andExpect(status().isOk());
        mvc.perform(delete("/api/articles/{id}", articleId).header("Authorization", ownSite)).andExpect(status().isOk());
    }

    private void join(Site target) {
        User user = em.find(User.class, member.getId());
        RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(em.find(Site.class, target.getId())); mapping.setRole(em.find(Role.class, role.getId())); em.persist(mapping);
    }

    private kr.me.seesaw.api.security.dto.JsonWebToken webToken(Site target) {
        var issued = authenticationService.issueToken(member.getUsername(), target.getId());
        em.flush(); em.clear(); // 요청마다 영속성 컨텍스트가 분리되는 실제 환경과 맞춘다
        return issued;
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
