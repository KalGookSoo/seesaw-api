package kr.me.seesaw.api.qna.presentation;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.qna.QnaService;
import kr.me.seesaw.api.qna.dto.CreateQnaAnswerRequest;
import kr.me.seesaw.api.qna.dto.QnaAnswerResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionDetailResponse;
import kr.me.seesaw.api.qna.dto.QnaQuestionResponse;
import kr.me.seesaw.api.qna.dto.QnaStatus;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 백오피스 문의(QNA) 관리. 질문은 게시글, 답변은 운영진 댓글이며 답변 상태는 저장하지 않고 계산한다.
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/categories/{categoryId}/questions")
public class BackofficeQnaApiController {

    private static final String OPERATOR = "hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.isOperatorOfSite(#siteId)";

    private final QnaService qnaService;

    @PreAuthorize(OPERATOR)
    @Operation(summary = "문의 목록", description = "최신순. status=WAITING(답변 대기)·ANSWERED(답변 완료)·ALL")
    @GetMapping
    public ResponseEntity<Map<String, List<QnaQuestionResponse>>> getQuestions(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @RequestParam(defaultValue = "ALL") QnaStatus status) {
        return ResponseEntity.ok(Map.of("questions", qnaService.findQuestions(siteId, categoryId, status)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "문의 상세", description = "질문 본문과 댓글(운영진 답변 여부 포함)")
    @GetMapping("/{articleId}")
    public ResponseEntity<Map<String, QnaQuestionDetailResponse>> getQuestion(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId) {
        return ResponseEntity.ok(Map.of("question", qnaService.findQuestion(siteId, categoryId, articleId)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "문의 답변 작성", description = "운영진 댓글로 저장하고 질문 작성자에게 알림을 보냅니다.")
    @PostMapping("/{articleId}/answers")
    public ResponseEntity<Map<String, QnaAnswerResponse>> answer(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId,
            @Valid @RequestBody CreateQnaAnswerRequest request) {
        return ResponseEntity.ok(Map.of("answer", qnaService.answer(siteId, categoryId, articleId, request.content())));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "문의 댓글 삭제")
    @DeleteMapping("/{articleId}/answers/{replyId}")
    public ResponseEntity<Void> deleteAnswer(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String replyId) {
        qnaService.deleteAnswer(siteId, categoryId, articleId, replyId);
        return ResponseEntity.noContent().build();
    }
}
