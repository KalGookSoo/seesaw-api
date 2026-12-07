package kr.me.seesaw.api.sign.application;

import kr.me.seesaw.api.sign.dto.ChangePasswordRequest;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.core.domain.token.BackofficeTokenStateRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class BackofficePasswordService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final BackofficeTokenStateRepository tokenStates;
    private final JwtTokenProvider tokenProvider;

    @Transactional(readOnly = true)
    public LocalDateTime getCredentialsExpiredDate(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new BadCredentialsException("인증이 만료되었습니다."))
                .getCredentialsExpiredDate();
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
