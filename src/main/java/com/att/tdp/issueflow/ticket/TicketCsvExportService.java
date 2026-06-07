package com.att.tdp.issueflow.ticket;

import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.StringWriter;

@Service
@RequiredArgsConstructor
public class TicketCsvExportService {

    private static final String[] HEADERS = {"id", "title", "description", "status", "priority", "type", "assigneeId"};

    private final TicketService ticketService;

    /** Builds a CSV (commas/quotes in field values are escaped correctly by commons-csv). */
    public String exportProjectTickets(Long projectId) {
        try (StringWriter writer = new StringWriter();
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).build())) {

            for (Ticket ticket : ticketService.findByProject(projectId)) {
                printer.printRecord(
                        ticket.getId(),
                        ticket.getTitle(),
                        ticket.getDescription(),
                        ticket.getStatus(),
                        ticket.getPriority(),
                        ticket.getType(),
                        ticket.getAssigneeId()
                );
            }
            printer.flush();
            return writer.toString();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate CSV export", e);
        }
    }
}
