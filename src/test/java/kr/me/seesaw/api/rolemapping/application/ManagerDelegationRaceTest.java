package kr.me.seesaw.api.rolemapping.application;

import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test") @Import(TestDataInitializerConfig.class) @SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:manager_delegation_race;MODE=PostgreSQL") @DirtiesContext
class ManagerDelegationRaceTest {
    @Autowired ManagerDelegationService managers;
    @Autowired UserRepository users;
    @Autowired SiteRepository sites;
    @Autowired RoleMappingRepository mappings;
    @Autowired TransactionTemplate transactions;

    @Test void 두_관리자를_동시에_회수해도_한_명은_남는다() throws Exception {
        String first = transactions.execute(s -> users.findByUsername("manager").orElseThrow().getId());
        String second = transactions.execute(s -> users.findByUsername("user").orElseThrow().getId());
        String site = transactions.execute(s -> sites.findByDomainName("test1.local").orElseThrow().getId());
        managers.grant(site, second, "admin");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<Boolean> a = () -> { start.await(); try { managers.revoke(site, first, "admin"); return true; } catch (ResponseStatusException ex) { return false; } };
            Callable<Boolean> b = () -> { start.await(); try { managers.revoke(site, second, "admin"); return true; } catch (ResponseStatusException ex) { return false; } };
            Future<Boolean> x = executor.submit(a), y = executor.submit(b); start.countDown();
            assertThat(List.of(x.get(10, TimeUnit.SECONDS), y.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
            long count = transactions.execute(s -> mappings.findAllBySiteIdAndRoleNameIn(site, List.of("ROLE_MANAGER")).size());
            assertThat(count).isEqualTo(1);
        } finally { executor.shutdownNow(); }
    }
}
