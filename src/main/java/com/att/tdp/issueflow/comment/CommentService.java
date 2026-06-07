package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.NotFoundException;
import com.att.tdp.issueflow.common.PageResponse;
import com.att.tdp.issueflow.ticket.TicketService;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final CommentMentionRepository mentionRepository;
    private final TicketService ticketService;
    private final UserRepository userRepository;
    private final MentionParser mentionParser;
    private final AuditLogService auditLogService;

    public List<CommentResponse> listByTicket(Long ticketId) {
        ticketService.getActiveById(ticketId);
        return commentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CommentResponse create(Long ticketId, CreateCommentRequest request, Long performedBy) {
        ticketService.getActiveById(ticketId);
        User author = userRepository.findById(request.authorId())
                .orElseThrow(() -> NotFoundException.of("User", request.authorId()));

        Comment comment = Comment.builder()
                .ticketId(ticketId)
                .authorId(author.getId())
                .content(request.content())
                .build();
        comment = commentRepository.save(comment);

        Set<User> mentioned = mentionParser.resolveMentions(comment.getContent());
        persistMentions(comment.getId(), mentioned);

        auditLogService.record(AuditAction.CREATE, AuditEntityType.COMMENT, comment.getId(), Actor.USER, performedBy,
                "Added comment on ticket " + ticketId);
        return toResponse(comment, mentioned);
    }

    @Transactional
    public CommentResponse update(Long ticketId, Long commentId, UpdateCommentRequest request, Long performedBy) {
        Comment comment = getOnTicket(ticketId, commentId);
        comment.setContent(request.content());
        comment = commentRepository.save(comment); // optimistic lock: 409 on concurrent edit

        // Re-evaluate mentions: add newly-mentioned users, remove ones no longer mentioned (PDF §3.6).
        Set<User> newMentions = mentionParser.resolveMentions(comment.getContent());
        Set<Long> newIds = newMentions.stream().map(User::getId).collect(Collectors.toSet());
        Set<Long> existingIds = mentionRepository.findByCommentId(comment.getId()).stream()
                .map(CommentMention::getUserId)
                .collect(Collectors.toCollection(HashSet::new));

        for (Long toRemove : new HashSet<>(existingIds)) {
            if (!newIds.contains(toRemove)) {
                mentionRepository.deleteByCommentIdAndUserId(comment.getId(), toRemove);
            }
        }
        for (User user : newMentions) {
            if (!existingIds.contains(user.getId())) {
                mentionRepository.save(new CommentMention(null, comment.getId(), user.getId()));
            }
        }

        auditLogService.record(AuditAction.UPDATE, AuditEntityType.COMMENT, comment.getId(), Actor.USER, performedBy,
                "Updated comment " + commentId + " on ticket " + ticketId);
        return toResponse(comment, newMentions);
    }

    @Transactional
    public void delete(Long ticketId, Long commentId, Long performedBy) {
        Comment comment = getOnTicket(ticketId, commentId);
        mentionRepository.findByCommentId(comment.getId())
                .forEach(m -> mentionRepository.deleteByCommentIdAndUserId(comment.getId(), m.getUserId()));
        commentRepository.delete(comment);
        auditLogService.record(AuditAction.DELETE, AuditEntityType.COMMENT, commentId, Actor.USER, performedBy,
                "Deleted comment " + commentId + " on ticket " + ticketId);
    }

    public PageResponse<CommentResponse> mentionsForUser(Long userId, int page, int pageSize) {
        userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
        Page<Comment> result = commentRepository.findMentioningUser(userId, PageRequest.of(Math.max(page - 1, 0), pageSize));
        List<CommentResponse> data = result.getContent().stream().map(this::toResponse).toList();
        return new PageResponse<>(data, result.getTotalElements(), page);
    }

    private void persistMentions(Long commentId, Set<User> mentioned) {
        for (User user : mentioned) {
            mentionRepository.save(new CommentMention(null, commentId, user.getId()));
        }
    }

    private Comment getOnTicket(Long ticketId, Long commentId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> NotFoundException.of("Comment", commentId));
        if (!comment.getTicketId().equals(ticketId)) {
            throw new NotFoundException("Comment " + commentId + " does not belong to ticket " + ticketId);
        }
        return comment;
    }

    private CommentResponse toResponse(Comment comment) {
        Set<Long> userIds = mentionRepository.findByCommentId(comment.getId()).stream()
                .map(CommentMention::getUserId)
                .collect(Collectors.toSet());
        Set<User> users = userIds.isEmpty() ? Set.of() : new HashSet<>(userRepository.findAllById(userIds));
        return toResponse(comment, users);
    }

    private CommentResponse toResponse(Comment comment, Set<User> mentionedUsers) {
        List<MentionedUser> mentions = mentionedUsers.stream().map(MentionedUser::from).toList();
        return new CommentResponse(comment.getId(), comment.getTicketId(), comment.getAuthorId(),
                comment.getContent(), mentions);
    }
}
