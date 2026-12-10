package kr.me.seesaw.api.notification.application;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.notification.NotificationApplicationService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.notification.NotificationRepository;
import kr.me.seesaw.core.domain.notification.NotificationSubscription;
import kr.me.seesaw.core.domain.notification.NotificationType;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 새 글·댓글 알림의 수신자 읽기 권한 조건(#197) */
@ActiveProfiles("test")
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class ContentNotificationTest {
    @Autowired EntityManager em;
    @Autowired NotificationApplicationService notifications;
    @Autowired NotificationRepository notificationRepository;

    private Site site;
    private Role userRole;
    private User subscriber;
    private Category readable;
    private Category ownOnly;

    @BeforeEach
    void setUp() {
        site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        userRole = em.createQuery("select r from Role r where r.name='ROLE_USER'", Role.class).getSingleResult();
        subscriber = member("notification-subscriber");
        readable = category("회원 읽기 허용");
        em.persist(new CategoryAuthority(readable, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ));
        ownOnly = category("본인 글만");
        subscribe(subscriber, readable);
        subscribe(subscriber, ownOnly);
        em.flush();
    }

    @Test
    void 새_글_알림은_원본_글을_읽을_수_있는_구독자에게만_만든다() {
        Article open = article(readable, "user");
        Article hidden = article(ownOnly, "user");

        notifications.createForArticleCreated(readable.getId(), open.getId(), "제목", "본문", "user", "article-created:" + open.getId());
        notifications.createForArticleCreated(ownOnly.getId(), hidden.getId(), "제목", "본문", "user", "article-created:" + hidden.getId());

        assertTrue(exists(subscriber.getUsername(), "article-created:" + open.getId(), NotificationType.ARTICLE_CREATED));
        assertFalse(exists(subscriber.getUsername(), "article-created:" + hidden.getId(), NotificationType.ARTICLE_CREATED));
    }

    @Test
    void 새_댓글_알림은_사이트_회원인_글_작성자에게_만든다() {
        Article mine = article(ownOnly, subscriber.getUsername());

        notifications.createForReplyCreated(mine.getId(), "reply-1", "댓글", "user", "reply-created:reply-1");

        assertTrue(exists(subscriber.getUsername(), "reply-created:reply-1", NotificationType.REPLY_CREATED));
    }

    @Test
    void 탈퇴했거나_사이트_회원이_아닌_작성자에게는_새_댓글_알림을_만들지_않는다() {
        User outsider = new User();
        outsider.setUsername("not-a-member");
        em.persist(outsider);
        Article withdrawn = article(readable, "withdrawn-user");
        Article outsiders = article(readable, "not-a-member");

        notifications.createForReplyCreated(withdrawn.getId(), "reply-2", "댓글", "user", "reply-created:reply-2");
        notifications.createForReplyCreated(outsiders.getId(), "reply-3", "댓글", "user", "reply-created:reply-3");

        assertFalse(exists("withdrawn-user", "reply-created:reply-2", NotificationType.REPLY_CREATED));
        assertFalse(exists("not-a-member", "reply-created:reply-3", NotificationType.REPLY_CREATED));
    }

    private boolean exists(String username, String sourceEventId, NotificationType type) {
        return notificationRepository.findByRecipientUsernameAndSourceEventIdAndType(username, sourceEventId, type).isPresent();
    }

    private User member(String username) {
        User user = new User();
        user.setUsername(username);
        em.persist(user);
        RoleMapping mapping = new RoleMapping();
        mapping.setUser(user);
        mapping.setSite(site);
        mapping.setRole(userRole);
        em.persist(mapping);
        return user;
    }

    private Category category(String name) {
        Category category = new Category();
        category.setSite(site);
        category.setName(name);
        category.setType(CategoryType.BOARD);
        category.setSequence(0);
        category.setExposed(true);
        em.persist(category);
        return category;
    }

    private void subscribe(User user, Category category) {
        NotificationSubscription subscription = new NotificationSubscription();
        subscription.setSite(site);
        subscription.setUser(user);
        subscription.setCategory(category);
        em.persist(subscription);
    }

    /** 작성자를 지정해 게시글을 저장하고, 감사 필드 반영을 위해 영속성 컨텍스트를 비운다. */
    private Article article(Category category, String author) {
        Article article = new Article();
        article.setCategory(em.getReference(Category.class, category.getId()));
        article.setTitle("알림 검사");
        article.setContent("본문");
        article.setExposed(true);
        em.persist(article);
        em.flush();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id")
                .setParameter("author", author).setParameter("id", article.getId()).executeUpdate();
        em.clear();
        return article;
    }
}
