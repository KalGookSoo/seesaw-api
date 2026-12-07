package kr.me.seesaw.api.sign.presentation;

import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@DirtiesContext
class PasswordRefreshRaceTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired kr.me.seesaw.core.domain.token.BackofficeTokenStateRepository states;
    @Autowired TransactionTemplate transactions;
    @Autowired kr.me.seesaw.api.sign.application.BackofficePasswordService passwordService;

    @Test
    void 변경_트랜잭션과_경합한_이전_refresh는_새_버전을_발급받지_못한다() throws Exception {
        var user = transactions.execute(status -> users.findByUsername("user").orElseThrow());
        transactions.executeWithoutResult(status -> states.save(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId())));
        var oldToken = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER"));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch started = new CountDownLatch(1);
        try {
            Future<Integer> result = transactions.execute(status -> {
                var locked = users.findByUsernameForUpdate("user").orElseThrow();
                Future<Integer> refresh = executor.submit(() -> {
                    started.countDown();
                    return mvc.perform(post("/api/backoffice/token/refresh").header("Origin", "http://localhost:5173").header("X-Seesaw-Client", "backoffice")
                            .cookie(new jakarta.servlet.http.Cookie("SEESAW_BACKOFFICE_REFRESH_TOKEN", oldToken.refreshToken()))).andReturn().getResponse().getStatus();
                });
                try {
                    if (!started.await(2, TimeUnit.SECONDS)) throw new AssertionError("refresh 시작 실패");
                    try { refresh.get(300, TimeUnit.MILLISECONDS); throw new AssertionError("refresh가 잠금을 기다리지 않았습니다"); }
                    catch (TimeoutException expected) { /* 변경 트랜잭션 종료까지 대기 */ }
                    locked.changePassword(encoder.encode("next-pass"));
                    states.findByUserId(locked.getId()).orElseThrow().invalidate();
                    return refresh;
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
                catch (ExecutionException e) { throw new AssertionError(e); }
            });
            assertThat(result.get(5, TimeUnit.SECONDS)).isEqualTo(401);
        } finally { executor.shutdownNow(); }
    }
    @Test
    void 관리자_세션종료와_패스워드_재발급이_동시에_발생해도_버전_증가를_잃지_않는다() throws Exception {
        var user = transactions.execute(status -> users.findByUsername("manager").orElseThrow());
        transactions.executeWithoutResult(status -> states.save(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId())));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> invalidate = executor.submit(() -> { start.await(); passwordService.invalidateSessions(user.getId()); return null; });
            Future<?> issue = executor.submit(() -> { start.await(); passwordService.issueTemporaryPassword(user.getId()); return null; });
            start.countDown();
            invalidate.get(10, TimeUnit.SECONDS);
            issue.get(10, TimeUnit.SECONDS);
            long version = transactions.execute(status -> states.findByUserId(user.getId()).orElseThrow().getTokenVersion());
            assertThat(version).isEqualTo(2);
        } finally { executor.shutdownNow(); }
    }

    @Test
    void 만료일_연장과_세션_종료가_경합해도_토큰_버전이_모두_증가한다() throws Exception {
        var user = transactions.execute(status -> users.findByUsername("admin").orElseThrow());
        transactions.executeWithoutResult(status -> {
            var locked = users.findByUsernameForUpdate("admin").orElseThrow();
            locked.setPassword(encoder.encode("temporary-password"));
            states.save(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId()));
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> extend = executor.submit(() -> { start.await(); passwordService.extendPasswordExpiry(user.getId()); return null; });
            Future<?> invalidate = executor.submit(() -> { start.await(); passwordService.invalidateSessions(user.getId()); return null; });
            start.countDown();
            extend.get(10, TimeUnit.SECONDS);
            invalidate.get(10, TimeUnit.SECONDS);
            long version = transactions.execute(status -> states.findByUserId(user.getId()).orElseThrow().getTokenVersion());
            assertThat(version).isEqualTo(2);
        } finally { executor.shutdownNow(); }
    }

}
