package kr.me.seesaw.api.helpdesk.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.helpdesk.event.HelpdeskTicketCreatedEvent;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicket;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import kr.me.seesaw.core.domain.user.Email;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@RecordApplicationEvents
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:helpdeskdb;MODE=PostgreSQL;NON_KEYWORDS=COUNT,INTERVAL")
@Transactional
class HelpdeskTicketApiTest {

    private static final String ORIGIN = "http://localhost:5173";

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired SeesawApiProperties properties;
    @Autowired ApplicationEvents events;
    @TempDir Path files;

    private final Map<String, String> authorizations = new HashMap<>();
    private String filepath;
    private Site siteA;
    private Site siteB;
    private String memberWeb;

    @BeforeEach
    void setUp() {
        filepath = properties.getFilepath();
        properties.setFilepath(files.toString());
        siteA = site("test1.local");
        siteB = site("test2.local");
        Role user = role("ROLE_USER"), manager = role("ROLE_MANAGER"), staff = role("ROLE_STAFF");

        User admin = account("desk-admin"), managerA = account("desk-manager"), staffA = account("desk-staff"), member = account("desk-member"), managerB = account("desk-other");
        em.persist(new SystemAdministrator(admin));
        map(managerA, siteA, manager);
        map(staffA, siteA, staff);
        map(member, siteA, user);
        map(managerB, siteB, manager);
        em.flush();

        authorizations.put("ADMIN", backoffice(admin, "ROLE_ADMIN"));
        authorizations.put("MANAGER", backoffice(managerA, "ROLE_MANAGER"));
        authorizations.put("STAFF", backoffice(staffA, "ROLE_STAFF"));
        authorizations.put("USER", backoffice(member, "ROLE_USER"));
        authorizations.put("OTHER_MANAGER", backoffice(managerB, "ROLE_MANAGER"));
        authorizations.put("MANAGER_WEB", web(managerA, "ROLE_MANAGER"));
        memberWeb = web(member, "ROLE_USER");
    }

    @AfterEach
    void tearDown() {
        properties.setFilepath(filepath);
    }

    @Test
    void 회원의_문의는_정제한_본문과_첨부파일로_저장하고_알림을_남긴다() throws Exception {
        mvc.perform(ticket("INQUIRY", "<p>본문<script>alert(1)</script></p><img src=\"blob:http://x/1\"><video src=\"blob:http://x/2\" controls></video>")
                        .file(new MockMultipartFile("inlineImages", "그림.png", "image/png", "image".getBytes()))
                        .file(new MockMultipartFile("inlineVideos", "영상.mp4", "video/mp4", "video".getBytes()))
                        .file(new MockMultipartFile("multipartFiles", "../../견적.pdf", "application/pdf", "file".getBytes()))
                        .header("Authorization", memberWeb))
                .andExpect(status().isCreated());

        HelpdeskTicket ticket = onlyTicket();
        List<Attachment> attachments = attachments(ticket);
        assertThat(ticket.getType()).isEqualTo(HelpdeskTicketType.INQUIRY);
        assertThat(ticket.getReplyEmail()).isEqualTo("desk-member@test.local");
        assertThat(attachments).hasSize(3);
        assertThat(ticket.getContent()).contains("본문").doesNotContain("script", "blob:")
                .contains("<img src=\"/api/attachments/" + id(attachments, "/images"), "<video src=\"/api/attachments/" + id(attachments, "/videos"));
        // 파일 이름에 경로가 있어도 첨부 폴더 안에 저장한다
        assertThat(files.resolve("attachments")).isDirectoryContaining(path -> path.getFileName().toString().endsWith("견적.pdf"));
        assertThat(events.stream(HelpdeskTicketCreatedEvent.class)).singleElement()
                .satisfies(event -> assertThat(event.values().get("content")).isEqualTo("본문"));
    }

    @Test
    void 로그인하지_않았거나_다른_사이트면_문의를_접수할_수_없다() throws Exception {
        mvc.perform(ticket("INQUIRY", "<p>본문</p>")).andExpect(status().is4xxClientError());
        mvc.perform(ticket("INQUIRY", "<p>본문</p>").header("Authorization", authorizations.get("OTHER_MANAGER"))).andExpect(status().is4xxClientError());
        assertThat(tickets()).isEmpty();
    }

