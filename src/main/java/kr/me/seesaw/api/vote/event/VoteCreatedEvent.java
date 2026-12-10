package kr.me.seesaw.api.vote.event;

/** 글·댓글에 좋아요가 새로 눌렸을 때 발행한다. */
public record VoteCreatedEvent(String referenceId, String actorUsername) {
}
