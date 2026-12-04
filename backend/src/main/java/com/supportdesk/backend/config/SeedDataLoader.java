package com.supportdesk.backend.config;

import com.supportdesk.backend.domain.AppUser;
import com.supportdesk.backend.domain.Category;
import com.supportdesk.backend.domain.Role;
import com.supportdesk.backend.domain.Team;
import com.supportdesk.backend.domain.Ticket;
import com.supportdesk.backend.domain.TicketComment;
import com.supportdesk.backend.domain.TicketPriority;
import com.supportdesk.backend.domain.TicketStatus;
import com.supportdesk.backend.repository.AppUserRepository;
import com.supportdesk.backend.repository.CategoryRepository;
import com.supportdesk.backend.repository.TeamRepository;
import com.supportdesk.backend.repository.TicketCommentRepository;
import com.supportdesk.backend.repository.TicketRepository;
import com.supportdesk.backend.service.ActivityLogService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Populates a small, realistic demo dataset (teams, categories, one user per
 * role, and a handful of tickets with comments) on startup. Controlled by
 * app.seed.enabled so test slices can turn it off and start from an empty schema.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = false)
public class SeedDataLoader implements ApplicationRunner {

    private final AppUserRepository appUserRepository;
    private final TeamRepository teamRepository;
    private final CategoryRepository categoryRepository;
    private final TicketRepository ticketRepository;
    private final TicketCommentRepository ticketCommentRepository;
    private final ActivityLogService activityLogService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public SeedDataLoader(
            AppUserRepository appUserRepository,
            TeamRepository teamRepository,
            CategoryRepository categoryRepository,
            TicketRepository ticketRepository,
            TicketCommentRepository ticketCommentRepository,
            ActivityLogService activityLogService,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.appUserRepository = appUserRepository;
        this.teamRepository = teamRepository;
        this.categoryRepository = categoryRepository;
        this.ticketRepository = ticketRepository;
        this.ticketCommentRepository = ticketCommentRepository;
        this.activityLogService = activityLogService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (appUserRepository.count() > 0) {
            return;
        }

        Team billingTeam = save(team("Billing", "Invoices, payments and refunds"));
        Team platformTeam = save(team("Platform", "Core product and infrastructure issues"));

        Category accountCategory = save(category("Account", "Login, access and profile questions"));
        Category billingCategory = save(category("Billing", "Payment and invoice questions"));
        Category bugCategory = save(category("Bug", "Something is broken"));

        AppUser admin = save(user("admin@supportdesk.test", "Ada Admin", "admin123", Role.ADMIN, null));
        AppUser manager = save(user("manager@supportdesk.test", "Mia Manager", "manager123", Role.MANAGER, platformTeam));
        AppUser agent = save(user("agent@supportdesk.test", "Alex Agent", "agent123", Role.AGENT, platformTeam));
        AppUser billingAgent = save(user("billing.agent@supportdesk.test", "Bea Billing", "agent123", Role.AGENT, billingTeam));
        AppUser customer = save(user("customer@supportdesk.test", "Cam Customer", "customer123", Role.CUSTOMER, null));
        AppUser customer2 = save(user("jordan@supportdesk.test", "Jordan Rivera", "customer123", Role.CUSTOMER, null));

        Instant now = clock.instant();

        Ticket t1 = save(ticket("Cannot log in after password reset", "I reset my password but the new one is "
                + "rejected every time I try to sign in.", TicketStatus.OPEN, TicketPriority.HIGH, accountCategory,
                customer, agent, platformTeam, now.minus(Duration.ofHours(5))));
        comment(t1, customer, "Tried resetting twice, same error both times.", false, now.minus(Duration.ofHours(4)));
        comment(t1, agent, "Checked the auth logs, looks like an expired reset token. Investigating.", true,
                now.minus(Duration.ofHours(3)));

        Ticket t2 = save(ticket("Invoice #4821 shows the wrong tax amount", "The tax line on our October invoice "
                + "doesn't match our contracted rate.", TicketStatus.PENDING_CUSTOMER, TicketPriority.MEDIUM,
                billingCategory, customer2, billingAgent, billingTeam, now.minus(Duration.ofDays(1))));
        comment(t2, billingAgent, "Could you confirm the contract ID so I can check the rate table?", false,
                now.minus(Duration.ofHours(20)));

        Ticket t3 = save(ticket("Dashboard charts fail to load", "The analytics dashboard spins forever and never "
                + "renders any charts.", TicketStatus.NEW, TicketPriority.URGENT, bugCategory, customer, null, null,
                now.minus(Duration.ofMinutes(45))));

        Ticket t4 = save(ticket("Feature request: dark mode", "Would love a dark theme option for the customer "
                + "portal.", TicketStatus.RESOLVED, TicketPriority.LOW, accountCategory, customer2, agent,
                platformTeam, now.minus(Duration.ofDays(6))));
        comment(t4, agent, "Added to the roadmap, closing this ticket as resolved for now.", false,
                now.minus(Duration.ofDays(1)));

        Ticket t5 = save(ticket("Duplicate charge on my card", "I was charged twice for the same subscription "
                + "renewal this month.", TicketStatus.CLOSED, TicketPriority.HIGH, billingCategory, customer,
                billingAgent, billingTeam, now.minus(Duration.ofDays(10))));
        comment(t5, billingAgent, "Refund issued for the duplicate charge.", false, now.minus(Duration.ofDays(9)));

        activityLogService.record(t1, agent, "CREATED", "Seed data");
        activityLogService.record(t2, billingAgent, "CREATED", "Seed data");
        activityLogService.record(t3, customer, "CREATED", "Seed data");
        activityLogService.record(t4, agent, "CREATED", "Seed data");
        activityLogService.record(t5, billingAgent, "CREATED", "Seed data");
    }

    private Team team(String name, String description) {
        Team team = new Team();
        team.setName(name);
        team.setDescription(description);
        return team;
    }

    private Category category(String name, String description) {
        Category category = new Category();
        category.setName(name);
        category.setDescription(description);
        return category;
    }

    private AppUser user(String email, String fullName, String rawPassword, Role role, Team team) {
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setTeam(team);
        user.setCreatedAt(clock.instant());
        return user;
    }

    private Ticket ticket(
            String title,
            String description,
            TicketStatus status,
            TicketPriority priority,
            Category category,
            AppUser requester,
            AppUser assignee,
            Team team,
            Instant createdAt) {
        Ticket ticket = new Ticket();
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setStatus(status);
        ticket.setPriority(priority);
        ticket.setCategory(category);
        ticket.setRequester(requester);
        ticket.setAssignee(assignee);
        ticket.setTeam(team);
        ticket.setCreatedAt(createdAt);
        ticket.setUpdatedAt(createdAt);
        return ticket;
    }

    private void comment(Ticket ticket, AppUser author, String body, boolean internal, Instant createdAt) {
        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setBody(body);
        comment.setInternal(internal);
        comment.setCreatedAt(createdAt);
        ticketCommentRepository.save(comment);
    }

    private Team save(Team team) {
        return teamRepository.save(team);
    }

    private Category save(Category category) {
        return categoryRepository.save(category);
    }

    private AppUser save(AppUser user) {
        return appUserRepository.save(user);
    }

    private Ticket save(Ticket ticket) {
        return ticketRepository.save(ticket);
    }
}
