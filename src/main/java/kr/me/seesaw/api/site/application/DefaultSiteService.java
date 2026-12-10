package kr.me.seesaw.api.site.application;

import kr.me.seesaw.core.domain.notification.WebPushSubscriptionRepository;
import kr.me.seesaw.core.domain.notification.NotificationSubscriptionRepository;
import kr.me.seesaw.core.domain.notification.NotificationPreferenceRepository;
import kr.me.seesaw.core.domain.notification.NotificationRepository;
import kr.me.seesaw.core.domain.notification.NotificationDeliveryRepository;
import org.springframework.data.domain.Sort;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.api.site.SiteNotEmptyException;
import kr.me.seesaw.api.site.SiteService;
import kr.me.seesaw.api.site.dto.CreateSiteRequest;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.file.FileManager;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.site.SiteColor;
import kr.me.seesaw.api.site.SiteCreatedEvent;
import kr.me.seesaw.api.attachment.dto.AttachmentResponse;
import kr.me.seesaw.api.site.dto.SiteResponse;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.domain.staticpage.StaticPageRepository;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Transactional
@Service
@RequiredArgsConstructor
public class DefaultSiteService implements SiteService {

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private final SeesawApiProperties seesawApiProperties;

    private final SiteRepository siteRepository;
    private final CategoryRepository categoryRepository;
    private final RoleMappingRepository roleMappingRepository;
    private final NotificationDeliveryRepository notificationDeliveryRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository notificationPreferenceRepository;
    private final NotificationSubscriptionRepository notificationSubscriptionRepository;
    private final WebPushSubscriptionRepository webPushSubscriptionRepository;
    private final StaticPageRepository staticPageRepository;

    private final AttachmentRepository attachmentRepository;

    private final UserRepository userRepository;

    private final SystemAdministratorRepository systemAdministratorRepository;

    private final FileManager fileManager;

    private final PrincipalProvider principalProvider;

    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    @Override
    public SiteResponse getSiteById(String id) {
        logger.debug("사이트 상세 조회: id={}", id);
        Site site = siteRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다. id: " + id));
        SiteResponse response = new SiteResponse(site);
        attachmentRepository.findAllByReferenceIdIn(Collections.singletonList(id)).stream()
                .map(AttachmentResponse::new).forEach(response::addAttachment);
        return response;
    }

    @Transactional(readOnly = true)
    @Override
    public SiteResponse getSiteByDomainName(String domainName) {
        logger.debug("도메인명으로 사이트 조회: domainName={}", domainName);
        return siteRepository.findByDomainName(domainName)
                .map(SiteResponse::new)
                .orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다. domainName: " + domainName));
    }

