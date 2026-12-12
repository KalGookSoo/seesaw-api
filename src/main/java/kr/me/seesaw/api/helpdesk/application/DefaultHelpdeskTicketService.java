package kr.me.seesaw.api.helpdesk.application;

import kr.me.seesaw.api.article.application.ArticleHtmlSanitizer;
import kr.me.seesaw.api.attachment.AttachmentService;
import kr.me.seesaw.api.attachment.dto.CreateAttachmentRequest;
import kr.me.seesaw.api.helpdesk.HelpdeskTicketService;
import kr.me.seesaw.api.helpdesk.dto.CreateBusinessInquiryRequest;
import kr.me.seesaw.api.helpdesk.dto.CreateHelpdeskTicketRequest;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketDetailResponse;
import kr.me.seesaw.api.helpdesk.dto.HelpdeskTicketResponse;
import kr.me.seesaw.api.helpdesk.event.HelpdeskTicketCreatedEvent;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicket;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketRepository;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.support.audit.IpAddressExtractor;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.message.CmsMessageSource;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Transactional
@RequiredArgsConstructor
@Service
public class DefaultHelpdeskTicketService implements HelpdeskTicketService {

    private static final int BUSINESS_INQUIRIES_PER_HOUR = 5;

    private final HelpdeskTicketRepository helpdeskTicketRepository;
    private final AttachmentRepository attachmentRepository;
    private final AttachmentService attachmentService;
    private final SiteRepository siteRepository;
    private final UserRepository userRepository;
    private final PrincipalProvider principalProvider;
    private final IpAddressExtractor ipAddressExtractor;
    private final CmsMessageSource messageSource;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void create(CreateHelpdeskTicketRequest request) {
        User user = getAuthenticatedUser();
        Site site = siteRepository.findById(request.siteId())
                .orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다. siteId: " + request.siteId()));
        String authorName = StringUtils.hasText(user.getName()) ? user.getName() : user.getUsername();
        HelpdeskTicket ticket = HelpdeskTicket.ofSite(site, request.type(), singleLine(request.title()), request.content(), authorName, user.getEmail().toString());
        save(ticket, request.multipartFiles(), request.inlineImages(), request.inlineVideos());

        boolean report = request.type() == HelpdeskTicketType.REPORT;
        notifyByMail(ticket, messageSource.getMessage(report ? "label.report" : "label.inquiry"), site.getName(), report ? "mail/send_to_report" : "mail/send_to_helpdesk");
    }

    @Override
    public void createBusinessInquiry(CreateBusinessInquiryRequest request) {
        String ip = ipAddressExtractor.getCurrentIp();
        if (helpdeskTicketRepository.countByTypeAndCreatedIpAndCreatedDateAfter(HelpdeskTicketType.BUSINESS, ip, LocalDateTime.now().minusHours(1)) >= BUSINESS_INQUIRIES_PER_HOUR) {
            throw new TooManyInquiriesException(ip);
        }
        HelpdeskTicket ticket = HelpdeskTicket.ofBusiness(singleLine(request.title()), request.content(), singleLine(request.name()), request.email().trim());
        save(ticket, request.multipartFiles(), request.inlineImages(), request.inlineVideos());
        notifyByMail(ticket, messageSource.getMessage("label.business.inquiry"), ticket.getAuthorName(), "mail/send_to_helpdesk");
    }

    @Transactional(readOnly = true)
    @Override
    public Page<HelpdeskTicketResponse> findAllBySite(String siteId, HelpdeskTicketType type, Pageable pageable) {
        Page<HelpdeskTicket> tickets = type == null
                ? helpdeskTicketRepository.findAllBySiteId(siteId, pageable)
                : helpdeskTicketRepository.findAllBySiteIdAndType(siteId, type, pageable);
        return tickets.map(HelpdeskTicketResponse::from);
    }

    @Transactional(readOnly = true)
    @Override
    public HelpdeskTicketDetailResponse findBySite(String siteId, String ticketId) {
        return toDetail(requireSiteTicket(siteId, ticketId));
    }

