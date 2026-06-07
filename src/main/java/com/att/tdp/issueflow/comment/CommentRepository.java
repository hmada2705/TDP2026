package com.att.tdp.issueflow.comment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByTicketIdOrderByCreatedAtAsc(Long ticketId);

    @org.springframework.data.jpa.repository.Query(
            "select c from Comment c join CommentMention m on m.commentId = c.id " +
                    "where m.userId = :userId order by c.createdAt desc")
    Page<Comment> findMentioningUser(Long userId, Pageable pageable);
}
