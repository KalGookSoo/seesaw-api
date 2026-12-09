package kr.me.seesaw.api.site.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.notification.*;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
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
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class SiteDeleteApiTest {
    static final String ORIGIN = "http://localhost:5173";

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;

    private User owner;
    private Site site;
    private String ownerToken;

    @BeforeEach
    void setUp() {
        owner = new User(); owner.setUsername("site-owner"); em.persist(owner);
        em.persist(new BackofficeTokenState(owner.getId()));
        site = new Site(); site.setName("정리할 사이트"); site.setDomainName("cleanup.test"); site.setSearchEngineExposed(false); site.setImageExposed(false); em.persist(site);
        for (String roleName : List.of("ROLE_USER", "ROLE_MANAGER")) {
            Role role = em.createQuery("select r from Role r where r.name = :name", Role.class).setParameter("name", roleName).getSingleResult();
            RoleMapping mapping = new RoleMapping(); mapping.setUser(owner); mapping.setSite(site); mapping.setRole(role); em.persist(mapping);
        }
        em.flush(); em.clear();
        ownerToken = "Bearer " + tokens.generateTokenInfo(owner.getUsername(), owner.getId(), List.of("ROLE_MANAGER")).accessToken();
    }

    @Test
    void 역할_매핑이_없는_백오피스_계정은_빈_관리_사이트_목록을_받는다() throws Exception {
        User member = new User(); member.setUsername("no-role-account"); em.persist(member);
        em.persist(new BackofficeTokenState(member.getId()));
        em.flush();
        String noRoles = "Bearer " + tokens.generateTokenInfo(member.getUsername(), member.getId(), List.of()).accessToken();

        mvc.perform(get("/api/backoffice/sites").header("Origin", ORIGIN).header("Authorization", noRoles))
                .andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
    }

    @Test
    void 카테고리가_남은_사이트는_삭제하지_않고_원인을_안내한다() throws Exception {
        Category category = new Category(); category.setSite(em.find(Site.class, site.getId())); category.setName("공지"); category.setType(CategoryType.BOARD); category.setSequence(0); category.setExposed(true); em.persist(category);
        em.flush(); em.clear();

        mvc.perform(delete("/api/backoffice/sites/{id}", site.getId()).header("Origin", ORIGIN).header("Accept-Language", "ko").header("Authorization", ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("카테고리가 남아 있어 사이트를 삭제할 수 없습니다. 카테고리를 먼저 삭제해 주세요"));

        em.flush(); em.clear();
        assertThat(em.find(Site.class, site.getId())).isNotNull();
        assertThat(mappingCount()).isEqualTo(2);
    }

    @Test
    void 콘텐츠가_정리된_사이트를_삭제하면_역할_매핑도_함께_제거된다() throws Exception {
        mvc.perform(delete("/api/backoffice/sites/{id}", site.getId()).header("Origin", ORIGIN).header("Authorization", ownerToken))
                .andExpect(status().isNoContent());

        em.flush(); em.clear();
        assertThat(em.find(Site.class, site.getId())).isNull();
        assertThat(mappingCount()).isZero();
    }

    @Test
    void 스태프와_웹_토큰은_사이트를_삭제할_수_없다() throws Exception {
        User staff = new User(); staff.setUsername("site-staff"); em.persist(staff);
        em.persist(new BackofficeTokenState(staff.getId()));
        Role staffRole = em.createQuery("select r from Role r where r.name = 'ROLE_STAFF'", Role.class).getResultList().stream().findFirst()
                .orElseGet(() -> { Role role = new Role(); role.setName("ROLE_STAFF"); role.setAlias("스태프"); em.persist(role); return role; });
        RoleMapping mapping = new RoleMapping(); mapping.setUser(staff); mapping.setSite(em.find(Site.class, site.getId())); mapping.setRole(staffRole); em.persist(mapping);
        em.flush(); em.clear();
        String staffToken = "Bearer " + tokens.generateTokenInfo(staff.getUsername(), staff.getId(), List.of("ROLE_STAFF")).accessToken();
        String ownerWebToken = "Bearer " + tokens.generateTokenInfo(owner.getUsername(), owner.getId(), List.of("ROLE_MANAGER"), JwtTokenProvider.Purpose.WEB, site.getId()).accessToken();

        mvc.perform(delete("/api/backoffice/sites/{id}", site.getId()).header("Origin", ORIGIN).header("Authorization", staffToken)).andExpect(status().is4xxClientError());
        mvc.perform(delete("/api/backoffice/sites/{id}", site.getId()).header("Origin", ORIGIN).header("Authorization", ownerWebToken)).andExpect(status().is4xxClientError());

        em.flush(); em.clear();
        assertThat(em.find(Site.class, site.getId())).isNotNull();
    }

    @Test
    void 알림과_구독_데이터가_있는_사이트도_함께_정리하고_삭제한다() throws Exception {
        Site managed = em.find(Site.class, site.getId());
        User user = em.find(User.class, owner.getId());
        Notification notification = new Notification(); notification.setSite(managed); notification.setRecipient(user); notification.setType(NotificationType.ARTICLE_CREATED); notification.setTitle("알림"); notification.setMessage("본문"); notification.setSourceEventId("event-1"); em.persist(notification);
        NotificationDelivery delivery = new NotificationDelivery(); delivery.setNotification(notification); delivery.setChannel(NotificationChannel.IN_APP); em.persist(delivery);
        NotificationPreference preference = new NotificationPreference(); preference.setSite(managed); preference.setUser(user); preference.setType(NotificationType.ARTICLE_CREATED); em.persist(preference);
        em.persist(new WebPushSubscription(managed, user, "https://push.example/endpoint", "p256dh", "auth", "test"));
        em.flush(); em.clear();

        mvc.perform(delete("/api/backoffice/sites/{id}", site.getId()).header("Origin", ORIGIN).header("Authorization", ownerToken))
                .andExpect(status().isNoContent());

        em.flush(); em.clear();
        assertThat(em.find(Site.class, site.getId())).isNull();
        for (String entity : List.of("Notification", "NotificationPreference", "WebPushSubscription")) {
            assertThat(em.createQuery("select count(e) from " + entity + " e where e.site.id = :siteId", Long.class).setParameter("siteId", site.getId()).getSingleResult()).as(entity).isZero();
        }
        assertThat(em.createQuery("select count(d) from NotificationDelivery d where d.notification.site.id = :siteId", Long.class).setParameter("siteId", site.getId()).getSingleResult()).isZero();
    }

    private long mappingCount() {
        return em.createQuery("select count(m) from RoleMapping m where m.site.id = :siteId", Long.class).setParameter("siteId", site.getId()).getSingleResult();
    }
}
