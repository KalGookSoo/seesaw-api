package kr.me.seesaw.api.user.presentation;

import kr.me.seesaw.api.user.application.AccountService;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.web.bind.annotation.PostMapping;
import kr.me.seesaw.api.user.dto.AccountListResponse;
import kr.me.seesaw.api.user.dto.AccountDetailResponse;
import kr.me.seesaw.api.user.dto.AccountSiteResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/accounts")
@Tag(name = "백오피스 계정", description = "최고관리자 계정 조회")
public class AccountApiController {
    private final AccountService accounts;
    private final BackofficePasswordService passwords;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @GetMapping("/{id}/sites")
    @Operation(summary = "계정에 연결된 사이트와 역할 조회")
    public List<AccountSiteResponse> findSites(@PathVariable String id) {
        return accounts.findSites(id);
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @PostMapping("/{id}/temporary-password")
    @Operation(summary = "임시 패스워드 발급")
    public ResponseEntity<BackofficePasswordService.IssuedPassword> issueTemporaryPassword(@PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(passwords.issueTemporaryPassword(id));
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @PostMapping("/{id}/password-expiration/extend")
    @Operation(summary = "패스워드 만료일을 현재 시점부터 6개월로 설정")
    public ResponseEntity<PasswordExpiryResponse> extendPasswordExpiry(@PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PasswordExpiryResponse(passwords.extendPasswordExpiry(id)));
    }

    public record PasswordExpiryResponse(LocalDateTime expiresAt) {}

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @PostMapping("/{id}/sessions/invalidate")
    @Operation(summary = "계정의 모든 백오피스 세션 종료")
    public ResponseEntity<Void> invalidateSessions(@PathVariable String id) {
        passwords.invalidateSessions(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @GetMapping("/{id}")
    @Operation(summary = "계정 상세 조회", description = "최고관리자에게 계정 상태와 인증 정보를 반환합니다.")
    public AccountDetailResponse find(@PathVariable String id) {
        return accounts.find(id);
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and hasRole('ADMIN')")
    @GetMapping
    @Operation(summary = "계정 목록 조회", description = "최고관리자에게 검색·정렬·페이지 단위 계정 목록을 반환합니다.")
    public AccountPage findAll(@RequestParam(defaultValue = "all") String field,
                               @RequestParam(defaultValue = "") String keyword,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "10") int size,
                               @RequestParam(defaultValue = "recent") String order) {
        if (!Set.of("all", "username", "name", "email").contains(field) || keyword.length() > 100 || page < 0 || size < 1 || size > 100 || (from != null && to != null && from.isAfter(to)) || LocalDate.MAX.equals(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "검색 조건을 확인해 주세요.");
        }
        Sort sort = switch (order) {
            case "recent" -> Sort.by(Sort.Direction.DESC, "createdDate", "id");
            case "oldest" -> Sort.by(Sort.Direction.ASC, "createdDate", "id");
            case "name" -> Sort.by(Sort.Direction.ASC, "name", "id");
            case "nameDesc" -> Sort.by(Sort.Direction.DESC, "name", "id");
            case "id" -> Sort.by(Sort.Direction.ASC, "username", "id");
            case "idDesc" -> Sort.by(Sort.Direction.DESC, "username", "id");
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "정렬 조건을 확인해 주세요.");
        };
        Page<AccountListResponse> result = accounts.findAll(field, keyword.strip(), from == null ? null : from.atStartOfDay(), to == null ? null : to.plusDays(1).atStartOfDay(), PageRequest.of(page, size, sort));
        return new AccountPage(result.getContent(), result.getNumber(), result.getTotalPages(), result.getTotalElements());
    }

    public record AccountPage(List<AccountListResponse> accounts, int page, int totalPages, long totalElements) {}
}
