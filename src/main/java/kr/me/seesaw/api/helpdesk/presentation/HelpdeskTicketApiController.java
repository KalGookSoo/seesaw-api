package kr.me.seesaw.api.helpdesk.presentation;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import kr.me.seesaw.api.helpdesk.HelpdeskTicketService;
import kr.me.seesaw.api.helpdesk.dto.CreateBusinessInquiryRequest;
import kr.me.seesaw.api.helpdesk.dto.CreateHelpdeskTicketRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
public class HelpdeskTicketApiController {

    private final HelpdeskTicketService helpdeskTicketService;

    @PreAuthorize("isAuthenticated() and @siteAuthorizationService.hasRoleForSite(#request.siteId)")
    @Operation(summary = "사이트 문의·신고 접수", description = "로그인한 사이트 회원의 1:1 문의와 신고를 저장하고 운영 메일함에 알립니다.")
    @PostMapping("/api/helpdesk-tickets")
    public ResponseEntity<Void> create(@Valid @ModelAttribute CreateHelpdeskTicketRequest request) {
        helpdeskTicketService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(summary = "비즈니스 문의 접수", description = "로그인 없이 접수합니다. 같은 IP는 한 시간에 5건까지 접수할 수 있습니다.")
    @PostMapping("/api/business-inquiries")
    public ResponseEntity<Void> createBusinessInquiry(@Valid @ModelAttribute CreateBusinessInquiryRequest request) {
        helpdeskTicketService.createBusinessInquiry(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

}
