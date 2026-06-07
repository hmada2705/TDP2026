package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;
    private final TicketCsvExportService csvExportService;
    private final TicketCsvImportService csvImportService;

    @GetMapping
    public List<TicketResponse> getByProject(@RequestParam Long projectId) {
        return ticketService.findByProject(projectId).stream().map(TicketResponse::from).toList();
    }

    @GetMapping("/deleted")
    @PreAuthorize("hasRole('ADMIN')")
    public List<TicketResponse> getDeletedByProject(@RequestParam Long projectId) {
        return ticketService.findDeletedByProject(projectId).stream().map(TicketResponse::from).toList();
    }

    @GetMapping("/{ticketId}")
    public TicketResponse getById(@PathVariable Long ticketId) {
        return TicketResponse.from(ticketService.getActiveById(ticketId));
    }

    @PostMapping
    public TicketResponse create(@Valid @RequestBody CreateTicketRequest request,
                                 @AuthenticationPrincipal AuthenticatedUser principal) {
        return TicketResponse.from(ticketService.create(request, principal.getId()));
    }

    @PatchMapping("/{ticketId}")
    public TicketResponse update(@PathVariable Long ticketId,
                                 @RequestBody UpdateTicketRequest request,
                                 @AuthenticationPrincipal AuthenticatedUser principal) {
        return TicketResponse.from(ticketService.update(ticketId, request, principal.getId()));
    }

    @DeleteMapping("/{ticketId}")
    public void softDelete(@PathVariable Long ticketId, @AuthenticationPrincipal AuthenticatedUser principal) {
        ticketService.softDelete(ticketId, principal.getId());
    }

    @PostMapping("/{ticketId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse restore(@PathVariable Long ticketId, @AuthenticationPrincipal AuthenticatedUser principal) {
        return TicketResponse.from(ticketService.restore(ticketId, principal.getId()));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Long projectId) {
        String csv = csvExportService.exportProjectTickets(projectId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("tickets-project-" + projectId + ".csv").build().toString())
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportSummary importTickets(@RequestParam("file") MultipartFile file,
                                       @RequestParam("projectId") Long projectId,
                                       @AuthenticationPrincipal AuthenticatedUser principal) {
        return csvImportService.importTickets(file, projectId, principal.getId());
    }
}
