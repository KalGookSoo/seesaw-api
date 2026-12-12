package kr.me.seesaw.api.helpdesk;

import kr.me.seesaw.api.helpdesk.dto.CreateBusinessInquiryRequest;
import kr.me.seesaw.api.helpdesk.dto.CreateHelpdeskTicketRequest;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketDetailResponse;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketResponse;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 1:1 문의·신고·비즈니스 문의 접수와 백오피스 조회. */
public interface HelpdeskTicketService {

    /** 로그인한 사이트 회원의 문의·신고를 저장하고 커밋 후 메일로 알린다. */
    void create(CreateHelpdeskTicketRequest request);

    /** 비로그인 비즈니스 문의를 저장하고 커밋 후 메일로 알린다. 같은 IP의 접수 건수를 제한한다. */
    void createBusinessInquiry(CreateBusinessInquiryRequest request);

    Page<HelpdeskTicketResponse> findAllBySite(String siteId, HelpdeskTicketType type, Pageable pageable);

    HelpdeskTicketDetailResponse findBySite(String siteId, String ticketId);

    Attachment findAttachmentBySite(String siteId, String ticketId, String attachmentId);

    Page<HelpdeskTicketResponse> findAllBusinessInquiries(Pageable pageable);

    HelpdeskTicketDetailResponse findBusinessInquiry(String ticketId);

    Attachment findBusinessInquiryAttachment(String ticketId, String attachmentId);

}
