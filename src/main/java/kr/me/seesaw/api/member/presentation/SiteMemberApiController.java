package kr.me.seesaw.api.member.presentation;

import io.swagger.v3.oas.annotations.Operation;
import kr.me.seesaw.api.member.application.SiteMemberService;
import kr.me.seesaw.api.member.dto.SiteMemberResponse;
import kr.me.seesaw.api.security.SiteAuthorizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/members")
public class SiteMemberApiController {
    private final SiteMemberService members;
    private final SiteAuthorizationService siteAuthorization;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.canViewSiteMembers(#siteId)")
    @GetMapping
    @Operation(summary = "사이트 가입 회원 조회")
    public SiteMemberPage findAll(@RequestParam String siteId, @RequestParam(defaultValue = "") String keyword,
                                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        if (siteId.isBlank() || keyword.length() > 100 || page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "검색 조건을 확인해 주세요.");
        Page<SiteMemberResponse> result = members.findAll(siteId, keyword.strip(), PageRequest.of(page, size, Sort.by("username", "id")));
        return new SiteMemberPage(result.getContent(), result.getNumber(), result.getTotalPages(), result.getTotalElements(), siteAuthorization.hasManagerRoleForSite(siteId), siteAuthorization.isSystemAdministrator());
    }
    public record SiteMemberPage(List<SiteMemberResponse> members, int page, int totalPages, long totalElements, boolean canManageStaff, boolean canManageManager) {}
}
