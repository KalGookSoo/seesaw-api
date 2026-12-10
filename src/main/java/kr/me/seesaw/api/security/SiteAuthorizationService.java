package kr.me.seesaw.api.security;

import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.event.EventRepository;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service("siteAuthorizationService")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SiteAuthorizationService {

    private final PrincipalProvider principalProvider;
    private final UserRepository userRepository;
    private final RoleMappingRepository roleMappingRepository;
    private final CategoryRepository categoryRepository;
    private final ArticleRepository articleRepository;
    private final SiteRepository siteRepository;
    private final AttachmentRepository attachmentRepository;
    private final ReplyRepository replyRepository;
    private final EventRepository eventRepository;
    private final SystemAdministratorRepository systemAdministratorRepository;

    public boolean hasRoleForSite(String siteId) {
        return hasRoleForSite(siteId, List.of(RoleName.ROLE_USER, RoleName.ROLE_MANAGER));
    }

    public boolean canViewSiteMembers(String siteId) {
        return hasRoleForSite(siteId, List.of(RoleName.ROLE_MANAGER, RoleName.ROLE_STAFF));
    }

    public boolean isSystemAdministrator() {
        Authentication auth = principalProvider.getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a -> JwtTokenProvider.BACKOFFICE_PURPOSE_AUTHORITY.equals(a.getAuthority())) || auth.getAuthorities().stream().noneMatch(a -> RoleName.ROLE_ADMIN.name().equals(a.getAuthority()))) return false;
        return userRepository.findByUsername(auth.getName()).map(user -> systemAdministratorRepository.existsByUserId(user.getId())).orElse(false);
    }

    public boolean hasManagerRoleForSite(String siteId) {
        return hasRoleForSite(siteId, List.of(RoleName.ROLE_MANAGER));
    }

    public boolean isMemberOfSite(String siteId) {
        return hasRoleForSite(siteId, List.of(RoleName.ROLE_USER));
    }

    /**
     * 사이트의 MANAGER·STAFF와 시스템 관리자를 운영진으로 판정한다.
     * 웹 토큰에는 ROLE_ADMIN이 담기지 않으므로, 웹 토큰의 시스템 관리자는 토큰에 묶인 사이트의 운영진으로 본다.
     */
    public boolean isOperatorOfSite(String siteId) {
        return hasRoleForSite(siteId, List.of(RoleName.ROLE_MANAGER, RoleName.ROLE_STAFF), true);
    }

    public boolean hasManagerRoleForCategory(String categoryId) {
        return categoryRepository.findById(categoryId)
                .map(Category::getSiteId)
                .map(this::hasManagerRoleForSite)
                .orElse(false);
    }

    /**
     * 콘텐츠 운영(다른 회원 콘텐츠 수정·삭제·이동)은 해당 사이트의 MANAGER·STAFF와 시스템 관리자에게 허용한다.
     */
    public boolean isOperatorForCategory(String categoryId) {
        return categoryRepository.findById(categoryId)
                .map(Category::getSiteId)
                .map(this::isOperatorOfSite)
                .orElse(false);
    }

    public boolean isOperatorForArticle(String articleId) {
        return articleRepository.findById(articleId)
                .map(Article::getCategoryId)
                .map(this::isOperatorForCategory)
                .orElse(false);
    }

    public boolean isOperatorForAllArticles(Collection<String> articleIds) {
        return articleIds != null && articleIds.stream().allMatch(this::isOperatorForArticle);
    }

    public boolean isOperatorForReply(String replyId) {
        return replyRepository.findById(replyId)
                .map(reply -> reply.getArticle().getCategoryId())
                .map(this::isOperatorForCategory)
                .orElse(false);
    }

    public boolean isOperatorForAttachment(String attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .map(kr.me.seesaw.core.domain.attachment.Attachment::getReferenceId)
                .map(this::isOperatorForArticle)
                .orElse(false);
    }

    public boolean isOperatorForEvent(String eventId) {
        return eventRepository.findById(eventId)
                .map(event -> event.getArticle().getCategoryId())
                .map(this::isOperatorForCategory)
                .orElse(false);
    }

    /**
     * 웹 토큰이면 토큰에 묶인 사이트가 게시글의 사이트와 같은지 확인한다.
     * 백오피스 토큰은 사이트에 묶이지 않으므로 기존 소유자 검사만 따른다.
     */
    public boolean isTokenSiteForArticle(String articleId) {
        return isTokenSite(articleRepository.findById(articleId)
                .map(Article::getCategoryId)
                .flatMap(categoryRepository::findById)
                .map(Category::getSiteId));
    }

    public boolean isTokenSiteForReply(String replyId) {
        return isTokenSite(replyRepository.findById(replyId)
                .map(reply -> reply.getArticle().getCategoryId())
                .flatMap(categoryRepository::findById)
                .map(Category::getSiteId));
    }

    public boolean isTokenSiteForAttachment(String attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .map(kr.me.seesaw.core.domain.attachment.Attachment::getReferenceId)
                .map(this::isTokenSiteForArticle)
                .orElse(false);
    }

    public boolean isTokenSiteForEvent(String eventId) {
        return isTokenSite(eventRepository.findById(eventId)
                .map(event -> event.getArticle().getCategoryId())
                .flatMap(categoryRepository::findById)
                .map(Category::getSiteId));
    }

    private boolean isTokenSite(Optional<String> siteId) {
        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        boolean webToken = authentication.getAuthorities().stream()
                .anyMatch(authority -> JwtTokenProvider.WEB_PURPOSE_AUTHORITY.equals(authority.getAuthority()));
        return !webToken || siteId.map(id -> id.equals(authentication.getDetails())).orElse(false);
    }

    private boolean hasRoleForSite(String siteId, Collection<RoleName> roleNames) {
        return hasRoleForSite(siteId, roleNames, false);
    }

    private boolean hasRoleForSite(String siteId, Collection<RoleName> roleNames, boolean webSystemAdministratorAllowed) {
        if (siteId == null || siteRepository.findById(siteId).isEmpty()) {
            return false;
        }

        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        boolean webToken = authentication.getAuthorities().stream()
                .anyMatch(authority -> JwtTokenProvider.WEB_PURPOSE_AUTHORITY.equals(authority.getAuthority()));
        if (webToken && !siteId.equals(authentication.getDetails())) {
            return false;
        }

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return false;
        }

        boolean systemAdministratorClaimed = webToken
                ? webSystemAdministratorAllowed
                : authentication.getAuthorities().stream().anyMatch(authority -> RoleName.ROLE_ADMIN.name().equals(authority.getAuthority()));
        if (systemAdministratorClaimed && systemAdministratorRepository.existsByUserId(user.getId())) {
            return true;
        }

        return roleMappingRepository.findAllByUserIdAndSiteId(user.getId(), siteId)
                .stream()
                .map(RoleMapping::getRole)
                .filter(Objects::nonNull)
                .anyMatch(role -> roleNames.stream().anyMatch(role::has));
    }
}
