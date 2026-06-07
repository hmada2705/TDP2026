package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts {@code @username} tokens from a comment body (case-insensitive matching, PDF §3.6). */
@Component
@RequiredArgsConstructor
public class MentionParser {

    private static final Pattern MENTION_PATTERN = Pattern.compile("@([a-zA-Z0-9_]+)");

    private final UserRepository userRepository;

    /** Resolves @mentions in the content to existing users (unknown usernames are ignored). */
    public Set<User> resolveMentions(String content) {
        if (content == null || content.isBlank()) {
            return Set.of();
        }
        Set<String> usernames = new LinkedHashSet<>();
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            usernames.add(matcher.group(1));
        }

        Set<User> users = new LinkedHashSet<>();
        for (String username : usernames) {
            userRepository.findByUsernameIgnoreCase(username).ifPresent(users::add);
        }
        return users;
    }
}
