package kr.me.seesaw.api.helpdesk.presentation;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.attachment.AttachmentService;
import kr.me.seesaw.api.helpdesk.HelpdeskTicketService;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketDetailResponse;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketResponse;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 백오피스 문의·신고 조회. 사이트 문의·신고는 사이트 운영진, 비즈니스 문의는 최고관리자만 본다.
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice")
public class BackofficeHelpdeskTicketApiController {

    private static final String OPERATOR = "hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.isOperatorOfSite(#siteId)";
    private static final String ADMINISTRATOR = "@siteAuthorizationService.isSystemAdministrator()";

    private final HelpdeskTicketService helpdeskTicketService;
    private final AttachmentService attachmentService;

    @PreAuthorize(OPERATOR)
    @Operation(summary = "사이트 문의·신고 목록", description = "최신순. type=INQUIRY(1:1 문의)·REPORT(신고), 생략하면 전체")
    @GetMapping("/sites/{siteId}/helpdesk-tickets")
    public PagedModel<HelpdeskTicketResponse> getTickets(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @RequestParam(required = false) HelpdeskTicketType type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(helpdeskTicketService.findAllBySite(siteId, type, newest(page, size)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "사이트 문의·신고 상세")
    @GetMapping("/sites/{siteId}/helpdesk-tickets/{ticketId}")
    public ResponseEntity<Map<String, HelpdeskTicketDetailResponse>> getTicket(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String ticketId) {
        return ResponseEntity.ok(Map.of("ticket", helpdeskTicketService.findBySite(siteId, ticketId)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "사이트 문의·신고 첨부파일 원본")
    @GetMapping("/sites/{siteId}/helpdesk-tickets/{ticketId}/attachments/{attachmentId}")
    public ResponseEntity<Resource> getTicketAttachment(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String ticketId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String attachmentId) {
        return toResource(helpdeskTicketService.findAttachmentBySite(siteId, ticketId, attachmentId));
    }

    @PreAuthorize(ADMINISTRATOR)
    @Operation(summary = "비즈니스 문의 목록", description = "최신순. 최고관리자 전용")
    @GetMapping("/business-inquiries")
    public PagedModel<HelpdeskTicketResponse> getBusinessInquiries(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(helpdeskTicketService.findAllBusinessInquiries(newest(page, size)));
    }

    @PreAuthorize(ADMINISTRATOR)
    @Operation(summary = "비즈니스 문의 상세", description = "최고관리자 전용")
    @GetMapping("/business-inquiries/{ticketId}")
    public ResponseEntity<Map<String, HelpdeskTicketDetailResponse>> getBusinessInquiry(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String ticketId) {
        return ResponseEntity.ok(Map.of("ticket", helpdeskTicketService.findBusinessInquiry(ticketId)));
    }

    @PreAuthorize(ADMINISTRATOR)
    @Operation(summary = "비즈니스 문의 첨부파일 원본", description = "최고관리자 전용")
    @GetMapping("/business-inquiries/{ticketId}/attachments/{attachmentId}")
    public ResponseEntity<Resource> getBusinessInquiryAttachment(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String ticketId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String attachmentId) {
        return toResource(helpdeskTicketService.findBusinessInquiryAttachment(ticketId, attachmentId));
    }

    private Pageable newest(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdDate"), Sort.Order.asc("id")));
    }

    /** 본문 이미지·동영상만 원래 형식으로 보여주고 첨부파일은 내려받게 한다. Range 요청은 Spring이 처리한다. */
    private ResponseEntity<Resource> toResource(Attachment attachment) {
        boolean inline = attachment.isInlineImage() || attachment.isInlineVideo();
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(attachment.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(inline ? MediaType.parseMediaType(attachment.getMimeType()) : MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(attachmentService.getAbsolutePath(attachment.getPathName(), attachment.getName())));
    }

}
