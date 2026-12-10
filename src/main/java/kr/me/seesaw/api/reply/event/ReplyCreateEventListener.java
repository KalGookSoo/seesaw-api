package kr.me.seesaw.api.reply.event;

import kr.me.seesaw.api.notification.NotificationApplicationService;
import kr.me.seesaw.api.reply.ReplyCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 댓글 등록이 커밋된 뒤 원글 작성자에게 새 댓글 알림을 만든다. */
@Slf4j
@RequiredArgsConstructor
@Component
public class ReplyCreateEventListener {

    private final NotificationApplicationService notificationApplicationService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReplyCreated(ReplyCreatedEvent event) {
        log.debug("댓글 등록 이벤트 처리: {}", event.replyId());
        notificationApplicationService.createForReplyCreated(event.articleId(), event.replyId(), event.content(),
                event.actorUsername(), event.sourceEventId());
    }

}
