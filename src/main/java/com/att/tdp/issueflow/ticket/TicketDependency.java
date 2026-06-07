package com.att.tdp.issueflow.ticket;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Records that {@code ticketId} cannot be DONE until {@code blockedById} is DONE. */
@Entity
@Table(name = "ticket_dependencies", uniqueConstraints = @UniqueConstraint(columnNames = {"ticket_id", "blocked_by_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TicketDependency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "blocked_by_id", nullable = false)
    private Long blockedById;
}
