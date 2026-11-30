package kr.me.seesaw.api.site.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.site.SiteContext;
import kr.me.seesaw.api.site.dto.CreateSiteRequest;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import kr.me.seesaw.api.site.dto.SiteResponse;
import kr.me.seesaw.api.site.SiteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/sites")
public class SiteApiController {

    private final SiteService siteService;

    private final SiteContext siteContext;

    private final PrincipalProvider principalProvider;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasAnyRole('ADMIN', 'MANAGER')")
    @GetMapping
    public ResponseEntity<List<SiteResponse>> getOwnSites() {
        String username = principalProvider.getAuthentication().getName();
        List<SiteResponse> sites = siteService.getOwnSites(username);
        return ResponseEntity.ok(sites);
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    public ResponseEntity<SiteResponse> createSite(@Valid CreateSiteRequest command) throws IOException {
        SiteResponse site = siteService.createSite(command);
        return ResponseEntity.ok(site);
    }

    @PreAuthorize("@siteAuthorizationService.hasManagerRoleForSite(#id)")
    @GetMapping("/{id}")
    public ResponseEntity<SiteResponse> getSiteById(@PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id) {
        SiteResponse site = siteService.getSiteById(id);
        return ResponseEntity.ok(site);
    }

    @GetMapping("/by-domain/{domainName}")
    public ResponseEntity<SiteResponse> getSiteByDomainName(@PathVariable("domainName") @NotBlank String domainName) {
        SiteResponse site = siteService.getSiteByDomainName(domainName);
        return ResponseEntity.ok(site);
    }

    @GetMapping("/by-domain/{domainName}/context")
    public ResponseEntity<SiteResponse> getSiteContext(@PathVariable("domainName") @NotBlank String domainName) {
        SiteResponse site = siteContext.getSiteContext(domainName);
        return ResponseEntity.ok(site);
    }

    @PreAuthorize("@siteAuthorizationService.hasManagerRoleForSite(#id)")
    @PostMapping("/{id}")
    public ResponseEntity<SiteResponse> updateSite(@PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id, @Valid CreateSiteRequest command) throws IOException {
        SiteResponse site = siteService.updateSite(id, command);
        return ResponseEntity.ok(site);
    }

    @PreAuthorize("@siteAuthorizationService.hasManagerRoleForSite(#id)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSite(@PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id) {
        siteService.deleteSite(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

}
