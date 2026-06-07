package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/comments")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @GetMapping
    public List<CommentResponse> list(@PathVariable Long ticketId) {
        return commentService.listByTicket(ticketId);
    }

    @PostMapping
    public CommentResponse create(@PathVariable Long ticketId,
                                  @Valid @RequestBody CreateCommentRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser principal) {
        return commentService.create(ticketId, request, principal.getId());
    }

    @PatchMapping("/{commentId}")
    public CommentResponse update(@PathVariable Long ticketId, @PathVariable Long commentId,
                                  @Valid @RequestBody UpdateCommentRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser principal) {
        return commentService.update(ticketId, commentId, request, principal.getId());
    }

    @DeleteMapping("/{commentId}")
    public void delete(@PathVariable Long ticketId, @PathVariable Long commentId,
                       @AuthenticationPrincipal AuthenticatedUser principal) {
        commentService.delete(ticketId, commentId, principal.getId());
    }
}
