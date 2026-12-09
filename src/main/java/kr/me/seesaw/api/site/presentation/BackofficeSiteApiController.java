package kr.me.seesaw.api.site.presentation;

import jakarta.validation.Valid;
import kr.me.seesaw.api.site.SiteService;
import kr.me.seesaw.api.site.dto.CreateSiteRequest;
import kr.me.seesaw.api.site.dto.SiteResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites")
public class BackofficeSiteApiController {

    private final SiteService siteService;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @GetMapping("/{id}/details")
    public ResponseEntity<SiteResponse> getDetails(@PathVariable String id) {
        return ResponseEntity.ok(siteService.getSiteById(id));
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#id)")
    @PostMapping("/{id}")
    public ResponseEntity<SiteResponse> updateSite(@PathVariable String id, @Valid CreateSiteRequest command) throws IOException {
        if (command.hasProfileImage() || command.hasBackgroundImage()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "이미지 수정은 지원하지 않습니다.");
        }
        return ResponseEntity.ok(siteService.updateSite(id, command));
    }

    /** 시스템 관리자 또는 해당 사이트 MANAGER만 삭제한다. 카테고리가 남아 있으면 409로 거부한다. */
    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#id)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSite(@PathVariable String id) {
        siteService.deleteSite(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("isAuthenticated() and hasAuthority('TOKEN_PURPOSE_BACKOFFICE')")
    @PostMapping
    public ResponseEntity<SiteResponse> createSite(@Valid CreateSiteRequest command) throws IOException {
        return ResponseEntity.ok(siteService.createSite(command));
    }
}
