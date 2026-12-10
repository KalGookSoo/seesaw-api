package kr.me.seesaw.api.staticpage.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.me.seesaw.api.staticpage.InvalidStaticPageContentException;
import kr.me.seesaw.api.staticpage.StaticPageService;
import kr.me.seesaw.api.staticpage.StaticPageSlugDuplicatedException;
import kr.me.seesaw.api.staticpage.dto.*;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.staticpage.StaticPage;
import kr.me.seesaw.core.domain.staticpage.StaticPageRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class DefaultStaticPageService implements StaticPageService {

    /** 템플릿 없이 만든 페이지의 빈 문서 */
    static final String EMPTY_DOCUMENT = "{\"type\":\"doc\",\"content\":[]}";

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private final StaticPageRepository staticPageRepository;
    private final SiteRepository siteRepository;
    private final CategoryRepository categoryRepository;
    private final StaticPageHtmlSanitizer sanitizer;
    private final PrincipalProvider principalProvider;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    @Override
    public List<StaticPageSummaryResponse> findAll(String siteId) {
        return staticPageRepository.findAllBySiteId(siteId).stream()
                .map(StaticPageSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public StaticPageResponse find(String siteId, String pageId) {
        return StaticPageResponse.from(getPage(siteId, pageId));
    }

    @Transactional
    @Override
    public StaticPageResponse create(String siteId, CreateStaticPageRequest request) {
        logger.info("정적 페이지 생성: siteId={}, slug={}", siteId, request.slug());
        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다. siteId: " + siteId));
        if (staticPageRepository.existsBySiteIdAndSlug(siteId, request.slug())) {
            throw new StaticPageSlugDuplicatedException(siteId, request.slug());
        }
        String draftJson = request.draftJson() == null || request.draftJson().isBlank() ? EMPTY_DOCUMENT : request.draftJson();
        validateDocument(draftJson);
        StaticPage page = staticPageRepository.save(StaticPage.create(site, request.slug(), request.title().trim(), draftJson));
        staticPageRepository.flush();
        return StaticPageResponse.from(page);
    }

    @Transactional
    @Override
    public StaticPageResponse update(String siteId, String pageId, UpdateStaticPageRequest request) {
        logger.info("정적 페이지 설정 수정: siteId={}, pageId={}", siteId, pageId);
        StaticPage page = getPage(siteId, pageId);
        if (!page.getSlug().equals(request.slug()) && staticPageRepository.existsBySiteIdAndSlug(siteId, request.slug())) {
            throw new StaticPageSlugDuplicatedException(siteId, request.slug());
        }
        page.updateSettings(request.slug(), request.title().trim(), blankToNull(request.metaDescription()), blankToNull(request.ogImageUrl()));
        staticPageRepository.flush();
        return StaticPageResponse.from(page);
    }

    @Transactional
    @Override
    public StaticPageResponse saveDraft(String siteId, String pageId, SaveStaticPageDraftRequest request) {
        StaticPage page = getPage(siteId, pageId);
        validateDocument(request.draftJson());
        page.saveDraft(request.draftJson());
        staticPageRepository.flush();
        return StaticPageResponse.from(page);
    }

    @Transactional
    @Override
    public StaticPageResponse publish(String siteId, String pageId, PublishStaticPageRequest request) {
        logger.info("정적 페이지 게시: siteId={}, pageId={}", siteId, pageId);
        StaticPage page = getPage(siteId, pageId);
        validateDocument(request.json());
        page.publish(request.json(), sanitizer.sanitize(request.html()), currentUsername(), LocalDateTime.now());
        staticPageRepository.flush();
        return StaticPageResponse.from(page);
    }

    @Transactional
    @Override
    public StaticPageResponse unpublish(String siteId, String pageId) {
        logger.info("정적 페이지 게시 취소: siteId={}, pageId={}", siteId, pageId);
        StaticPage page = getPage(siteId, pageId);
        page.unpublish();
        staticPageRepository.flush();
        return StaticPageResponse.from(page);
    }

    @Transactional
    @Override
    public void delete(String siteId, String pageId) {
        logger.info("정적 페이지 삭제: siteId={}, pageId={}", siteId, pageId);
        StaticPage page = getPage(siteId, pageId);
        // 연결한 카테고리는 남기고 연결만 해제한다
        categoryRepository.findAllByStaticPageId(pageId).forEach(category -> category.setStaticPageId(null));
        staticPageRepository.delete(page);
    }

    @Transactional(readOnly = true)
    @Override
    public PublishedStaticPageResponse findPublished(String siteId, String slug) {
        return staticPageRepository.findBySiteIdAndSlug(siteId, slug)
                .filter(StaticPage::isPublished)
                .map(PublishedStaticPageResponse::from)
                .orElseThrow(() -> new NoSuchElementException("게시된 정적 페이지가 없습니다. slug: " + slug));
    }

    @Transactional(readOnly = true)
    @Override
    public PublishedStaticPageResponse findPublishedByCategory(String categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NoSuchElementException("카테고리를 찾을 수 없습니다. categoryId: " + categoryId));
        if (category.getStaticPageId() == null) {
            throw new NoSuchElementException("카테고리에 연결한 정적 페이지가 없습니다. categoryId: " + categoryId);
        }
        return staticPageRepository.findById(category.getStaticPageId())
                .filter(page -> page.belongsTo(category.getSiteId()))
                .filter(StaticPage::isPublished)
                .map(PublishedStaticPageResponse::from)
                .orElseThrow(() -> new NoSuchElementException("게시된 정적 페이지가 없습니다. categoryId: " + categoryId));
    }

    private StaticPage getPage(String siteId, String pageId) {
        return staticPageRepository.findById(pageId)
                .filter(page -> page.belongsTo(siteId))
                .orElseThrow(() -> new NoSuchElementException("해당 사이트의 정적 페이지를 찾을 수 없습니다. pageId: " + pageId));
    }

    /** 편집기 문서는 최상위 type이 doc인 JSON 객체여야 한다. */
    private void validateDocument(String json) {
        JsonNode node;
        try {
            node = objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new InvalidStaticPageContentException("문서 JSON을 해석할 수 없습니다.");
        }
        if (node == null || !node.isObject() || !"doc".equals(node.path("type").asText())) {
            throw new InvalidStaticPageContentException("문서 JSON의 최상위 type은 doc이어야 합니다.");
        }
    }

    private String currentUsername() {
        Authentication authentication = principalProvider.getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

}
