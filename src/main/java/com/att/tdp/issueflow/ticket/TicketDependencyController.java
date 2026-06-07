package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/dependencies")
@RequiredArgsConstructor
public class TicketDependencyController {

    private final TicketDependencyService dependencyService;

    @GetMapping
    public List<TicketResponse> list(@PathVariable Long ticketId) {
        return dependencyService.listBlockers(ticketId).stream().map(TicketResponse::from).toList();
    }

    @PostMapping
    public void add(@PathVariable Long ticketId,
                    @Valid @RequestBody AddDependencyRequest request,
                    @AuthenticationPrincipal AuthenticatedUser principal) {
        dependencyService.addDependency(ticketId, request.blockedBy(), principal.getId());
    }

    @DeleteMapping("/{blockerId}")
    public void remove(@PathVariable Long ticketId, @PathVariable Long blockerId,
                       @AuthenticationPrincipal AuthenticatedUser principal) {
        dependencyService.removeDependency(ticketId, blockerId, principal.getId());
    }
}