    @Test
    void 빈_본문과_비즈니스_유형은_사이트_문의로_받지_않는다() throws Exception {
        mvc.perform(ticket("INQUIRY", "<p></p>").header("Authorization", memberWeb)).andExpect(status().isUnprocessableEntity());
        mvc.perform(ticket("BUSINESS", "<p>본문</p>").header("Authorization", memberWeb)).andExpect(status().isUnprocessableEntity());
        assertThat(tickets()).isEmpty();
    }

    @ParameterizedTest(name = "{0}: 사이트 문의={1}, 비즈니스 문의={2}")
    @CsvSource({
            "ADMIN,         true,  true",
            "MANAGER,       true,  false",
            "STAFF,         true,  false",
            "USER,          false, false",
            "OTHER_MANAGER, false, false",
            "MANAGER_WEB,   false, false",
            "ANONYMOUS,     false, false"
    })
    void 역할에_따라_문의와_첨부파일을_볼_수_있다(String actor, boolean siteVisible, boolean businessVisible) throws Exception {
        MockMultipartFile image = new MockMultipartFile("inlineImages", "a.png", "image/png", "image".getBytes());
        mvc.perform(ticket("REPORT", "<img src=\"blob:x\">").file(image).header("Authorization", memberWeb)).andExpect(status().isCreated());
        mvc.perform(business("<img src=\"blob:x\">").file(image)).andExpect(status().isCreated());
        HelpdeskTicket report = tickets().stream().filter(ticket -> ticket.getType() == HelpdeskTicketType.REPORT).findFirst().orElseThrow();
        HelpdeskTicket business = tickets().stream().filter(ticket -> ticket.getType() == HelpdeskTicketType.BUSINESS).findFirst().orElseThrow();

        String siteUrl = "/api/backoffice/sites/" + siteA.getId() + "/helpdesk-tickets", businessUrl = "/api/backoffice/business-inquiries";
        for (String path : List.of("", "/" + report.getId(), "/" + report.getId() + "/attachments/" + attachments(report).get(0).getId())) {
            assertThat(allowed(actor, siteUrl + path)).as(siteUrl + path).isEqualTo(siteVisible);
        }
        for (String path : List.of("", "/" + business.getId(), "/" + business.getId() + "/attachments/" + attachments(business).get(0).getId())) {
            assertThat(allowed(actor, businessUrl + path)).as(businessUrl + path).isEqualTo(businessVisible);
        }
    }

    @Test
    void 사이트_목록은_유형으로_거르고_다른_사이트와_비즈니스_문의를_섞지_않는다() throws Exception {
        mvc.perform(ticket("INQUIRY", "<p>문의</p>").header("Authorization", memberWeb)).andExpect(status().isCreated());
        mvc.perform(ticket("REPORT", "<p>신고</p>").header("Authorization", memberWeb)).andExpect(status().isCreated());
        mvc.perform(business("<p>비즈니스</p>")).andExpect(status().isCreated());
        String url = "/api/backoffice/sites/" + siteA.getId() + "/helpdesk-tickets", other = "/api/backoffice/sites/" + siteB.getId() + "/helpdesk-tickets";
        String business = tickets().stream().filter(ticket -> ticket.getType() == HelpdeskTicketType.BUSINESS).findFirst().orElseThrow().getId();

        mvc.perform(as("ADMIN", get(url))).andExpect(jsonPath("$.page.totalElements").value(2));
        mvc.perform(as("ADMIN", get(url).param("type", "REPORT"))).andExpect(jsonPath("$.content.length()").value(1)).andExpect(jsonPath("$.content[0].type").value("REPORT"));
        mvc.perform(as("ADMIN", get(other))).andExpect(jsonPath("$.page.totalElements").value(0));
        mvc.perform(as("ADMIN", get(url + "/" + business))).andExpect(status().isNotFound());
    }

    @Test
    void 첨부파일은_백오피스_주소로만_내려주고_구간_요청을_지원한다() throws Exception {
        mvc.perform(business("<video src=\"blob:x\"></video>").file(new MockMultipartFile("inlineVideos", "a.mp4", "video/mp4", "0123456789".getBytes()))).andExpect(status().isCreated());
        HelpdeskTicket ticket = onlyTicket();
        String attachmentId = attachments(ticket).get(0).getId();

        mvc.perform(as("ADMIN", get("/api/backoffice/business-inquiries/{id}/attachments/{attachmentId}", ticket.getId(), attachmentId).header("Range", "bytes=2-4")))
                .andExpect(status().isPartialContent()).andExpect(content().string("234")).andExpect(header().string("Content-Type", "video/mp4"));
        mvc.perform(as("ADMIN", get("/api/attachments/{id}", attachmentId))).andExpect(status().isNotFound());
        mvc.perform(as("ADMIN", get("/api/attachments/{id}/download", attachmentId))).andExpect(status().isNotFound());
        mvc.perform(get("/attachments/{id}/download", attachmentId)).andExpect(status().isNotFound());
    }

