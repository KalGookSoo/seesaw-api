package kr.me.seesaw.api.qna.application;

import kr.me.seesaw.api.qna.dto.QnaQuestionDetailResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionResponse;
import kr.me.seesaw.api.qna.dto.QnaStatus;
import kr.me.seesaw.api.reply.ReplyService;
import kr.me.seesaw.api.reply.dto.CreateReplyRequest;
import kr.me.seesaw.api.reply.dto.ReplyResponse;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DefaultQnaServiceTest {

    private static final String SITE = "site";
    private static final String CATEGORY = "category";

    private ArticleRepository articleRepository;
    private CategoryRepository categoryRepository;
    private ReplyRepository replyRepository;
    private ReplyService replyService;
    private RoleMappingRepository roleMappingRepository;
    private UserRepository userRepository;
    private SystemAdministratorRepository systemAdministratorRepository;
    private DefaultQnaService service;

    @BeforeEach
    void setUp() {
        articleRepository = mock(ArticleRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        replyRepository = mock(ReplyRepository.class);
        replyService = mock(ReplyService.class);
        roleMappingRepository = mock(RoleMappingRepository.class);
        userRepository = mock(UserRepository.class);
        systemAdministratorRepository = mock(SystemAdministratorRepository.class);
        service = new DefaultQnaService(articleRepository, categoryRepository, replyRepository, replyService, roleMappingRepository, userRepository, systemAdministratorRepository);
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void 문의_카테고리가_아니면_거부한다() {
        givenCategory(CategoryType.BOARD);
        assertThrows(NoSuchElementException.class, () -> service.findQuestions(SITE, CATEGORY, QnaStatus.ALL));
    }

    @Test
    void 운영진_댓글이_있으면_답변_완료로_계산하고_상태로_거른다() {
        givenCategory(CategoryType.QNA);
        givenOperators("manager");
        when(articleRepository.findAllByCategoryId(eq(CATEGORY), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(article("q1"), article("q2"))));
        when(replyRepository.findAllByArticleIdIn(List.of("q1", "q2"))).thenReturn(List.of(reply("r1", "q1", "member"), reply("r2", "q2", "manager")));

        List<QnaQuestionResponse> all = service.findQuestions(SITE, CATEGORY, QnaStatus.ALL);
        assertFalse(all.get(0).answered());
        assertTrue(all.get(1).answered());
        assertNotNull(all.get(1).lastAnsweredDate());
        assertEquals(List.of("q1"), service.findQuestions(SITE, CATEGORY, QnaStatus.WAITING).stream().map(QnaQuestionResponse::id).toList());
        assertEquals(List.of("q2"), service.findQuestions(SITE, CATEGORY, QnaStatus.ANSWERED).stream().map(QnaQuestionResponse::id).toList());
    }

    @Test
    void 시스템_관리자의_댓글도_답변으로_본다() {
        givenCategory(CategoryType.QNA);
        givenOperators();
        Article question = article("q1");
        when(articleRepository.findById("q1")).thenReturn(Optional.of(question));
        when(replyRepository.findAllByArticleIdIn(List.of("q1"))).thenReturn(List.of(reply("r1", "q1", "admin")));
        User admin = mock(User.class);
        when(admin.getId()).thenReturn("admin-id");
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(systemAdministratorRepository.existsByUserId("admin-id")).thenReturn(true);

        QnaQuestionDetailResponse detail = service.findQuestion(SITE, CATEGORY, "q1");
        assertTrue(detail.answered());
        assertTrue(detail.replies().get(0).operator());
    }

    @Test
    void 답변은_일반_댓글_경로로_저장한다() {
        givenCategory(CategoryType.QNA);
        when(articleRepository.findById("q1")).thenReturn(Optional.of(article("q1")));
        when(replyService.create(any())).thenReturn(mock(ReplyResponse.class));

        service.answer(SITE, CATEGORY, "q1", "  답변입니다  ");

        ArgumentCaptor<CreateReplyRequest> captor = ArgumentCaptor.forClass(CreateReplyRequest.class);
        verify(replyService).create(captor.capture());
        assertEquals("q1", captor.getValue().getArticleId());
        assertEquals("답변입니다", captor.getValue().getContent());
        assertTrue(captor.getValue().isExposed());
    }

    @Test
    void 다른_문의의_댓글은_지우지_않는다() {
        givenCategory(CategoryType.QNA);
        when(articleRepository.findById("q1")).thenReturn(Optional.of(article("q1")));
        when(replyRepository.findById("r9")).thenReturn(Optional.of(reply("r9", "q2", "manager")));
        assertThrows(NoSuchElementException.class, () -> service.deleteAnswer(SITE, CATEGORY, "q1", "r9"));
        verify(replyService, never()).delete(anyString());
    }

    private void givenCategory(CategoryType type) {
        Category category = new Category();
        category.setId(CATEGORY);
        category.setSiteId(SITE);
        category.setType(type);
        when(categoryRepository.findById(CATEGORY)).thenReturn(Optional.of(category));
    }

    private void givenOperators(String... usernames) {
        List<RoleMapping> mappings = java.util.Arrays.stream(usernames).map(name -> {
            User user = mock(User.class);
            when(user.getUsername()).thenReturn(name);
            RoleMapping mapping = mock(RoleMapping.class);
            when(mapping.getUser()).thenReturn(user);
            return mapping;
        }).toList();
        when(roleMappingRepository.findAllBySiteIdAndRoleNameIn(eq(SITE), anyCollection())).thenReturn(mappings);
    }

    private static Article article(String id) {
        Article article = new Article();
        article.setId(id);
        article.setCategoryId(CATEGORY);
        article.setTitle("문의 " + id);
        ReflectionTestUtils.setField(article, "createdBy", "member");
        return article;
    }

    private static Reply reply(String id, String articleId, String createdBy) {
        Reply reply = new Reply();
        ReflectionTestUtils.setField(reply, "id", id);
        ReflectionTestUtils.setField(reply, "articleId", articleId);
        ReflectionTestUtils.setField(reply, "createdBy", createdBy);
        ReflectionTestUtils.setField(reply, "createdDate", LocalDateTime.now());
        return reply;
    }
}
