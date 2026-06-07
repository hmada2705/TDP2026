package com.att.tdp.issueflow.attachment;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.NotFoundException;
import com.att.tdp.issueflow.common.BusinessRuleException;
import com.att.tdp.issueflow.ticket.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;
    private final TicketService ticketService;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;

    @Value("${issueflow.attachments.max-size-bytes}")
    private long maxSizeBytes;

    @Value("#{'${issueflow.attachments.allowed-content-types}'.split(',')}")
    private List<String> allowedContentTypes;

    public List<Attachment> listByTicket(Long ticketId) {
        ticketService.getActiveById(ticketId);
        return attachmentRepository.findByTicketId(ticketId);
    }

    @Transactional
    public Attachment upload(Long ticketId, MultipartFile file, Long performedBy) {
        ticketService.getActiveById(ticketId);

        if (file.isEmpty()) {
            throw new BusinessRuleException("Uploaded file is empty");
        }
        if (file.getSize() > maxSizeBytes) {
            throw new BusinessRuleException("File exceeds the maximum allowed size of " + maxSizeBytes + " bytes");
        }
        String contentType = file.getContentType();
        if (contentType == null || !Set.copyOf(allowedContentTypes).contains(contentType)) {
            throw new BusinessRuleException("File type '" + contentType + "' is not allowed. Allowed types: " + allowedContentTypes);
        }

        String storagePath = fileStorageService.store(file);
        Attachment attachment = Attachment.builder()
                .ticketId(ticketId)
                .filename(file.getOriginalFilename())
                .contentType(contentType)
                .sizeBytes(file.getSize())
                .storagePath(storagePath)
                .build();
        attachment = attachmentRepository.save(attachment);

        auditLogService.record(AuditAction.CREATE, AuditEntityType.ATTACHMENT, attachment.getId(), Actor.USER, performedBy,
                "Uploaded attachment '" + attachment.getFilename() + "' on ticket " + ticketId);
        return attachment;
    }

    @Transactional
    public void delete(Long ticketId, Long attachmentId, Long performedBy) {
        Attachment attachment = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> NotFoundException.of("Attachment", attachmentId));
        if (!attachment.getTicketId().equals(ticketId)) {
            throw new NotFoundException("Attachment " + attachmentId + " does not belong to ticket " + ticketId);
        }
        attachmentRepository.delete(attachment);
        fileStorageService.delete(attachment.getStoragePath());

        auditLogService.record(AuditAction.DELETE, AuditEntityType.ATTACHMENT, attachmentId, Actor.USER, performedBy,
                "Deleted attachment '" + attachment.getFilename() + "' on ticket " + ticketId);
    }
}
