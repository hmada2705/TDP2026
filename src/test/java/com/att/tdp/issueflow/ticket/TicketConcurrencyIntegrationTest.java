package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.project.Project;
import com.att.tdp.issueflow.project.ProjectRepository;
import com.att.tdp.issueflow.user.Role;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Demonstrates that the {@code @Version} optimistic-locking column on {@link Ticket}
 * (PDF requirement: "two users can't update a ticket at the same time without detection")
 * causes a stale write to fail with {@link OptimisticLockingFailureException}, which
 * {@code GlobalExceptionHandler} maps to HTTP 409.
 */
@SpringBootTest
class TicketConcurrencyIntegrationTest {

    @Autowired private TicketRepository ticketRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void secondWriterWithAStaleVersionFailsWithOptimisticLockingException() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        Long ticketId = tx.execute(status -> {
            User owner = userRepository.save(User.builder()
                    .username("owner-" + System.nanoTime())
                    .email("owner-" + System.nanoTime() + "@example.com")
                    .fullName("Owner")
                    .role(Role.ADMIN)
                    .passwordHash("hash")
                    .build());
            Project project = projectRepository.save(Project.builder()
                    .name("Concurrency project")
                    .ownerId(owner.getId())
                    .build());
            Ticket ticket = ticketRepository.save(Ticket.builder()
                    .title("Original title")
                    .status(TicketStatus.TODO)
                    .priority(TicketPriority.MEDIUM)
                    .type(TicketType.BUG)
                    .projectId(project.getId())
                    .overdue(false)
                    .build());
            return ticket.getId();
        });

        // Reader #1 loads the ticket (version 0), then is detached so it keeps that stale version.
        Ticket staleCopy = tx.execute(status -> {
            Ticket loaded = ticketRepository.findById(ticketId).orElseThrow();
            entityManager.detach(loaded);
            return loaded;
        });

        // Reader #2 loads, edits and saves first - this commits version 1 to the database.
        tx.executeWithoutResult(status -> {
            Ticket loaded = ticketRepository.findById(ticketId).orElseThrow();
            loaded.setTitle("Updated by the first writer");
            ticketRepository.saveAndFlush(loaded);
        });

        // Reader #1 now tries to save its stale (version 0) copy - must be rejected.
        staleCopy.setTitle("Updated by the second, stale writer");
        staleCopy.setUpdatedAt(Instant.now());

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> ticketRepository.saveAndFlush(staleCopy)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }
}
