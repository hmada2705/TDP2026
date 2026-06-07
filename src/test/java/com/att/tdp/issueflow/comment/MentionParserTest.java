package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.user.Role;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MentionParserTest {

    @Mock private UserRepository userRepository;

    private MentionParser parser;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        parser = new MentionParser(userRepository);
    }

    private User user(long id, String username) {
        return User.builder().id(id).username(username).role(Role.DEVELOPER).build();
    }

    @Test
    void resolvesMentionedUsernamesCaseInsensitively() {
        when(userRepository.findByUsernameIgnoreCase("Alice")).thenReturn(Optional.of(user(1L, "alice")));

        Set<User> resolved = parser.resolveMentions("Hey @Alice can you take a look?");

        assertThat(resolved).extracting(User::getUsername).containsExactly("alice");
        verify(userRepository).findByUsernameIgnoreCase("Alice");
    }

    @Test
    void resolvesMultipleDistinctMentionsAndIgnoresUnknownUsernames() {
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user(1L, "alice")));
        when(userRepository.findByUsernameIgnoreCase("bob")).thenReturn(Optional.of(user(2L, "bob")));
        when(userRepository.findByUsernameIgnoreCase("ghost")).thenReturn(Optional.empty());

        Set<User> resolved = parser.resolveMentions("cc @alice @bob and @ghost, also @alice again");

        assertThat(resolved).extracting(User::getUsername).containsExactlyInAnyOrder("alice", "bob");
    }

    @Test
    void returnsEmptySetForBlankOrMentionlessContent() {
        assertThat(parser.resolveMentions(null)).isEmpty();
        assertThat(parser.resolveMentions("")).isEmpty();
        assertThat(parser.resolveMentions("no mentions here")).isEmpty();
        verify(userRepository, never()).findByUsernameIgnoreCase(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void stopsMatchingUsernameAtNonWordCharacters() {
        when(userRepository.findByUsernameIgnoreCase("bob_2")).thenReturn(Optional.of(user(2L, "bob_2")));

        Set<User> resolved = parser.resolveMentions("ping @bob_2!");

        assertThat(resolved).extracting(User::getUsername).containsExactly("bob_2");
        verify(userRepository).findByUsernameIgnoreCase("bob_2");
    }
}
