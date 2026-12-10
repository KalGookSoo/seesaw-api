package kr.me.seesaw.api.vote.event;

import kr.me.seesaw.api.notification.NotificationApplicationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 좋아요가 커밋된 뒤 대상 글·댓글 작성자에게 좋아요 알림을 만든다. */
@Slf4j
@RequiredArgsConstructor
@Component
public class VoteCreateEventListener {

    private final NotificationApplicationService notificationApplicationService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVoteCreated(VoteCreatedEvent event) {
        log.debug("좋아요 이벤트 처리: {}", event.referenceId());
        notificationApplicationService.createForLiked(event.referenceId(), event.actorUsername());
    }

}
