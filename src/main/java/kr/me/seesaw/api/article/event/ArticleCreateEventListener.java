package kr.me.seesaw.api.article.event;

import kr.me.seesaw.api.notification.NotificationApplicationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 게시글 등록이 커밋된 뒤 구독자에게 새 글 알림을 만든다. */
@Slf4j
@RequiredArgsConstructor
@Component
public class ArticleCreateEventListener {

    private final NotificationApplicationService notificationApplicationService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleCreated(ArticleCreatedEvent event) {
        log.debug("게시글 등록 이벤트 처리: {}", event.articleId());
        notificationApplicationService.createForArticleCreated(event.categoryId(), event.articleId(), event.title(),
                event.content(), event.actorUsername(), event.sourceEventId());
    }

}
