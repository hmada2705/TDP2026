package com.att.tdp.issueflow.ticket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketCsvImportServiceTest {

    @Mock private TicketService ticketService;

    private TicketCsvImportService importService;

    @BeforeEach
    void setUp() {
        importService = new TicketCsvImportService(ticketService);
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "tickets.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void createsAValidTicketForEachWellFormedRow() {
        String content = "title,description,status,priority,type,assigneeId\n"
                + "Fix login,Users can't log in,TODO,HIGH,BUG,\n"
                + "Add export,\"Supports CSV, with quoting\",TODO,MEDIUM,FEATURE,7\n";

        when(ticketService.create(any(CreateTicketRequest.class), eq(99L)))
                .thenReturn(Ticket.builder().id(1L).build());

        ImportSummary summary = importService.importTickets(csv(content), 10L, 99L);

        assertThat(summary.created()).isEqualTo(2);
        assertThat(summary.failed()).isEqualTo(0);
        assertThat(summary.errors()).isEmpty();
        verify(ticketService, times(2)).create(any(CreateTicketRequest.class), eq(99L));
    }

    @Test
    void parsesQuotedFieldsContainingCommas() {
        String content = "title,description,status,priority,type,assigneeId\n"
                + "Fix login,\"Description, with a comma\",TODO,HIGH,BUG,\n";

        when(ticketService.create(any(CreateTicketRequest.class), eq(99L)))
                .thenReturn(Ticket.builder().id(1L).build());

        importService.importTickets(csv(content), 10L, 99L);

        org.mockito.ArgumentCaptor<CreateTicketRequest> captor = org.mockito.ArgumentCaptor.forClass(CreateTicketRequest.class);
        verify(ticketService).create(captor.capture(), eq(99L));
        assertThat(captor.getValue().description()).isEqualTo("Description, with a comma");
    }

    @Test
    void collectsErrorsForBadRowsWithoutFailingTheWholeImport() {
        String content = "title,description,status,priority,type,assigneeId\n"
                + ",Missing title,TODO,HIGH,BUG,\n"
                + "Bad status,desc,NOT_A_STATUS,HIGH,BUG,\n"
                + "Bad assignee,desc,TODO,HIGH,BUG,not-a-number\n"
                + "Good one,desc,TODO,HIGH,BUG,\n";

        when(ticketService.create(any(CreateTicketRequest.class), eq(99L)))
                .thenReturn(Ticket.builder().id(1L).build());

        ImportSummary summary = importService.importTickets(csv(content), 10L, 99L);

        assertThat(summary.created()).isEqualTo(1);
        assertThat(summary.failed()).isEqualTo(3);
        assertThat(summary.errors())
                .anySatisfy(e -> assertThat(e).contains("Row 1").contains("title"))
                .anySatisfy(e -> assertThat(e).contains("Row 2").contains("status"))
                .anySatisfy(e -> assertThat(e).contains("Row 3").contains("assigneeId"));
        verify(ticketService, times(1)).create(any(CreateTicketRequest.class), eq(99L));
        verify(ticketService, never()).create(argThatTitleIs("Bad status"), eq(99L));
    }

    private static CreateTicketRequest argThatTitleIs(String title) {
        return org.mockito.ArgumentMatchers.argThat(req -> req != null && title.equals(req.title()));
    }
}
