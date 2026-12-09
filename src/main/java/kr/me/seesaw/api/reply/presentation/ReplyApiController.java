package kr.me.seesaw.api.reply.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.reply.dto.CreateReplyRequest;
import kr.me.seesaw.api.reply.dto.UpdateReplyRequest;
import kr.me.seesaw.core.support.message.CmsMessageSource;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import kr.me.seesaw.api.reply.dto.ReplyResponse;
import kr.me.seesaw.api.article.ArticleQueryService;
import kr.me.seesaw.api.reply.ReplyService;
import kr.me.seesaw.api.article.application.ContentReadGuard;
import kr.me.seesaw.framework.security.ResolveOptionalJwt;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Validated
@RestController
@RequestMapping("/api/replies")
public class ReplyApiController {

    private final CmsMessageSource messageSource;

    private final ArticleQueryService articleQueryService;

    private final ReplyService replyService;
    private final ContentReadGuard contentReadGuard;

    @ResolveOptionalJwt
    @GetMapping
    public ResponseEntity<Map<String, List<ReplyResponse>>> getRepliesByArticleId(@RequestParam("articleId") @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId) {
        contentReadGuard.requireArticle(articleId);
        List<ReplyResponse> replies = articleQueryService.getReplies(articleId);
        return ResponseEntity.ok(Map.of("replies", replies));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping(produces = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> create(@Valid CreateReplyRequest command) {
        contentReadGuard.requireArticle(command.getArticleId());
        replyService.create(command);
        String message = messageSource.getMessage("command.success.create");
        return ResponseEntity.ok(message);
    }

    @PreAuthorize("@siteAuthorizationService.isTokenSiteForReply(#id) and @replyPermissionService.isOwner(#id)")
    @PostMapping(value = "/{id}", produces = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> update(@PathVariable("id") @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id, @Valid UpdateReplyRequest command) {
        contentReadGuard.requireReply(id);
        replyService.update(id, command);
        String message = messageSource.getMessage("command.success.update");
        return ResponseEntity.ok(message);
    }

    @PreAuthorize("@siteAuthorizationService.hasManagerRoleForReply(#id) or (@siteAuthorizationService.isTokenSiteForReply(#id) and @replyPermissionService.isOwner(#id))")
    @DeleteMapping("/{id}")
    public ResponseEntity<String> delete(@PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id) {
        contentReadGuard.requireReply(id);
        replyService.delete(id);
        String message = messageSource.getMessage("command.success.delete");
        return ResponseEntity.ok(message);
    }

}
