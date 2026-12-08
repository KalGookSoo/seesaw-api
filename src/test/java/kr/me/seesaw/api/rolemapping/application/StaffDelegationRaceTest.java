package kr.me.seesaw.api.rolemapping.application;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.role.Role;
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
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test") @Import(TestDataInitializerConfig.class) @SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:staff_delegation_race;MODE=PostgreSQL") @DirtiesContext
class StaffDelegationRaceTest {
    @Autowired StaffDelegationService staff;
    @Autowired UserRepository users;
    @Autowired SiteRepository sites;
    @Autowired RoleMappingRepository mappings;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager em;

    @Test void 동시에_같은_회원에게_부여해도_중복되지_않는다() throws Exception {
        String userId = transactions.execute(s -> users.findByUsername("user").orElseThrow().getId());
        String siteId = transactions.execute(s -> sites.findByDomainName("test1.local").orElseThrow().getId());
        transactions.executeWithoutResult(s -> { if (em.createQuery("select r from Role r where r.name='ROLE_STAFF'", Role.class).getResultList().isEmpty()) { Role role = new Role(); role.setName("ROLE_STAFF"); role.setAlias("스태프"); em.persist(role); } });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> { start.await(); staff.grant(siteId, userId, "manager"); return null; });
            Future<?> second = executor.submit(() -> { start.await(); staff.grant(siteId, userId, "manager"); return null; });
            start.countDown(); first.get(10, TimeUnit.SECONDS); second.get(10, TimeUnit.SECONDS);
            long count = transactions.execute(s -> mappings.findAllByUserIdAndSiteId(userId, siteId).stream().filter(m -> m.getRole().getName().equals("ROLE_STAFF")).count());
            assertThat(count).isEqualTo(1);
        } finally { executor.shutdownNow(); }
    }
}
