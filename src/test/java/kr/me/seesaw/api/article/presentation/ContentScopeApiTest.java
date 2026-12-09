package kr.me.seesaw.api.article.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.vote.Vote;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 통합 검색·좋아요·활동 이력의 게시글 읽기 범위(#193) */
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest(properties = "kr.me.seesaw.content-access-policy-enabled=true")
@Transactional
class ContentScopeApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;

    private String siteId;
    private String categoryId;
    private String mineId;
    private String othersId;
    private String replyOnMineId;
    private String ownerToken;
    private String otherToken;
    private String outsiderToken;
    private String managerToken;

    @BeforeEach
    void setUp() {
        Site site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        Site site2 = em.createQuery("select s from Site s where s.domainName='test2.local'", Site.class).getSingleResult();
        Role role = em.createQuery("select r from Role r where r.name='ROLE_USER'", Role.class).getSingleResult();
        User owner = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        User manager = em.createQuery("select u from User u where u.username='manager'", User.class).getSingleResult();
        User other = member("another-member", site, role);
        User outsider = member("site2-member", site2, role);

        Category category = new Category(); category.setSite(site); category.setName("상담"); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        Article mine = article(category, "user", "범위검사 내 글");
        Article others = article(category, "another-member", "범위검사 다른 회원 글");
        replyOnMineId = reply(mine, "user");
        reply(others, "user");
        vote(mine.getId(), "user");
        vote(others.getId(), "user");
        siteId = site.getId();
        categoryId = category.getId();
        mineId = mine.getId();
        othersId = others.getId();

        ownerToken = token(owner.getUsername(), owner.getId(), "ROLE_USER", siteId);
        otherToken = token(other.getUsername(), other.getId(), "ROLE_USER", siteId);
        outsiderToken = token(outsider.getUsername(), outsider.getId(), "ROLE_USER", site2.getId());
        managerToken = token(manager.getUsername(), manager.getId(), "ROLE_MANAGER", siteId);
        em.flush(); em.clear();
    }

    @Test
    void 통합_검색은_읽을_수_있는_글만_결과와_건수에_포함한다() throws Exception {
        String search = "/api/search?keyword=범위검사&siteId=" + siteId;
        mvc.perform(get(search)).andExpect(status().isOk()).andExpect(jsonPath("$.articles", empty())).andExpect(jsonPath("$.meta.articleTotalCount").value(0));
        mvc.perform(auth(get(search), ownerToken)).andExpect(jsonPath("$.articles[*].id", contains(mineId))).andExpect(jsonPath("$.meta.articleTotalCount").value(1));
        mvc.perform(auth(get(search), otherToken)).andExpect(jsonPath("$.articles[*].id", contains(othersId)));
        mvc.perform(auth(get(search), outsiderToken)).andExpect(jsonPath("$.articles", empty()));
        mvc.perform(auth(get(search), managerToken)).andExpect(jsonPath("$.articles[*].id", containsInAnyOrder(mineId, othersId)));
    }

    @Test
    void 좋아요_조회와_변경은_원본_글_읽기_권한을_따른다() throws Exception {
        mvc.perform(get("/api/votes?referenceId=" + othersId)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/votes?referenceId=" + othersId), ownerToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/votes?referenceId=" + othersId), otherToken)).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(auth(put("/api/votes/{id}", othersId), ownerToken)).andExpect(status().isForbidden());
        mvc.perform(auth(put("/api/votes/{id}", mineId), ownerToken)).andExpect(status().isOk());
        mvc.perform(auth(put("/api/votes/{id}", replyOnMineId), ownerToken)).andExpect(status().isOk());
    }

    @Test
    void 활동_이력은_읽을_수_없는_글의_댓글과_좋아요를_제외하고_불용_카테고리의_본인_글은_포함한다() throws Exception {
        mvc.perform(auth(get("/api/me/activity/replies?siteId=" + siteId), ownerToken))
                .andExpect(jsonPath("$.content[*].id", contains(replyOnMineId))).andExpect(jsonPath("$.page.totalElements").value(1));
        mvc.perform(auth(get("/api/me/activity/likes?siteId=" + siteId), ownerToken))
                .andExpect(jsonPath("$.content[*].articleId", contains(mineId)));

        Category category = em.find(Category.class, categoryId);
        category.setExposed(false);
        em.flush(); em.clear();
        mvc.perform(auth(get("/api/me/activity/articles?siteId=" + siteId), ownerToken))
                .andExpect(jsonPath("$.content[*].id", contains(mineId)))
                .andExpect(jsonPath("$.content[0].categoryExposed").value(false));
    }

    private User member(String username, Site site, Role role) {
        User user = new User(); user.setUsername(username); em.persist(user);
        RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        return user;
    }

    private Article article(Category category, String author, String title) {
        Article article = new Article(); article.setCategory(category); article.setTitle(title); article.setContent("본문"); article.setExposed(true); em.persist(article); em.flush();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id").setParameter("author", author).setParameter("id", article.getId()).executeUpdate();
        return article;
    }

    private String reply(Article article, String author) {
        Reply reply = new Reply(); reply.setArticle(article); reply.setContent("댓글"); reply.setExposed(true); em.persist(reply); em.flush();
        em.createNativeQuery("update tb_reply set created_by = :author where id = :id").setParameter("author", author).setParameter("id", reply.getId()).executeUpdate();
        return reply.getId();
    }

    private void vote(String referenceId, String author) {
        Vote vote = new Vote(); vote.setReferenceId(referenceId); vote.setApproved(true); em.persist(vote); em.flush();
        em.createNativeQuery("update tb_vote set created_by = :author where id = :id").setParameter("author", author).setParameter("id", vote.getId()).executeUpdate();
    }

    private String token(String username, String userId, String role, String siteId) {
        return "Bearer " + tokens.generateTokenInfo(username, userId, List.of(role), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", token);
    }
}
