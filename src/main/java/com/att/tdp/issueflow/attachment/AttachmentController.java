package com.att.tdp.issueflow.attachment;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @GetMapping
    public List<AttachmentResponse> list(@PathVariable Long ticketId) {
        return attachmentService.listByTicket(ticketId).stream().map(AttachmentResponse::from).toList();
    }

    @PostMapping(consumes = "multipart/form-data")
    public AttachmentResponse upload(@PathVariable Long ticketId,
                                     @RequestParam("file") MultipartFile file,
                                     @AuthenticationPrincipal AuthenticatedUser principal) {
        return AttachmentResponse.from(attachmentService.upload(ticketId, file, principal.getId()));
    }

    @DeleteMapping("/{attachmentId}")
    public void delete(@PathVariable Long ticketId, @PathVariable Long attachmentId,
                       @AuthenticationPrincipal AuthenticatedUser principal) {
        attachmentService.delete(ticketId, attachmentId, principal.getId());
    }
}
