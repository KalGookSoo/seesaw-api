package kr.me.seesaw.api.article.application;

import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.event.EventRepository;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.function.Predicate;

@Service
@Transactional(readOnly = true)
public class ContentReadGuard {
    private final ArticleReadAccessService access;
    private final ArticleRepository articles;
    private final AttachmentRepository attachments;
    private final ReplyRepository replies;
    private final SiteRepository sites;
    private final EventRepository events;

    public ContentReadGuard(ArticleReadAccessService access, ArticleRepository articles, AttachmentRepository attachments,
                            ReplyRepository replies, SiteRepository sites, EventRepository events) {
        this.access = access;
        this.articles = articles;
        this.attachments = attachments;
        this.replies = replies;
        this.sites = sites;
        this.events = events;
    }

    public void requireArticle(String articleId) {
        Article article = articles.findById(articleId).orElseThrow(NoSuchElementException::new);
        requireReadable(article);
    }

    public void requireReply(String replyId) {
        requireReadable(replies.findById(replyId).orElseThrow(NoSuchElementException::new).getArticle());
    }

    public void requireEvent(String eventId) {
        requireReadable(events.findById(eventId).orElseThrow(NoSuchElementException::new).getArticle());
    }

    /** 카테고리의 읽기 범위로 작성자별 글을 읽을 수 있는지 판단한다. */
    public Predicate<String> readableAuthorIn(String categoryId) {
        ArticleReadPolicy.Scope scope = access.scope(categoryId);
        String username = access.currentUsername();
        return author -> ArticleReadPolicy.canRead(scope, username != null && username.equals(author));
    }

    public void requireAttachment(String attachmentId) {
        Attachment attachment = attachments.findById(attachmentId).orElseThrow(NoSuchElementException::new);
        requireReference(attachment.getReferenceId());
    }

    public void requireReference(String referenceId) {
        Article article = articles.findById(referenceId).orElse(null);
        if (article != null) { requireReadable(article); return; }
        var reply = replies.findById(referenceId).orElse(null);
        if (reply != null) { requireReadable(reply.getArticle()); return; }
        if (sites.findById(referenceId).isPresent()) return;
        throw new NoSuchElementException("첨부파일의 원본을 찾을 수 없습니다.");
    }

    private void requireReadable(Article article) {
        if (!access.canRead(article)) throw new AccessDeniedException("게시글에 접근할 권한이 없습니다.");
    }
}
