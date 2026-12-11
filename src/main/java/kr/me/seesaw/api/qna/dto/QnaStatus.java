package kr.me.seesaw.api.qna.dto;

/** 문의 답변 상태. 저장하지 않고 운영진 댓글이 있는지로 계산한다. */
public enum QnaStatus {
    WAITING,
    ANSWERED,
    ALL
}
