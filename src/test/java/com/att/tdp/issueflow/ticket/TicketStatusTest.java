package com.att.tdp.issueflow.ticket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TicketStatusTest {

    @Test
    void allowsOnlyTheNextStatusInTheLifecycle() {
        assertThat(TicketStatus.TODO.canTransitionTo(TicketStatus.IN_PROGRESS)).isTrue();
        assertThat(TicketStatus.IN_PROGRESS.canTransitionTo(TicketStatus.IN_REVIEW)).isTrue();
        assertThat(TicketStatus.IN_REVIEW.canTransitionTo(TicketStatus.DONE)).isTrue();
    }

    @Test
    void rejectsBackwardTransitions() {
        assertThat(TicketStatus.IN_PROGRESS.canTransitionTo(TicketStatus.TODO)).isFalse();
        assertThat(TicketStatus.DONE.canTransitionTo(TicketStatus.IN_REVIEW)).isFalse();
    }

    @Test
    void rejectsSkippingStatuses() {
        assertThat(TicketStatus.TODO.canTransitionTo(TicketStatus.IN_REVIEW)).isFalse();
        assertThat(TicketStatus.TODO.canTransitionTo(TicketStatus.DONE)).isFalse();
    }

    @Test
    void rejectsStayingInPlace() {
        assertThat(TicketStatus.TODO.canTransitionTo(TicketStatus.TODO)).isFalse();
    }
}