    @Transactional(readOnly = true)
    @Override
    public List<SiteResponse> getOwnSites(String username) {
        logger.debug("소유 사이트 목록 조회: username={}", username);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다. username: " + username));

        logger.debug("계정 식별자로 roleMappingRepository.findAllByUserId로 계정에 매핑된 siteId 목록 추출");
        List<String> siteIds = user.getRoleMappings()
                .stream()
                .map(RoleMapping::getSite)
                .map(Site::getId)
                .toList();

        return siteRepository.findAllByIdIn(siteIds)
                .stream()
                .map(SiteResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public List<SiteResponse> getManageableSites(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        List<Site> sites;
        if (systemAdministratorRepository.existsByUserId(user.getId())) {
            sites = siteRepository.findAll();
        } else {
            List<String> siteIds = user.getRoleMappings().stream()
                    .filter(mapping -> mapping.getSite() != null && mapping.getRole() != null)
                    .filter(mapping -> "ROLE_MANAGER".equals(mapping.getRole().getName()) || "ROLE_STAFF".equals(mapping.getRole().getName()))
                    .map(mapping -> mapping.getSite().getId()).distinct().toList();
            sites = siteRepository.findAllByIdIn(siteIds);
        }
        if (sites.isEmpty()) return List.of();
        var profiles = attachmentRepository.findAllByReferenceIdIn(sites.stream().map(Site::getId).toList()).stream()
                .filter(attachment -> Attachment.Type.PROFILE.getPath().equals(attachment.getPathName()) || Attachment.Type.INLINE_IMAGE.getPath().equals(attachment.getPathName()))
                .collect(java.util.stream.Collectors.groupingBy(Attachment::getReferenceId));
        return sites.stream().map(site -> {
            SiteResponse response = new SiteResponse(site);
            profiles.getOrDefault(site.getId(), List.of()).stream().map(AttachmentResponse::new).forEach(response::addAttachment);
            return response;
        }).toList();
    }

    @Override
    public SiteResponse createSite(CreateSiteRequest command) throws IOException {
        logger.info("사이트 생성: command={}", command);
        String domainName = command.getDomainName().toLowerCase(java.util.Locale.ROOT);
        if (command.getName().length() > 255 || domainName.length() > 253 || !domainName.matches("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사이트 이름 또는 도메인 형식을 확인해 주세요.");
        }
        if (siteRepository.findByDomainName(domainName).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 도메인입니다.");
        }
        Site site = new Site();
        site.setName(command.getName());
        site.setDomainName(domainName);
        site.setDescription(command.getDescription());
        site.setDistributionCode(command.getDistributionCode());
        site.setSearchEngineExposed(command.isSearchEngineExposed());
        site.setImageExposed(command.isImageExposed());
        site.setThemeColor(SiteColor.themeOrDefault(command.getThemeColor()));
        site.setBackgroundColor(SiteColor.backgroundOrDefault(command.getBackgroundColor()));
        site.setTags(command.getTags());
        site.setAddress(command.getAddress());
        site.setContactNumber(command.getContactNumber());
        site.setIntro(command.getIntro());
        site.setContent(command.getContent());

        Site newSite = siteRepository.insert(site);

        Authentication authentication = principalProvider.getAuthentication();
        eventPublisher.publishEvent(new SiteCreatedEvent(newSite.getId(), authentication.getName()));

        SiteResponse siteModel = new SiteResponse(newSite);

        // 프로필 이미지
        if (command.hasProfileImage()) {
            // 쓰기
            Attachment attachment = new Attachment();
            attachment.setReferenceId(newSite.getId());
            attachment.setOriginalName(command.getProfileImage().getOriginalFilename());
            attachment.setName(UUID.randomUUID() + "_" + attachment.getOriginalName());
            attachment.setPathName(Attachment.Type.PROFILE.getPath());
            attachment.setMimeType(command.getProfileImage().getContentType());
            attachment.setSize(command.getProfileImage().getSize());

            writeFile(seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName(), command.getProfileImage().getBytes());

            // 영속화
            attachmentRepository.save(attachment);
            siteModel.addAttachment(new AttachmentResponse(attachment));
        }

        // 배경 이미지
        if (command.hasBackgroundImage()) {
            // 쓰기
            Attachment attachment = new Attachment();
            attachment.setReferenceId(newSite.getId());
            attachment.setOriginalName(command.getBackgroundImage().getOriginalFilename());
            attachment.setName(UUID.randomUUID() + "_" + attachment.getOriginalName());
            attachment.setPathName(Attachment.Type.BACKGROUND_IMAGE.getPath());
            attachment.setMimeType(command.getBackgroundImage().getContentType());
            attachment.setSize(command.getBackgroundImage().getSize());

            writeFile(seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName(), command.getBackgroundImage().getBytes());

            // 영속화
            attachmentRepository.save(attachment);
            siteModel.addAttachment(new AttachmentResponse(attachment));
        }
        return siteModel;
    }

    @Override
    public SiteResponse updateSite(String id, CreateSiteRequest command) throws IOException {
        logger.info("사이트 수정: id={}, command={}", id, command);
        Site site = siteRepository.getReferenceById(id);
        String domainName = command.getDomainName().toLowerCase(java.util.Locale.ROOT);
        if (command.getName().length() > 255 || domainName.length() > 253 || !domainName.matches("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사이트 이름 또는 도메인 형식을 확인해 주세요.");
        }
        if (siteRepository.findByDomainName(domainName).filter(existing -> !existing.getId().equals(id)).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 도메인입니다.");
        }
        site.setName(command.getName());
        site.setDomainName(domainName);
        site.setDescription(command.getDescription());
        site.setDistributionCode(command.getDistributionCode());
        site.setSearchEngineExposed(command.isSearchEngineExposed());
        site.setImageExposed(command.isImageExposed());
        site.setThemeColor(SiteColor.themeOrDefault(command.getThemeColor()));
        site.setBackgroundColor(SiteColor.backgroundOrDefault(command.getBackgroundColor()));
        site.setTags(command.getTags());
        site.setAddress(command.getAddress());
        site.setContactNumber(command.getContactNumber());
        site.setIntro(command.getIntro());
        site.setContent(command.getContent());

        siteRepository.update(site);
        SiteResponse siteModel = new SiteResponse(site);

        // 기존 파일 조회
        List<Attachment> attachments = attachmentRepository.findAllByReferenceIdIn(Collections.singletonList(site.getId()));

        // 프로필 이미지
        if (command.hasProfileImage()) {
            // 기존 첨부파일 제거
            List<Attachment> profileImages = attachments.stream().filter(attachment -> Attachment.Type.PROFILE.getPath().equals(attachment.getPathName()) || Attachment.Type.INLINE_IMAGE.getPath().equals(attachment.getPathName())).toList();
            attachmentRepository.deleteAllInBatch(profileImages);
            attachments.stream().map(attachment -> seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName()).forEach(fileManager::delete);

            // 쓰기
            Attachment attachment = new Attachment();
            attachment.setReferenceId(site.getId());
            attachment.setOriginalName(command.getProfileImage().getOriginalFilename());
            attachment.setName(UUID.randomUUID() + "_" + attachment.getOriginalName());
            attachment.setPathName(Attachment.Type.PROFILE.getPath());
            attachment.setMimeType(command.getProfileImage().getContentType());
            attachment.setSize(command.getProfileImage().getSize());

            writeFile(seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName(), command.getProfileImage().getBytes());

            // 영속화
            attachmentRepository.save(attachment);
            siteModel.addAttachment(new AttachmentResponse(attachment));
        }

        // 배경 이미지
        if (command.hasBackgroundImage()) {
            // 기존 첨부파일 제거
            List<Attachment> backgroundImages = attachments.stream().filter(attachment -> Attachment.Type.BACKGROUND_IMAGE.getPath().equals(attachment.getPathName())).toList();
            attachmentRepository.deleteAllInBatch(backgroundImages);
            attachments.stream().map(attachment -> seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName()).forEach(fileManager::delete);

            // 쓰기
            Attachment attachment = new Attachment();
            attachment.setReferenceId(site.getId());
            attachment.setOriginalName(command.getBackgroundImage().getOriginalFilename());
            attachment.setName(UUID.randomUUID() + "_" + attachment.getOriginalName());
            attachment.setPathName(Attachment.Type.BACKGROUND_IMAGE.getPath());
            attachment.setMimeType(command.getBackgroundImage().getContentType());
            attachment.setSize(command.getBackgroundImage().getSize());

            writeFile(seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName(), command.getBackgroundImage().getBytes());

            // 영속화
            attachmentRepository.save(attachment);
            siteModel.addAttachment(new AttachmentResponse(attachment));
        }
        return siteModel;
    }

    @Override
    public void deleteSite(String id) {
        logger.info("사이트 삭제: id={}", id);
        // 카테고리(게시글·일정 포함)는 먼저 정리해야 한다
        if (!categoryRepository.findAllBySiteId(id, Sort.unsorted()).isEmpty()) {
            throw new SiteNotEmptyException(id);
        }
        // 첨부파일 삭제
        List<Attachment> attachments = attachmentRepository.findAllByReferenceIdIn(Collections.singletonList(id));
        attachmentRepository.deleteAllInBatch(attachments);
        attachments.stream().map(attachment -> seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName()).forEach(fileManager::delete);

        // 저작물이 아닌 알림·구독 데이터는 FK 순서대로 함께 정리한다
        notificationDeliveryRepository.deleteAllByNotificationSiteId(id);
        notificationRepository.deleteAllBySiteId(id);
        notificationPreferenceRepository.deleteAllBySiteId(id);
        notificationSubscriptionRepository.deleteAllBySiteId(id);
        webPushSubscriptionRepository.deleteAllBySiteId(id);
        roleMappingRepository.deleteAllBySiteId(id);
        staticPageRepository.deleteAllBySiteId(id);
        siteRepository.deleteById(id);
    }

    private void writeFile(String pathname, byte[] bytes) {
        logger.info("파일 쓰기: pathname={}", pathname);
        try {
            fileManager.write(pathname, bytes);
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

}
