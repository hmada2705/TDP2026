package com.att.tdp.issueflow.ticket;

import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketCsvImportService {

    private final TicketService ticketService;

    /**
     * Parses a CSV (commons-csv handles commas/quotes inside fields per the PDF constraint),
     * validates each row and creates tickets one by one - bad rows are reported, not fatal.
     * Expected columns: title, description, status, priority, type, assigneeId (optional).
     */
    public ImportSummary importTickets(MultipartFile file, Long projectId, Long performedBy) {
        int created = 0;
        List<String> errors = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setTrim(true).build();
        try (var reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = new CSVParser(reader, format)) {

            for (CSVRecord record : parser) {
                long rowNumber = record.getRecordNumber();
                try {
                    CreateTicketRequest request = toRequest(record, projectId);
                    ticketService.create(request, performedBy);
                    created++;
                } catch (Exception e) {
                    errors.add("Row " + rowNumber + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded CSV file", e);
        }

        return new ImportSummary(created, errors.size(), errors);
    }

    private CreateTicketRequest toRequest(CSVRecord record, Long projectId) {
        String title = required(record, "title");
        String description = optional(record, "description");
        TicketStatus status = parseEnum(TicketStatus.class, required(record, "status"), "status");
        TicketPriority priority = parseEnum(TicketPriority.class, required(record, "priority"), "priority");
        TicketType type = parseEnum(TicketType.class, required(record, "type"), "type");
        Long assigneeId = parseOptionalLong(optional(record, "assigneeId"));

        return new CreateTicketRequest(title, description, status, priority, type, projectId, assigneeId, null);
    }

    private String required(CSVRecord record, String column) {
        if (!record.isMapped(column) || record.get(column) == null || record.get(column).isBlank()) {
            throw new IllegalArgumentException("missing required field '" + column + "'");
        }
        return record.get(column);
    }

    private String optional(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return null;
        }
        String value = record.get(column);
        return (value == null || value.isBlank()) ? null : value;
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, String field) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("invalid value '" + value + "' for field '" + field + "'");
        }
    }

    private Long parseOptionalLong(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid numeric value '" + value + "' for field 'assigneeId'");
        }
    }
}