    @Transactional(readOnly = true)
    @Override
    public Attachment findAttachmentBySite(String siteId, String ticketId, String attachmentId) {
        return requireAttachment(requireSiteTicket(siteId, ticketId), attachmentId);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<HelpdeskTicketResponse> findAllBusinessInquiries(Pageable pageable) {
        return helpdeskTicketRepository.findAllByType(HelpdeskTicketType.BUSINESS, pageable).map(HelpdeskTicketResponse::from);
    }

    @Transactional(readOnly = true)
    @Override
    public HelpdeskTicketDetailResponse findBusinessInquiry(String ticketId) {
        return toDetail(requireBusinessInquiry(ticketId));
    }

    @Transactional(readOnly = true)
    @Override
    public Attachment findBusinessInquiryAttachment(String ticketId, String attachmentId) {
        return requireAttachment(requireBusinessInquiry(ticketId), attachmentId);
    }

    /** 식별자를 먼저 만들고, 본문의 blob: 주소를 저장한 첨부파일 주소로 바꾼 뒤 정제한다. */
    private void save(HelpdeskTicket ticket, List<MultipartFile> files, List<MultipartFile> images, List<MultipartFile> videos) {
        helpdeskTicketRepository.save(ticket);
        Document document = Jsoup.parseBodyFragment(ticket.getContent());
        attachInline(ticket.getId(), document, "img[src^=blob:]", images, Attachment.Type.INLINE_IMAGE);
        attachInline(ticket.getId(), document, "video[src^=blob:]", videos, Attachment.Type.INLINE_VIDEO);
        files.forEach(file -> attachmentService.createAttachment(new CreateAttachmentRequest(ticket.getId(), Attachment.Type.ATTACHMENT, file)));
        ticket.changeContent(ArticleHtmlSanitizer.clean(document.body().html()));
    }

    private void attachInline(String ticketId, Document document, String selector, List<MultipartFile> files, Attachment.Type type) {
        Iterator<Element> elements = document.select(selector).iterator();
        for (MultipartFile file : files) {
            String id = attachmentService.createAttachment(new CreateAttachmentRequest(ticketId, type, file)).getId();
            if (elements.hasNext()) {
                elements.next().attr("src", "/api/attachments/" + id);
            }
        }
    }

    private void notifyByMail(HelpdeskTicket ticket, String label, String siteName, String viewName) {
        Map<String, String> values = Map.of(
                "from", ticket.getReplyEmail(),
                "siteName", siteName,
                "title", ticket.getTitle(),
                "content", Jsoup.parseBodyFragment(ticket.getContent()).body().wholeText().strip()
        );
        String subject = String.format("[%s][%s] %s", label, siteName, ticket.getTitle());
        eventPublisher.publishEvent(new HelpdeskTicketCreatedEvent(ticket.getId(), ticket.getReplyEmail(), subject, viewName, values));
    }

    private HelpdeskTicketDetailResponse toDetail(HelpdeskTicket ticket) {
        return HelpdeskTicketDetailResponse.from(ticket, attachmentRepository.findAllByReferenceIdIn(List.of(ticket.getId())));
    }

    private HelpdeskTicket requireSiteTicket(String siteId, String ticketId) {
        return helpdeskTicketRepository.findById(ticketId)
                .filter(ticket -> siteId.equals(ticket.getSiteId()))
                .orElseThrow(() -> new NoSuchElementException("사이트의 문의·신고를 찾을 수 없습니다. ticketId: " + ticketId));
    }

    private HelpdeskTicket requireBusinessInquiry(String ticketId) {
        return helpdeskTicketRepository.findById(ticketId)
                .filter(ticket -> ticket.getType() == HelpdeskTicketType.BUSINESS)
                .orElseThrow(() -> new NoSuchElementException("비즈니스 문의를 찾을 수 없습니다. ticketId: " + ticketId));
    }

    private Attachment requireAttachment(HelpdeskTicket ticket, String attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .filter(attachment -> ticket.getId().equals(attachment.getReferenceId()))
                .orElseThrow(() -> new NoSuchElementException("문의·신고의 첨부파일을 찾을 수 없습니다. attachmentId: " + attachmentId));
    }

    /** 메일 제목에 쓰는 값에서 줄바꿈 등 제어 문자를 없앤다. */
    private String singleLine(String value) {
        return value.replaceAll("\\p{Cntrl}+", " ").trim();
    }

    private User getAuthenticatedUser() {
        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("계정 정보를 찾을 수 없습니다.");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("계정 정보를 찾을 수 없습니다."));
    }

}
