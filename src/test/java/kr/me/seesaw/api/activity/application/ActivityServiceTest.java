package kr.me.seesaw.api.activity.application;

import java.util.List;
import java.util.Map;
import kr.me.seesaw.api.article.application.ArticleReadAccessService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.vote.VoteRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActivityServiceTest {
    @Test
    void 읽기_범위가_전체인_카테고리와_본인_글만_보이는_카테고리의_게시글을_조회한다() {
        ArticleRepository articles = mock(ArticleRepository.class);
        PrincipalProvider principal = mock(PrincipalProvider.class);
        ArticleReadAccessService access = mock(ArticleReadAccessService.class);
        Category allowed = new Category(); allowed.setId("allowed"); allowed.setName("게시판");
        Article article = new Article(); article.setId("article"); article.setTitle("제목"); article.setContent("<p>본문</p>"); article.setCategory(allowed);
        when(access.scopesOfSite("site")).thenReturn(Map.of(ArticleReadPolicy.Scope.ALL, List.of("allowed"), ArticleReadPolicy.Scope.OWN, List.of("own")));
        when(principal.getAuthentication()).thenReturn(new UsernamePasswordAuthenticationToken("user", ""));
        when(articles.findActivity(eq("user"), eq(List.of("allowed", "own")), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(article)));
        ActivityService service = new ActivityService(articles, mock(ReplyRepository.class), mock(VoteRepository.class), principal, access);
        var page = service.find("site", "articles", PageRequest.of(0, 100));
        assertThat(page.getContent()).singleElement().satisfies(item -> {
            assertThat(item.title()).isEqualTo("제목");
            assertThat(item.preview()).isEqualTo("본문");
            assertThat(item.categoryName()).isEqualTo("게시판");
        });
        verify(articles).findActivity(eq("user"), eq(List.of("allowed", "own")), argThat(p -> p.getPageSize() == 50));
    }

    @Test
    void 읽을_수_있는_카테고리가_없으면_빈_결과를_반환한다() {
        ArticleRepository articles = mock(ArticleRepository.class);
        ArticleReadAccessService access = mock(ArticleReadAccessService.class);
        when(access.scopesOfSite("site")).thenReturn(Map.of(ArticleReadPolicy.Scope.ALL, List.of(), ArticleReadPolicy.Scope.OWN, List.of()));
        ActivityService service = new ActivityService(articles, mock(ReplyRepository.class), mock(VoteRepository.class), mock(PrincipalProvider.class), access);
        assertThat(service.find("site", "articles", PageRequest.of(0, 10))).isEmpty();
        verifyNoInteractions(articles);
    }
}
