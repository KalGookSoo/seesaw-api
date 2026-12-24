package kr.me.seesaw.api.article.application;

import kr.me.seesaw.api.article.dto.SearchArticlesRequest;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleQueryRepository;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.view.ViewRepository;
import kr.me.seesaw.core.domain.vote.VoteRepository;
import kr.me.seesaw.core.support.audit.IpAddressExtractor;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.file.FileManager;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DefaultArticleServiceTest {
    private final ArticleQueryRepository articleQueryRepository = mock(ArticleQueryRepository.class);
    private final ArticleReadAccessService articleReadAccessService = mock(ArticleReadAccessService.class);
    private final DefaultArticleService service = new DefaultArticleService(mock(SeesawApiProperties.class), mock(ArticleRepository.class),
            articleQueryRepository, mock(CategoryRepository.class), mock(ReplyRepository.class), mock(ViewRepository.class),
            mock(VoteRepository.class), mock(AttachmentRepository.class), mock(FileManager.class), mock(PrincipalProvider.class), mock(IpAddressExtractor.class),
            articleReadAccessService, mock(ApplicationEventPublisher.class));
    private final LocalDateTime createdDate = LocalDateTime.of(2026, 12, 10, 12, 0);
    private final SearchArticlesRequest search = new SearchArticlesRequest();

    @BeforeEach
    void setup() {
        search.setCategoryId("category-a");
        when(articleReadAccessService.scope("category-a")).thenReturn(ArticleReadPolicy.Scope.ALL);
        when(articleQueryRepository.findFirstNextVisible(any(), any(), any(), eq(createdDate), eq("DESC"), any(), any()))
                .thenReturn(Optional.of(article("older")));
        when(articleQueryRepository.findFirstNextVisible(any(), any(), any(), eq(createdDate), eq("ASC"), any(), any()))
                .thenReturn(Optional.of(article("newer")));
    }

    @Test
    void 이전_글은_더_오래된_글이고_다음_글은_더_최근_글이다() {
        assertEquals("older", service.getPreviousArticle(search, createdDate).getId());
        assertEquals("newer", service.getNextArticle(search, createdDate).getId());
    }

    private Article article(String id) {
        Article article = new Article();
        article.setId(id);
        return article;
    }
}
