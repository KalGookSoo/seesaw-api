package kr.me.seesaw.api.rolemapping.presentation;

import io.swagger.v3.oas.annotations.Operation;
import kr.me.seesaw.api.rolemapping.application.StaffDelegationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/members/{userId}/staff")
public class StaffDelegationApiController {
    private final StaffDelegationService staff;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @PutMapping
    @Operation(summary = "사이트 회원에게 STAFF 역할 부여")
    public ResponseEntity<Void> grant(@PathVariable String siteId, @PathVariable String userId, Authentication actor) {
        staff.grant(siteId, userId, actor.getName());
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @DeleteMapping
    @Operation(summary = "사이트 회원의 STAFF 역할 회수")
    public ResponseEntity<Void> revoke(@PathVariable String siteId, @PathVariable String userId, Authentication actor) {
        staff.revoke(siteId, userId, actor.getName());
        return ResponseEntity.noContent().build();
    }
}
