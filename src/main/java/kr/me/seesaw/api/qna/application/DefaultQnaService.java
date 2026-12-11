package kr.me.seesaw.api.qna.application;

import kr.me.seesaw.api.qna.QnaService;
import kr.me.seesaw.api.qna.dto.QnaAnswerResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionDetailResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionResponse;
import kr.me.seesaw.api.qna.dto.QnaStatus;
import kr.me.seesaw.api.reply.ReplyService;
import kr.me.seesaw.api.reply.dto.CreateReplyRequest;
import kr.me.seesaw.api.reply.dto.ReplyResponse;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Transactional
@Service
@RequiredArgsConstructor
public class DefaultQnaService implements QnaService {

    private static final Sort NEWEST = Sort.by(Sort.Order.desc("createdDate"));

    private final ArticleRepository articleRepository;
    private final CategoryRepository categoryRepository;
    private final ReplyRepository replyRepository;
    private final ReplyService replyService;
    private final RoleMappingRepository roleMappingRepository;
    private final UserRepository userRepository;
    private final SystemAdministratorRepository systemAdministratorRepository;

    @Transactional(readOnly = true)
    @Override
    public List<QnaQuestionResponse> findQuestions(String siteId, String categoryId, QnaStatus status) {
        requireQnaCategory(siteId, categoryId);
        List<Article> articles = articleRepository.findAllByCategoryId(categoryId, Pageable.unpaged(NEWEST)).getContent();
        if (articles.isEmpty()) return List.of();
        Map<String, List<Reply>> repliesByArticle = replyRepository.findAllByArticleIdIn(articles.stream().map(Article::getId).toList())
                .stream().collect(Collectors.groupingBy(Reply::getArticleId));
        Predicate<String> operator = operatorCheck(siteId);
        return articles.stream().map(article -> {
            List<Reply> replies = repliesByArticle.getOrDefault(article.getId(), List.of());
            LocalDateTime lastAnswered = replies.stream().filter(reply -> operator.test(reply.getCreatedBy()))
                    .map(Reply::getCreatedDate).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
            boolean answered = replies.stream().anyMatch(reply -> operator.test(reply.getCreatedBy()));
            return new QnaQuestionResponse(article.getId(), article.getTitle(), article.getCreatedBy(), article.getCreatedDate(), answered, replies.size(), lastAnswered);
        }).filter(question -> status == null || status == QnaStatus.ALL || (status == QnaStatus.ANSWERED) == question.answered()).toList();
    }

    @Transactional(readOnly = true)
    @Override
    public QnaQuestionDetailResponse findQuestion(String siteId, String categoryId, String articleId) {
        requireQnaCategory(siteId, categoryId);
        Article article = requireArticle(categoryId, articleId);
        Predicate<String> operator = operatorCheck(siteId);
        List<QnaAnswerResponse> replies = replyRepository.findAllByArticleIdIn(List.of(articleId)).stream()
                .sorted(Comparator.comparing(Reply::getCreatedDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(reply -> new QnaAnswerResponse(reply.getId(), reply.getContent(), reply.getCreatedBy(), reply.getCreatedDate(), operator.test(reply.getCreatedBy())))
                .toList();
        return new QnaQuestionDetailResponse(article.getId(), article.getTitle(), article.getContent(), article.getCreatedBy(), article.getCreatedDate(),
                replies.stream().anyMatch(QnaAnswerResponse::operator), replies);
    }

    @Override
    public QnaAnswerResponse answer(String siteId, String categoryId, String articleId, String content) {
        requireQnaCategory(siteId, categoryId);
        requireArticle(categoryId, articleId);
        CreateReplyRequest command = new CreateReplyRequest();
        command.setArticleId(articleId);
        command.setContent(content.trim());
        command.setExposed(true);
        // 일반 댓글과 같은 경로로 저장해 질문 작성자 알림도 함께 보낸다
        ReplyResponse saved = replyService.create(command);
        return new QnaAnswerResponse(saved.getId(), saved.getContent(), saved.getCreatedBy(), saved.getCreatedDate(), true);
    }

    @Override
    public void deleteAnswer(String siteId, String categoryId, String articleId, String replyId) {
        requireQnaCategory(siteId, categoryId);
        requireArticle(categoryId, articleId);
        Reply reply = replyRepository.findById(replyId)
                .filter(found -> articleId.equals(found.getArticleId()))
                .orElseThrow(() -> new NoSuchElementException("문의 글의 댓글을 찾을 수 없습니다. replyId: " + replyId));
        replyService.delete(reply.getId());
    }

    /** 사이트의 MANAGER·STAFF와 시스템 관리자가 쓴 댓글을 답변으로 본다. */
    private Predicate<String> operatorCheck(String siteId) {
        Set<String> operators = roleMappingRepository.findAllBySiteIdAndRoleNameIn(siteId, List.of(RoleName.ROLE_MANAGER.name(), RoleName.ROLE_STAFF.name()))
                .stream().map(RoleMapping::getUser).filter(Objects::nonNull).map(user -> user.getUsername()).collect(Collectors.toSet());
        Map<String, Boolean> administrators = new HashMap<>();
        return username -> username != null && (operators.contains(username) || administrators.computeIfAbsent(username,
                name -> userRepository.findByUsername(name).map(user -> systemAdministratorRepository.existsByUserId(user.getId())).orElse(false)));
    }

    private void requireQnaCategory(String siteId, String categoryId) {
        categoryRepository.findById(categoryId)
                .filter(category -> siteId.equals(category.getSiteId()))
                .filter(category -> category.getType() == CategoryType.QNA)
                .orElseThrow(() -> new NoSuchElementException("해당 사이트의 문의 카테고리를 찾을 수 없습니다. categoryId: " + categoryId));
    }

    private Article requireArticle(String categoryId, String articleId) {
        return articleRepository.findById(articleId)
                .filter(article -> categoryId.equals(article.getCategoryId()))
                .orElseThrow(() -> new NoSuchElementException("카테고리의 문의 글을 찾을 수 없습니다. articleId: " + articleId));
    }
}
