package kr.me.seesaw.api.qna;

import kr.me.seesaw.api.qna.dto.QnaAnswerResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionDetailResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionResponse;
import kr.me.seesaw.api.qna.dto.QnaStatus;

import java.util.List;

/** 문의(QNA) 카테고리 운영. 질문은 게시글, 답변은 운영진이 단 댓글이다. */
public interface QnaService {

    List<QnaQuestionResponse> findQuestions(String siteId, String categoryId, QnaStatus status);

    QnaQuestionDetailResponse findQuestion(String siteId, String categoryId, String articleId);

    QnaAnswerResponse answer(String siteId, String categoryId, String articleId, String content);

    void deleteAnswer(String siteId, String categoryId, String articleId, String replyId);
}
