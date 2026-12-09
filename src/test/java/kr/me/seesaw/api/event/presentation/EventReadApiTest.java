package kr.me.seesaw.api.event.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.event.VEvent;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.role.RoleName;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 일정 목록·상세·구독 피드의 읽기 범위(#194) */
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
// tb_event의 count·interval 컬럼이 H2 예약어라 이 테스트에서만 예약어 처리를 해제한다.
@SpringBootTest(properties = {"kr.me.seesaw.content-access-policy-enabled=true",
        "spring.datasource.url=jdbc:h2:mem:eventdb;MODE=PostgreSQL;NON_KEYWORDS=COUNT,INTERVAL"})
@Transactional
class EventReadApiTest {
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

        Category category = new Category(); category.setSite(site); category.setName("일정"); category.setType(CategoryType.SCHEDULE); category.setSequence(0); category.setExposed(true); em.persist(category);
        mineId = event(category, "user", "내 일정");
        othersId = event(category, "another-member", "다른 회원 일정");
        categoryId = category.getId();

        ownerToken = token(owner.getUsername(), owner.getId(), "ROLE_USER", site.getId());
        otherToken = token(other.getUsername(), other.getId(), "ROLE_USER", site.getId());
        outsiderToken = token(outsider.getUsername(), outsider.getId(), "ROLE_USER", site2.getId());
        managerToken = token(manager.getUsername(), manager.getId(), "ROLE_MANAGER", site.getId());
        em.flush(); em.clear();
    }

    @Test
    void 읽기_권한이_없으면_일정_목록과_상세에서_본인_일정만_본다() throws Exception {
        String list = "/api/events?categoryId=" + categoryId;
        mvc.perform(get(list)).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        mvc.perform(auth(get(list), ownerToken)).andExpect(jsonPath("$[*].id", containsInAnyOrder(mineId)));
        mvc.perform(auth(get(list), managerToken)).andExpect(jsonPath("$[*].id", containsInAnyOrder(mineId, othersId)));

        mvc.perform(get("/api/events/{id}", mineId)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/events/{id}", mineId), otherToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/events/{id}", mineId), ownerToken)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/events/{id}", othersId), managerToken)).andExpect(status().isOk());
        mvc.perform(get("/api/replies?articleId=" + mineId).header("Authorization", otherToken)).andExpect(status().isForbidden());
    }

    @Test
    void 회원_읽기만_허용되면_다른_사이트_회원과_구독_피드에는_보이지_않는다() throws Exception {
        authority(RoleName.ROLE_USER);
        String list = "/api/events?categoryId=" + categoryId;
        mvc.perform(auth(get(list), otherToken)).andExpect(jsonPath("$[*].id", containsInAnyOrder(mineId, othersId)));
        mvc.perform(auth(get(list), outsiderToken)).andExpect(jsonPath("$", empty()));
        mvc.perform(auth(get("/api/events/{id}", mineId), outsiderToken)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/calendars/categories/{id}/events.ics", categoryId), ownerToken))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("회원 일정")))).andExpect(content().string(not(containsString("내 일정"))));
    }

    @Test
    void 비로그인_읽기가_허용되면_구독_피드에_일정이_포함된다() throws Exception {
        authority(RoleName.ROLE_USER);
        authority(RoleName.ROLE_ANONYMOUS);
        mvc.perform(get("/api/calendars/categories/{id}/events.ics", categoryId))
                .andExpect(status().isOk()).andExpect(content().string(containsString("다른 회원 일정")));
        mvc.perform(get("/api/events/{id}", othersId)).andExpect(status().isOk());
    }

    private void authority(RoleName role) {
        em.persist(new CategoryAuthority(em.find(Category.class, categoryId), role, CategoryAuthorityName.ARTICLE_READ));
        em.flush(); em.clear();
    }

    private User member(String username, Site site, Role role) {
        User user = new User(); user.setUsername(username); em.persist(user);
        RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        return user;
    }

    private String event(Category category, String author, String title) {
        Article article = new Article(); article.setCategory(category); article.setTitle(title); article.setContent("본문"); article.setExposed(true); em.persist(article);
        VEvent event = new VEvent(); event.setArticle(article); event.setSummary(title); event.setDtStart(LocalDateTime.now()); event.setDtEnd(LocalDateTime.now().plusHours(1)); event.setDtStamp(java.time.Instant.now()); em.persist(event); em.flush();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id").setParameter("author", author).setParameter("id", article.getId()).executeUpdate();
        return article.getId();
    }

    private String token(String username, String userId, String role, String siteId) {
        return "Bearer " + tokens.generateTokenInfo(username, userId, List.of(role), JwtTokenProvider.Purpose.WEB, siteId).accessToken();
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", token);
    }
}
