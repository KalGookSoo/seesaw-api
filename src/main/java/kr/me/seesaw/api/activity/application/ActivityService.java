package kr.me.seesaw.api.activity.application;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import kr.me.seesaw.api.activity.dto.ActivityResponse;
import kr.me.seesaw.api.article.application.ArticleReadAccessService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.reply.Reply;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.vote.Vote;
import kr.me.seesaw.core.domain.vote.VoteRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityService {
    private final ArticleRepository articleRepository;
    private final ReplyRepository replyRepository;
    private final VoteRepository voteRepository;
    private final PrincipalProvider principalProvider;
    private final ArticleReadAccessService articleReadAccessService;

    public Page<ActivityResponse> find(String siteId, String type, Pageable request) {
        Pageable pageable = PageRequest.of(request.getPageNumber(), Math.min(request.getPageSize(), 50),
                Sort.by(Sort.Order.desc("createdDate"), Sort.Order.desc("id")));
        // 읽기 범위를 적용한다. 사이트 회원의 본인 글은 불용 카테고리에 있어도 포함한다.
        Map<ArticleReadPolicy.Scope, List<String>> scopes = articleReadAccessService.scopesOfSite(siteId);
        List<String> readable = scopes.get(ArticleReadPolicy.Scope.ALL);
        List<String> own = scopes.get(ArticleReadPolicy.Scope.OWN);
        if (readable.isEmpty() && own.isEmpty()) return new PageImpl<>(List.of(), pageable, 0);
        String username = principalProvider.getAuthentication().getName();
        return switch (type) {
            case "articles" -> articleRepository.findActivity(username, Stream.concat(readable.stream(), own.stream()).toList(), pageable)
                    .map(article -> articleResponse(article, article.getCreatedDate()));
            case "replies" -> replyRepository.findVisibleActivity(username, readable, own, pageable).map(reply -> replyResponse(reply, reply.getCreatedDate()));
            case "likes" -> voteRepository.findVisibleActivity(username, readable, own, pageable).map(this::voteResponse);
            default -> throw new IllegalArgumentException("지원하지 않는 활동 유형입니다.");
        };
    }

    private ActivityResponse articleResponse(Article article, java.time.LocalDateTime date) {
        return response(article.getId(), "ARTICLE", article, article.getContent(), date);
    }

    private ActivityResponse replyResponse(Reply reply, java.time.LocalDateTime date) {
        return response(reply.getId(), "REPLY", reply.getArticle(), reply.getContent(), date);
    }

    private ActivityResponse voteResponse(Vote vote) {
        return articleRepository.findById(vote.getReferenceId())
                .map(article -> articleResponse(article, vote.getCreatedDate()))
                .orElseGet(() -> replyResponse(replyRepository.findById(vote.getReferenceId()).orElseThrow(), vote.getCreatedDate()));
    }

    private ActivityResponse response(String id, String type, Article article, String content, java.time.LocalDateTime date) {
        String text = Jsoup.parse(content == null ? "" : content).text();
        String preview = text.length() > 160 ? text.substring(0, 160) + "…" : text;
        Category category = article.getCategory();
        return new ActivityResponse(id, type, article.getId(), article.getTitle(), preview, category.getId(), category.getName(),
                article.getType() == null ? null : article.getType().getDescription(), date, category.isExposed());
    }
}
