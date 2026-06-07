package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.common.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MentionController {

    private final CommentService commentService;

    @GetMapping("/users/{userId}/mentions")
    public PageResponse<CommentResponse> mentions(@PathVariable Long userId,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int pageSize) {
        return commentService.mentionsForUser(userId, page, pageSize);
    }
}
