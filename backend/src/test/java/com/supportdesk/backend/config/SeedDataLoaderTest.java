package com.supportdesk.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import com.supportdesk.backend.repository.EscalationRuleRepository;
import com.supportdesk.backend.repository.SlaPolicyRepository;
import com.supportdesk.backend.repository.TeamRepository;
import com.supportdesk.backend.repository.TicketCommentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.repository.TicketSlaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

/**
 * README promises that teams, categories, one user per role, and a handful of
 * demo tickets with comments load automatically on startup. This runs the real
 * ApplicationRunner against a real H2 database with nothing mocked.
 */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:seed_loader_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class SeedDataLoaderTest {

    @Autowired
    private SeedDataLoader seedDataLoader;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketCommentRepository ticketCommentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SlaPolicyRepository slaPolicyRepository;

    @Autowired
    private EscalationRuleRepository escalationRuleRepository;

    @Autowired
    private TicketSlaRepository ticketSlaRepository;

    @Test
    void seedsTeamsCategoriesUsersTicketsAndComments() {
        assertThat(teamRepository.count()).isEqualTo(2);
        assertThat(categoryRepository.count()).isEqualTo(3);
        assertThat(appUserRepository.count()).isEqualTo(6);
        assertThat(ticketRepository.count()).isEqualTo(5);
        assertThat(ticketCommentRepository.count()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void seedsOneAccountPerRoleWithExpectedEmails() {
        assertThat(appUserRepository.findByEmail("admin@supportdesk.test")).isPresent()
                .get().extracting(AppUser::getRole).isEqualTo(Role.ADMIN);
        assertThat(appUserRepository.findByEmail("manager@supportdesk.test")).isPresent()
                .get().extracting(AppUser::getRole).isEqualTo(Role.MANAGER);
        assertThat(appUserRepository.findByEmail("customer@supportdesk.test")).isPresent()
                .get().extracting(AppUser::getRole).isEqualTo(Role.CUSTOMER);
        assertThat(appUserRepository.findByRole(Role.AGENT)).hasSize(2);
    }

    @Test
    void seedsBothPublicAndInternalComments() {
        long internalCount = ticketCommentRepository.findAll().stream().filter(c -> c.isInternal()).count();
        long publicCount = ticketCommentRepository.findAll().stream().filter(c -> !c.isInternal()).count();
        assertThat(internalCount).isGreaterThanOrEqualTo(1);
        assertThat(publicCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    void storesPasswordsHashedNotInPlainText() {
        AppUser admin = appUserRepository.findByEmail("admin@supportdesk.test").orElseThrow();
        assertThat(admin.getPasswordHash()).isNotEqualTo("admin123");
        assertThat(passwordEncoder.matches("admin123", admin.getPasswordHash())).isTrue();
    }

    @Test
    void platformTeamHasALeadButBillingTeamDoesNot() {
        Team platform = teamRepository.findAll().stream()
                .filter(t -> t.getName().equals("Platform")).findFirst().orElseThrow();
        Team billing = teamRepository.findAll().stream()
                .filter(t -> t.getName().equals("Billing")).findFirst().orElseThrow();
        AppUser manager = appUserRepository.findByEmail("manager@supportdesk.test").orElseThrow();

        // teamLead is a lazy association; comparing ids (rather than a lazily-loaded field
        // like email) avoids needing an open Hibernate session outside a transaction.
        assertThat(platform.getTeamLead()).isNotNull();
        assertThat(platform.getTeamLead().getId()).isEqualTo(manager.getId());
        assertThat(billing.getTeamLead()).isNull();
    }

    @Test
    void seedsFourSlaPoliciesAndFourEscalationRules() {
        assertThat(slaPolicyRepository.count()).isEqualTo(4);
        assertThat(escalationRuleRepository.count()).isEqualTo(4);
    }

    @Test
    void seedsAnSlaTrackingRowForEverySeededTicket() {
        assertThat(ticketSlaRepository.count()).isEqualTo(ticketRepository.count());
    }

    @Test
    void runningTheLoaderAgainIsANoOpOnceDataExists() {
        long usersBefore = appUserRepository.count();
        long ticketsBefore = ticketRepository.count();

        seedDataLoader.run(null);

        assertThat(appUserRepository.count()).isEqualTo(usersBefore);
        assertThat(ticketRepository.count()).isEqualTo(ticketsBefore);
    }
}
