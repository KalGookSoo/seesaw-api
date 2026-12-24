package kr.me.seesaw.api.article.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.role.RoleName;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class ArticleReadApiTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;

    private String categoryId;
    private String mineId;
    private String othersId;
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
        mineId = article(category, "user", "내 글", LocalDateTime.now().minusDays(1));
        othersId = article(category, "another-member", "다른 회원 글", LocalDateTime.now());
        categoryId = category.getId();

        ownerToken = token(owner, site);
        otherToken = token(other, site);
        outsiderToken = token(outsider, site2);
        managerToken = "Bearer " + tokens.generateTokenInfo(manager.getUsername(), manager.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, site.getId()).accessToken();
        em.flush(); em.clear();
    }

    @Test
    void 읽기_권한이_없으면_회원은_목록과_상세에서_본인_글만_본다() throws Exception {
        String list = "/api/articles?categoryId=" + categoryId;
        mvc.perform(get(list)).andExpect(status().isOk()).andExpect(jsonPath("$.content", empty())).andExpect(jsonPath("$.page.totalElements").value(0));
        mvc.perform(auth(get(list), ownerToken)).andExpect(jsonPath("$.content[*].id", contains(mineId))).andExpect(jsonPath("$.page.totalElements").value(1));
        mvc.perform(auth(get(list), otherToken)).andExpect(jsonPath("$.content[*].id", contains(othersId)));
        mvc.perform(auth(get(list), managerToken)).andExpect(jsonPath("$.page.totalElements").value(2));
        mvc.perform(auth(get(list + "&keyField=title&keyWord=글"), ownerToken)).andExpect(jsonPath("$.content[*].id", contains(mineId)));
        mvc.perform(auth(get("/api/articles/fixed?categoryId=" + categoryId), ownerToken)).andExpect(jsonPath("$[*].id", contains(mineId)));
        mvc.perform(auth(get("/api/articles/static-content?categoryId=" + categoryId), otherToken)).andExpect(jsonPath("$[*].id", contains(othersId)));

        mvc.perform(get("/api/articles/{id}", mineId)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/articles/{id}", mineId), otherToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/articles/{id}", mineId), ownerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryExposed").value(true))
                .andExpect(jsonPath("$.previousArticleId").doesNotExist());
        mvc.perform(auth(get("/api/articles/{id}", othersId), otherToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.previousArticleId").doesNotExist());
        mvc.perform(auth(get("/api/articles/{id}", othersId), managerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.previousArticleId").value(mineId));
    }

    @Test
    void 회원_읽기가_허용돼도_다른_사이트_회원과_비로그인은_볼_수_없다() throws Exception {
        Category category = em.find(Category.class, categoryId);
        em.persist(new CategoryAuthority(category, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ));
        em.flush(); em.clear();

        String list = "/api/articles?categoryId=" + categoryId;
        mvc.perform(auth(get(list), otherToken)).andExpect(jsonPath("$.page.totalElements").value(2));
        mvc.perform(auth(get(list), outsiderToken)).andExpect(jsonPath("$.content", empty()));
        mvc.perform(get(list)).andExpect(jsonPath("$.content", empty()));
        mvc.perform(auth(get("/api/articles/{id}", mineId), otherToken)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/articles/{id}", mineId), outsiderToken)).andExpect(status().isForbidden());
    }

    @Test
    void 불용_카테고리의_본인_글은_상세에서_불용_상태와_함께_조회된다() throws Exception {
        Category category = em.find(Category.class, categoryId);
        category.setExposed(false);
        em.flush(); em.clear();

        mvc.perform(auth(get("/api/articles/{id}", mineId), ownerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryExposed").value(false));
        mvc.perform(auth(get("/api/articles/{id}", mineId), otherToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/articles/{id}", mineId), managerToken)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/articles?categoryId=" + categoryId), ownerToken)).andExpect(jsonPath("$.content[*].id", contains(mineId)));
    }

    @Test
    void 목록과_고정_글에_승인된_좋아요만_글별로_붙는다() throws Exception {
        vote(mineId, "manager", true);
        vote(mineId, "another-member", true);
        vote(mineId, "site2-member", false);
        em.clear();

        String mineVotes = "[?(@.id=='" + mineId + "')].votes[*]";
        String othersVotes = "[?(@.id=='" + othersId + "')].votes[*]";
        mvc.perform(auth(get("/api/articles?categoryId=" + categoryId), managerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content" + mineVotes, hasSize(2)))
                .andExpect(jsonPath("$.content" + othersVotes, empty()));
        mvc.perform(auth(get("/api/articles/fixed?categoryId=" + categoryId), managerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$" + mineVotes, hasSize(2)))
                .andExpect(jsonPath("$" + othersVotes, empty()));
    }

    @Test
    void 목록_응답_본문에_감사_필드_IP를_넣지_않는다() throws Exception {
        vote(mineId, "manager", true);
        em.clear();

        mvc.perform(auth(get("/api/articles?categoryId=" + categoryId), managerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].createdBy", hasSize(2)))
                .andExpect(jsonPath("$..createdIp", empty()))
                .andExpect(jsonPath("$..lastModifiedIp", empty()));
    }

    private void vote(String referenceId, String author, boolean approved) {
        Vote vote = new Vote(); vote.setReferenceId(referenceId); vote.setApproved(approved); em.persist(vote); em.flush();
        em.createNativeQuery("update tb_vote set created_by = :author where id = :id")
                .setParameter("author", author).setParameter("id", vote.getId()).executeUpdate();
    }

    private User member(String username, Site site, Role role) {
        User user = new User(); user.setUsername(username); em.persist(user);
        RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        return user;
    }

    private String article(Category category, String author, String title, LocalDateTime createdDate) {
        Article article = new Article(); article.setCategory(category); article.setTitle(title); article.setContent("본문"); article.setExposed(true); article.setFixed(true); em.persist(article); em.flush();
        em.createNativeQuery("update tb_article set created_by = :author, created_date = :date where id = :id")
                .setParameter("author", author).setParameter("date", createdDate).setParameter("id", article.getId()).executeUpdate();
        return article.getId();
    }

    private String token(User user, Site site) {
        return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, site.getId()).accessToken();
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", token);
    }
}
