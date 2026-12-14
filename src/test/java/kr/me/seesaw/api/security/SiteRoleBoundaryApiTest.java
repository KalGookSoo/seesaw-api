package kr.me.seesaw.api.security;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.event.VEvent;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 콘텐츠 접근 정책을 켠 상태에서 실제 JWT 인증으로 두 사이트 × 역할의 백오피스 경계를 검증한다(#177).
 */
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:boundarydb;MODE=PostgreSQL;NON_KEYWORDS=COUNT,INTERVAL"})
@Transactional
class SiteRoleBoundaryApiTest {
    static final String ORIGIN = "http://localhost:5173";

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;

    private final Map<String, Site> sites = new HashMap<>();
    private final Map<String, String> authorizations = new HashMap<>();
    private final Map<String, User> users = new HashMap<>();

    @BeforeEach
    void setUp() {
        Site a = site("test1.local"), b = site("test2.local");
        sites.put("A", a); sites.put("B", b);
        Role user = role("ROLE_USER"), manager = role("ROLE_MANAGER"), staff = role("ROLE_STAFF");

        User admin = account("boundary-admin");
        em.persist(new SystemAdministrator(admin));
        map(account("boundary-manager"), a, user, manager);
        map(account("boundary-staff"), a, user, staff);
        map(account("boundary-user"), a, user);
        account("boundary-none");
        User multi = account("boundary-multi");
        map(multi, a, user, staff);
        map(multi, b, user, manager);
        em.flush();

        authorizations.put("ADMIN", backoffice("boundary-admin", "ROLE_ADMIN"));
        authorizations.put("MANAGER", backoffice("boundary-manager", "ROLE_USER", "ROLE_MANAGER"));
        authorizations.put("STAFF", backoffice("boundary-staff", "ROLE_USER", "ROLE_STAFF"));
        authorizations.put("USER", backoffice("boundary-user", "ROLE_USER"));
        authorizations.put("NONE", backoffice("boundary-none"));
        authorizations.put("MULTI", backoffice("boundary-multi", "ROLE_USER", "ROLE_STAFF", "ROLE_MANAGER"));
        // 웹 토큰은 사이트 A의 MANAGER라도 백오피스 작업에 쓸 수 없다
        authorizations.put("MANAGER_WEB", web("boundary-manager", a, "ROLE_USER", "ROLE_MANAGER"));
        em.flush(); em.clear();
    }

    @ParameterizedTest(name = "{0} @ 사이트 {1}: 회원 조회={2}, 카테고리 관리={3}, 사이트 수정={4}")
    @CsvSource({
            "ADMIN,       A, true,  true,  true",
            "ADMIN,       B, true,  true,  true",
            "MANAGER,     A, true,  true,  true",
            "MANAGER,     B, false, false, false",
            "STAFF,       A, true,  false, false",
            "STAFF,       B, false, false, false",
            "USER,        A, false, false, false",
            "USER,        B, false, false, false",
            "NONE,        A, false, false, false",
            "NONE,        B, false, false, false",
            "ANONYMOUS,   A, false, false, false",
            "ANONYMOUS,   B, false, false, false",
            "MULTI,       A, true,  false, false",
            "MULTI,       B, true,  true,  true",
            "MANAGER_WEB, A, false, false, false",
            "MANAGER_WEB, B, false, false, false"
    })
    void 역할과_사이트별_백오피스_경계를_따른다(String actor, String siteKey, boolean members, boolean categories, boolean siteUpdate) throws Exception {
        Site site = sites.get(siteKey);
        assertThat(allowed(actor, get("/api/backoffice/members").param("siteId", site.getId()))).as("회원 조회").isEqualTo(members);
        assertThat(allowed(actor, get("/api/backoffice/sites/{siteId}/categories", site.getId()))).as("카테고리 관리").isEqualTo(categories);
        assertThat(allowed(actor, multipart("/api/backoffice/sites/{id}", site.getId())
                .param("name", site.getName()).param("domainName", site.getDomainName())
                .param("searchEngineExposed", "false").param("imageExposed", "false"))).as("사이트 수정").isEqualTo(siteUpdate);
    }

    @Test
    void 다른_회원_글_삭제는_해당_사이트_관리자만_웹_토큰_사이트에서_허용한다() throws Exception {
        Site a = sites.get("A"), b = sites.get("B");
        Category category = new Category(); category.setSite(em.find(Site.class, a.getId())); category.setName("경계"); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        String first = article(category), second = article(category);
        em.flush(); em.clear();

        assertThat(allowedWith(web("boundary-user", a, "ROLE_USER"), delete("/api/articles/{id}", first))).as("USER").isFalse();
        assertThat(allowedWith(web("boundary-multi", b, "ROLE_USER", "ROLE_MANAGER"), delete("/api/articles/{id}", first))).as("다른 사이트 MANAGER").isFalse();
        assertThat(allowedWith(web("boundary-manager", b, "ROLE_USER", "ROLE_MANAGER"), delete("/api/articles/{id}", first))).as("다른 사이트로 발급된 웹 토큰").isFalse();
        assertThat(allowedWith(web("boundary-manager", a, "ROLE_USER", "ROLE_MANAGER"), delete("/api/articles/{id}", first))).as("MANAGER").isTrue();
        assertThat(allowedWith(authorizations.get("ADMIN"), delete("/api/articles/{id}", second))).as("ADMIN").isTrue();
    }

    @Test
    void STAFF는_소속_사이트의_다른_회원_글을_삭제하고_사이트_안에서만_이동한다() throws Exception {
        Site a = sites.get("A"), b = sites.get("B");
        Category source = category(a, "출발"), target = category(a, "대상"), outside = category(b, "다른 사이트");
        String first = article(source), second = article(source);
        em.flush(); em.clear();
        String staffWeb = web("boundary-staff", a, "ROLE_USER", "ROLE_STAFF");

        assertThat(allowedWith(web("boundary-multi", b, "ROLE_USER", "ROLE_MANAGER"), delete("/api/articles/{id}", first))).as("B 토큰의 A STAFF·B MANAGER").isFalse();
        assertThat(allowedWith(staffWeb, put("/api/articles/{id}/move", first).param("categoryId", outside.getId()))).as("다른 사이트 카테고리로 이동").isFalse();
        assertThat(allowedWith(web("boundary-manager", a, "ROLE_USER", "ROLE_MANAGER"), put("/api/articles/{id}/move", first).param("categoryId", outside.getId()))).as("MANAGER도 다른 사이트로 이동 불가").isFalse();
        assertThat(allowedWith(staffWeb, put("/api/articles/{id}/move", first).param("categoryId", target.getId()))).as("사이트 안 이동").isTrue();
        assertThat(allowedWith(staffWeb, delete("/api/articles/{id}", second))).as("STAFF 삭제").isTrue();
        assertThat(allowedWith(authorizations.get("STAFF"), get("/api/backoffice/sites/{siteId}/categories", a.getId()))).as("STAFF 카테고리 관리").isFalse();
    }

    @Test
    void 기존_사이트와_카테고리_관리_API는_웹_토큰을_거부하고_백오피스_토큰만_허용한다() throws Exception {
        Site a = sites.get("A");
        Category category = category(a, "관리 대상");
        em.flush(); em.clear();
        String managerWeb = authorizations.get("MANAGER_WEB"), manager = authorizations.get("MANAGER");

        assertThat(allowedWith(managerWeb, multipart("/api/sites/{id}", a.getId()).param("name", a.getName()).param("domainName", a.getDomainName()).param("searchEngineExposed", "false").param("imageExposed", "false"))).as("웹 토큰 사이트 수정").isFalse();
        assertThat(allowedWith(managerWeb, delete("/api/sites/{id}", a.getId()))).as("웹 토큰 사이트 삭제").isFalse();
        assertThat(allowedWith(managerWeb, delete("/api/categories/{id}", category.getId()))).as("웹 경로 카테고리 삭제 없음").isFalse();
        assertThat(allowedWith(manager, delete("/api/categories/{id}", category.getId()))).as("백오피스 토큰도 웹 경로로는 삭제 불가").isFalse();
        assertThat(allowedWith(managerWeb, delete("/api/backoffice/sites/{siteId}/categories/{id}", a.getId(), category.getId()))).as("웹 토큰 카테고리 삭제").isFalse();
        assertThat(allowedWith(manager, delete("/api/backoffice/sites/{siteId}/categories/{id}", a.getId(), category.getId()))).as("백오피스 토큰 카테고리 삭제").isTrue();
    }

    @Test
    void STAFF는_작성_권한_없는_카테고리에도_작성하고_내용_수정은_작성자만_가능하다() throws Exception {
        Site a = sites.get("A");
        Category board = category(a, "운영 게시판"), schedule = category(a, "운영 일정");
        schedule.setType(CategoryType.SCHEDULE);
        String others = article(board), othersEvent = event(schedule, "boundary-author");
        String ownEvent = event(schedule, "boundary-staff");
        em.flush();
        em.createNativeQuery("update tb_article set created_by = 'boundary-staff' where id = :id").setParameter("id", others).executeUpdate();
        String ownArticle = others; String othersArticle = article(board);
        em.flush(); em.clear();
        String staffWeb = web("boundary-staff", a, "ROLE_USER", "ROLE_STAFF"), managerWeb = web("boundary-manager", a, "ROLE_USER", "ROLE_MANAGER"), userWeb = web("boundary-user", a, "ROLE_USER");

        // 카테고리에 USER 작성 권한이 없다
        assertThat(allowedWith(userWeb, articleForm(multipart("/api/articles"), board))).as("USER 글 작성").isFalse();
        assertThat(allowedWith(staffWeb, articleForm(multipart("/api/articles"), board))).as("STAFF 글 작성").isTrue();
        assertThat(allowedWith(userWeb, eventForm(multipart("/api/events"), schedule))).as("USER 일정 작성").isFalse();
        assertThat(allowedWith(staffWeb, eventForm(multipart("/api/events"), schedule))).as("STAFF 일정 작성").isTrue();

        // 내용 수정은 사칭 방지를 위해 작성자 본인만 가능하다
        assertThat(allowedWith(staffWeb, articleForm(multipart("/api/articles/{id}", othersArticle), board))).as("STAFF 타인 글 수정").isFalse();
        assertThat(allowedWith(managerWeb, articleForm(multipart("/api/articles/{id}", othersArticle), board))).as("MANAGER 타인 글 수정").isFalse();
        assertThat(allowedWith(staffWeb, articleForm(multipart("/api/articles/{id}", ownArticle), board))).as("작성자 글 수정").isTrue();
        assertThat(allowedWith(managerWeb, eventForm(multipart(org.springframework.http.HttpMethod.PUT, "/api/events/{id}", othersEvent), schedule))).as("MANAGER 타인 일정 수정").isFalse();
        assertThat(allowedWith(staffWeb, eventForm(multipart(org.springframework.http.HttpMethod.PUT, "/api/events/{id}", othersEvent), schedule))).as("STAFF 타인 일정 수정").isFalse();
        assertThat(allowedWith(staffWeb, eventForm(multipart(org.springframework.http.HttpMethod.PUT, "/api/events/{id}", ownEvent), schedule))).as("작성자 일정 수정").isTrue();
    }

    @Test
    void 글과_일정_작성은_운영진_또는_카테고리_USER_작성_권한을_따른다() throws Exception {
        Site a = sites.get("A");
        Category open = category(a, "작성 허용 게시판"), closed = category(a, "작성 불가 게시판"), schedule = category(a, "작성 허용 일정");
        schedule.setType(CategoryType.SCHEDULE);
        em.persist(new CategoryAuthority(open, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_CREATE));
        em.persist(new CategoryAuthority(schedule, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_CREATE));
        em.flush(); em.clear();
        String userWeb = web("boundary-user", a, "ROLE_USER"), managerWeb = web("boundary-manager", a, "ROLE_USER", "ROLE_MANAGER");
        String staffWeb = web("boundary-staff", a, "ROLE_USER", "ROLE_STAFF"), otherSiteWeb = web("boundary-multi", sites.get("B"), "ROLE_USER", "ROLE_MANAGER");

        assertThat(allowedWith(userWeb, articleForm(multipart("/api/articles"), open))).as("USER 작성 허용 카테고리").isTrue();
        assertThat(allowedWith(userWeb, articleForm(multipart("/api/articles"), closed))).as("USER 작성 불가 카테고리").isFalse();
        assertThat(allowedWith(userWeb, eventForm(multipart("/api/events"), schedule))).as("USER 일정 작성 허용").isTrue();
        assertThat(allowedWith(managerWeb, articleForm(multipart("/api/articles"), closed))).as("MANAGER 작성").isTrue();
        assertThat(allowedWith(staffWeb, articleForm(multipart("/api/articles"), closed))).as("STAFF 작성").isTrue();
        assertThat(allowedWith(null, articleForm(multipart("/api/articles"), open))).as("비로그인 작성").isFalse();
        assertThat(allowedWith(otherSiteWeb, articleForm(multipart("/api/articles"), open))).as("다른 사이트 토큰 작성").isFalse();

        assertThat(canCreate(userWeb, open)).as("USER 조회: 허용 카테고리").isTrue();
        assertThat(canCreate(userWeb, closed)).as("USER 조회: 불가 카테고리").isFalse();
        assertThat(canCreate(staffWeb, closed)).as("STAFF 조회").isTrue();
        assertThat(canCreate(managerWeb, closed)).as("MANAGER 조회").isTrue();
        assertThat(canCreate(null, open)).as("비로그인 조회").isFalse();
        assertThat(canCreate(otherSiteWeb, open)).as("다른 사이트 토큰 조회").isFalse();
    }

    @Test
    void 웹_토큰의_시스템_관리자는_토큰_사이트의_운영진으로_판정하고_내용_수정은_작성자만_가능하다() throws Exception {
        Site a = sites.get("A"), b = sites.get("B");
        // 네이버 로그인처럼 웹 토큰을 발급받은 사이트에는 일반 회원으로만 매핑된다
        map(em.find(User.class, users.get("boundary-admin").getId()), em.find(Site.class, a.getId()), role("ROLE_USER"));
        Category hidden = category(a, "1:1 문의"), target = category(a, "이동 대상");
        hidden.setExposed(false);
        String readable = article(hidden), deletable = article(hidden), movable = article(hidden), editable = article(hidden);
        em.flush(); em.clear();
        String adminWeb = web("boundary-admin", a, "ROLE_USER"), userWeb = web("boundary-user", a, "ROLE_USER");

        assertThat(listedCount(adminWeb, hidden)).as("시스템 관리자 비공개 카테고리 목록").isEqualTo(4);
        assertThat(listedCount(userWeb, hidden)).as("USER 비공개 카테고리 목록").isZero();
        assertThat(allowedWith(adminWeb, get("/api/articles/{id}", readable))).as("시스템 관리자 비공개 글 상세").isTrue();
        assertThat(allowedWith(userWeb, get("/api/articles/{id}", readable))).as("USER 비공개 글 상세").isFalse();

        assertThat(canCreate(adminWeb, hidden)).as("시스템 관리자 작성 가능 조회").isTrue();
        assertThat(allowedWith(adminWeb, articleForm(multipart("/api/articles"), hidden))).as("시스템 관리자 글 작성").isTrue();

        assertThat(allowedWith(adminWeb, delete("/api/articles/{id}", deletable))).as("시스템 관리자 타인 글 삭제").isTrue();
        assertThat(allowedWith(adminWeb, put("/api/articles/{id}/move", movable).param("categoryId", target.getId()))).as("시스템 관리자 타인 글 이동").isTrue();
        assertThat(allowedWith(adminWeb, articleForm(multipart("/api/articles/{id}", editable), hidden))).as("시스템 관리자 타인 글 내용 수정").isFalse();

        // 웹 토큰은 발급된 사이트에만 쓰이고, 회원이 아닌 사이트 토큰은 인증 단계에서 거부된다
        assertThat(allowedWith(web("boundary-admin", b, "ROLE_USER"), delete("/api/articles/{id}", editable))).as("회원이 아닌 사이트의 웹 토큰").isFalse();
    }

    private int listedCount(String authorization, Category category) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/articles").param("categoryId", category.getId()).header("Origin", ORIGIN);
        if (authorization != null) request.header("Authorization", authorization);
        String body = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.<List<?>>read(body, "$.content").size();
    }

    private boolean canCreate(String authorization, Category category) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/categories/{id}/capabilities", category.getId()).header("Origin", ORIGIN);
        if (authorization != null) request.header("Authorization", authorization);
        String body = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.<Boolean>read(body, "$.canCreate");
    }

    private MockHttpServletRequestBuilder articleForm(org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder request, Category category) {
        return request.param("categoryId", category.getId()).param("type", "HTML").param("fixed", "false").param("title", "제목").param("content", "본문");
    }

    private MockHttpServletRequestBuilder eventForm(org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder request, Category category) {
        return request.param("categoryId", category.getId()).param("title", "일정").param("content", "본문")
                .param("dtStart", "2026-12-10T10:00:00").param("dtEnd", "2026-12-10T11:00:00");
    }

    private String event(Category category, String author) {
        Article article = new Article(); article.setCategory(category); article.setTitle("일정"); article.setContent("본문"); article.setExposed(true); em.persist(article);
        VEvent event = new VEvent(); event.setArticle(article); event.setSummary("일정"); event.setDtStart(java.time.LocalDateTime.now()); event.setDtEnd(java.time.LocalDateTime.now().plusHours(1)); event.setDtStamp(java.time.Instant.now()); em.persist(event); em.flush();
        for (String table : List.of("tb_article", "tb_event")) {
            em.createNativeQuery("update " + table + " set created_by = :author where id = :id").setParameter("author", author).setParameter("id", article.getId()).executeUpdate();
        }
        return article.getId();
    }

    private Category category(Site site, String name) {
        Category category = new Category(); category.setSite(em.find(Site.class, site.getId())); category.setName(name); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        return category;
    }

    private boolean allowed(String actor, MockHttpServletRequestBuilder request) throws Exception {
        return allowedWith(authorizations.get(actor), request);
    }

    private boolean allowedWith(String authorization, MockHttpServletRequestBuilder request) throws Exception {
        request.header("Origin", ORIGIN);
        if (authorization != null) request.header("Authorization", authorization);
        int status = mvc.perform(request).andReturn().getResponse().getStatus();
        assertThat(status).as("거부는 4xx로 응답해야 한다").isLessThan(500);
        return status < 300;
    }

    private String article(Category category) {
        Article article = new Article(); article.setCategory(category); article.setTitle("다른 회원 글"); article.setContent("본문"); article.setExposed(true); em.persist(article); em.flush();
        em.createNativeQuery("update tb_article set created_by = 'boundary-author' where id = :id").setParameter("id", article.getId()).executeUpdate();
        return article.getId();
    }

    private Site site(String domain) {
        return em.createQuery("select s from Site s where s.domainName = :domain", Site.class).setParameter("domain", domain).getSingleResult();
    }

    private Role role(String name) {
        return em.createQuery("select r from Role r where r.name = :name", Role.class).setParameter("name", name).getResultList().stream().findFirst()
                .orElseGet(() -> { Role role = new Role(); role.setName(name); role.setAlias(name); em.persist(role); return role; });
    }

    private User account(String username) {
        User user = new User(); user.setUsername(username); em.persist(user);
        em.persist(new BackofficeTokenState(user.getId()));
        users.put(username, user);
        return user;
    }

    private void map(User user, Site site, Role... roles) {
        for (Role role : roles) {
            RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        }
    }

    private String backoffice(String username, String... roles) {
        User user = users.get(username);
        return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of(roles)).accessToken();
    }

    private String web(String username, Site site, String... roles) {
        User user = users.get(username);
        return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of(roles), JwtTokenProvider.Purpose.WEB, site.getId()).accessToken();
    }
}
