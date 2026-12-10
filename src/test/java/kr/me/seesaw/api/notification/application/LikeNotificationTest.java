package kr.me.seesaw.api.notification.application;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.notification.NotificationApplicationService;
import kr.me.seesaw.api.vote.VoteService;
import kr.me.seesaw.api.vote.event.VoteCreatedEvent;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.notification.Notification;
import kr.me.seesaw.core.domain.notification.NotificationTargetType;
import kr.me.seesaw.core.domain.notification.NotificationType;
import kr.me.seesaw.core.domain.reply.Reply;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 글·댓글 좋아요 알림(#211) */
@ActiveProfiles("test")
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@RecordApplicationEvents
@Transactional
class LikeNotificationTest {
    @Autowired EntityManager em;
    @Autowired NotificationApplicationService notifications;
    @Autowired VoteService voteService;
    @Autowired ApplicationEvents events;

    private Site site;
    private Role userRole;
    private User author;
    private User liker;
    private Category readable;
    private Category ownOnly;

    @BeforeEach
    void setUp() {
        site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        userRole = em.createQuery("select r from Role r where r.name='ROLE_USER'", Role.class).getSingleResult();
        author = member("like-author");
        liker = member("like-liker");
        readable = category("회원 읽기 허용");
        em.persist(new CategoryAuthority(readable, RoleName.ROLE_USER, CategoryAuthorityName.ARTICLE_READ));
        ownOnly = category("본인 글만");
        em.flush();
    }

    @Test
    void 글_좋아요는_글_작성자에게_알린다() {
        Article article = article(readable, author.getUsername());

        notifications.createForLiked(article.getId(), liker.getUsername());

        List<Notification> received = received(author);
        assertEquals(1, received.size());
        assertEquals(NotificationTargetType.ARTICLE, received.get(0).getTargetType());
        assertEquals("/articles/%s?categoryId=%s".formatted(article.getId(), readable.getId()), received.get(0).getTargetUrl());
    }

    @Test
    void 댓글_좋아요는_댓글_작성자에게_알린다() {
        Article article = article(readable, liker.getUsername());
        Reply reply = reply(article, author.getUsername());

        notifications.createForLiked(reply.getId(), liker.getUsername());

        List<Notification> received = received(author);
        assertEquals(1, received.size());
        assertEquals(NotificationTargetType.REPLY, received.get(0).getTargetType());
        assertTrue(received.get(0).getTargetUrl().endsWith("#" + reply.getId()));
    }

    @Test
    void 본인_좋아요와_원본_글을_읽을_수_없는_작성자에게는_알리지_않는다() {
        Article mine = article(readable, author.getUsername());
        Article hidden = article(ownOnly, liker.getUsername());
        Reply hiddenReply = reply(hidden, author.getUsername());

        notifications.createForLiked(mine.getId(), author.getUsername());
        notifications.createForLiked(hiddenReply.getId(), liker.getUsername());

        assertTrue(received(author).isEmpty());
    }

    @Test
    void 좋아요를_취소했다가_다시_눌러도_한_번만_알린다() {
        Article article = article(readable, author.getUsername());

        notifications.createForLiked(article.getId(), liker.getUsername());
        notifications.createForLiked(article.getId(), liker.getUsername());

        assertEquals(1, received(author).size());
    }

    @Test
    @WithMockUser(username = "like-liker")
    void 좋아요가_새로_켜질_때만_이벤트를_발행한다() {
        Article article = article(readable, author.getUsername());

        voteService.like(article.getId());
        voteService.like(article.getId());
        voteService.unlike(article.getId());
        voteService.like(article.getId());

        assertEquals(2, events.stream(VoteCreatedEvent.class).count());
    }

    private List<Notification> received(User user) {
        return em.createQuery("select n from Notification n where n.recipient.id = :id and n.type = :type", Notification.class)
                .setParameter("id", user.getId()).setParameter("type", NotificationType.LIKED).getResultList();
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

    /** 작성자를 지정해 게시글을 저장하고, 감사 필드 반영을 위해 영속성 컨텍스트를 비운다. */
    private Article article(Category category, String author) {
        Article article = new Article();
        article.setCategory(em.getReference(Category.class, category.getId()));
        article.setTitle("좋아요 검사");
        article.setContent("본문");
        article.setExposed(true);
        em.persist(article);
        em.flush();
        em.createNativeQuery("update tb_article set created_by = :author where id = :id")
                .setParameter("author", author).setParameter("id", article.getId()).executeUpdate();
        em.clear();
        return article;
    }

    private Reply reply(Article article, String author) {
        Reply reply = new Reply();
        reply.setArticle(em.getReference(Article.class, article.getId()));
        reply.setContent("<p>댓글</p>");
        reply.setExposed(true);
        em.persist(reply);
        em.flush();
        em.createNativeQuery("update tb_reply set created_by = :author where id = :id")
                .setParameter("author", author).setParameter("id", reply.getId()).executeUpdate();
        em.clear();
        return reply;
    }
}
