package kr.me.seesaw.api.sign.application;

import kr.me.seesaw.api.sign.dto.ChangePasswordRequest;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.core.domain.token.BackofficeTokenStateRepository;
import kr.me.seesaw.core.domain.token.BackofficeTokenState;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.NoSuchElementException;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;


@Service
@RequiredArgsConstructor
public class BackofficePasswordService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final BackofficeTokenStateRepository tokenStates;
    private final JwtTokenProvider tokenProvider;

    @Transactional
    public IssuedPassword issueTemporaryPassword(String id) {
        User user = users.findByIdForUpdate(id).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        String password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime expiresAt = LocalDateTime.now().plusMonths(1);
        user.issueTemporaryPassword(passwordEncoder.encode(password), expiresAt);
        var state = tokenStates.findByUserId(id).orElseGet(() -> tokenStates.save(new BackofficeTokenState(id)));
        state.invalidate();
        return new IssuedPassword(password, expiresAt);
    }

    public record IssuedPassword(String password, LocalDateTime expiresAt) {
        @Override
        public String toString() { return "IssuedPassword[password=<redacted>, expiresAt=" + expiresAt + "]"; }
    }

    @Transactional
    public LocalDateTime extendPasswordExpiry(String id) {
        User user = users.findByIdForUpdate(id).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "패스워드가 설정되지 않았습니다. 임시 패스워드를 발급해 주세요.");
        }
        LocalDateTime expiresAt = LocalDateTime.now().plusMonths(6);
        user.setCredentialsExpiredDate(expiresAt);
        var state = tokenStates.findByUserId(id).orElseGet(() -> tokenStates.save(new BackofficeTokenState(id)));
        state.invalidate();
        return expiresAt;
    }

    @Transactional
    public void extendOwnPasswordExpiry(String username, long tokenVersion, String currentPassword) {
        User user = users.findByUsernameForUpdate(username)
                .orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        var state = tokenStates.findByUserId(user.getId()).orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        if (state.getTokenVersion() != tokenVersion) throw new BadCredentialsException("인증이 만료되었습니다.");
        if (user.getPassword() == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "현재 패스워드를 확인해 주세요.");
        }
        user.setCredentialsExpiredDate(LocalDateTime.now().plusMonths(6));
        state.invalidate();
    }

    @Transactional
    public void invalidateSessions(String id) {
        users.findByIdForUpdate(id).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        var state = tokenStates.findByUserId(id).orElseGet(() -> tokenStates.save(new BackofficeTokenState(id)));
        state.invalidate();
    }

    @Transactional
    public void changePassword(String username, long tokenVersion, ChangePasswordRequest request) {
        User user = users.findByUsernameForUpdate(username)
                .orElseThrow(() -> new BadCredentialsException("인증 정보를 확인해 주세요."));
        var state = tokenStates.findByUserId(user.getId()).orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        if (state.getTokenVersion() != tokenVersion) throw new BadCredentialsException("인증이 만료되었습니다.");
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadCredentialsException("현재 패스워드를 확인해 주세요.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        state.invalidate();
    }

    @Transactional
    public void signOut(String refreshToken) {
        var context = tokenProvider.validateRefreshToken(refreshToken);
        if (context.purpose() != JwtTokenProvider.Purpose.BACKOFFICE) throw new BadCredentialsException("토큰 용도가 올바르지 않습니다.");
        User user = users.findByUsernameForUpdate(context.username()).orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        var state = tokenStates.findByUserId(user.getId()).orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        if (state.getTokenVersion() != context.backofficeTokenVersion()) throw new BadCredentialsException("인증이 만료되었습니다.");
        state.invalidate();
    }

    @Transactional(readOnly = true)
    public void validateVersion(String username, long version) {
        User user = users.findByUsername(username)
                .orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        var state = tokenStates.findByUserId(user.getId()).orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."));
        if (state.getTokenVersion() != version) throw new BadCredentialsException("인증이 만료되었습니다.");
    }
}