    @Test
    void 비즈니스_문의는_파일_수와_형식과_시간당_건수를_제한한다() throws Exception {
        MockMultipartHttpServletRequestBuilder tooMany = business("<p>본문</p>");
        for (int i = 0; i < 6; i++) tooMany.file(new MockMultipartFile("multipartFiles", i + ".txt", "text/plain", "a".getBytes()));
        mvc.perform(tooMany).andExpect(status().isUnprocessableEntity());
        mvc.perform(business("<p>본문</p>").file(new MockMultipartFile("inlineImages", "a.svg", "image/svg+xml", "<svg/>".getBytes()))).andExpect(status().isUnprocessableEntity());
        mvc.perform(business("<p>본문</p>").file(new MockMultipartFile("inlineImages", "a.png", "image/png", new byte[10 * 1024 * 1024 + 1]))).andExpect(status().isUnprocessableEntity());

        for (int i = 0; i < 5; i++) mvc.perform(business("<p>본문</p>")).andExpect(status().isCreated());
        mvc.perform(business("<p>본문</p>")).andExpect(status().isTooManyRequests());
        mvc.perform(business("<p>본문</p>").with(request -> { request.setRemoteAddr("10.0.0.9"); return request; })).andExpect(status().isCreated());
    }

    private MockMultipartHttpServletRequestBuilder ticket(String type, String content) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/helpdesk-tickets");
        request.param("siteId", siteA.getId()).param("type", type).param("title", "제목").param("content", content);
        return request;
    }

    private MockMultipartHttpServletRequestBuilder business(String content) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/business-inquiries");
        request.param("name", "홍길동").param("email", "hong@example.com").param("title", "제목").param("content", content);
        return request;
    }

    private MockHttpServletRequestBuilder as(String actor, MockHttpServletRequestBuilder request) {
        request.header("Origin", ORIGIN);
        if (authorizations.containsKey(actor)) request.header("Authorization", authorizations.get(actor));
        return request;
    }

    private boolean allowed(String actor, String url) throws Exception {
        int status = mvc.perform(as(actor, get(url))).andReturn().getResponse().getStatus();
        assertThat(status).isLessThan(500);
        return status < 300;
    }

    private String id(List<Attachment> attachments, String pathName) {
        return attachments.stream().filter(attachment -> pathName.equals(attachment.getPathName())).findFirst().orElseThrow().getId();
    }

    private HelpdeskTicket onlyTicket() {
        assertThat(tickets()).hasSize(1);
        return tickets().get(0);
    }

    private List<HelpdeskTicket> tickets() {
        return em.createQuery("select t from HelpdeskTicket t", HelpdeskTicket.class).getResultList();
    }

    private List<Attachment> attachments(HelpdeskTicket ticket) {
        return em.createQuery("select a from Attachment a where a.referenceId = :id", Attachment.class).setParameter("id", ticket.getId()).getResultList();
    }

    private Site site(String domain) {
        return em.createQuery("select s from Site s where s.domainName = :domain", Site.class).setParameter("domain", domain).getSingleResult();
    }

    private Role role(String name) {
        return em.createQuery("select r from Role r where r.name = :name", Role.class).setParameter("name", name).getResultList().stream().findFirst()
                .orElseGet(() -> { Role role = new Role(); role.setName(name); role.setAlias(name); em.persist(role); return role; });
    }

    private User account(String username) {
        User user = new User(); user.setUsername(username); user.setEmail(new Email(username, "test.local")); em.persist(user);
        em.persist(new BackofficeTokenState(user.getId()));
        return user;
    }

    private void map(User user, Site site, Role role) {
        RoleMapping mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
    }

    private String backoffice(User user, String... roles) {
        return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of(roles)).accessToken();
    }

    private String web(User user, String... roles) {
        return "Bearer " + tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of(roles), JwtTokenProvider.Purpose.WEB, siteA.getId()).accessToken();
    }

}
