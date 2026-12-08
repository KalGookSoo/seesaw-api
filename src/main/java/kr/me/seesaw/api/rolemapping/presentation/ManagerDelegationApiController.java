package kr.me.seesaw.api.rolemapping.presentation;

import io.swagger.v3.oas.annotations.Operation;
import kr.me.seesaw.api.rolemapping.application.ManagerDelegationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/members/{userId}/manager")
public class ManagerDelegationApiController {
    private final ManagerDelegationService managers;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @PutMapping
    @Operation(summary = "사이트 회원에게 관리자 역할 부여")
    public ResponseEntity<Void> grant(@PathVariable String siteId, @PathVariable String userId, Authentication actor) {
        managers.grant(siteId, userId, actor.getName());
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @DeleteMapping
    @Operation(summary = "사이트 회원의 관리자 역할 회수")
    public ResponseEntity<Void> revoke(@PathVariable String siteId, @PathVariable String userId, Authentication actor) {
        managers.revoke(siteId, userId, actor.getName());
        return ResponseEntity.noContent().build();
    }
}
