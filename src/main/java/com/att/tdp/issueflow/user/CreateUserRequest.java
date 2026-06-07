package com.att.tdp.issueflow.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * NOTE: the requirements PDF / README do not list a "password" field for user
 * registration, yet /auth/login requires username+password. We add it here as an
 * optional field (defaulted if absent) so the login contract is satisfiable -
 * documented explicitly as an assumption in prompts.md / run.md.
 */
public record CreateUserRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Email @Size(max = 128) String email,
        @NotBlank @Size(max = 128) String fullName,
        @NotNull Role role,
        @Size(min = 4, max = 128, message = "password must be at least 4 characters") String password
) {
}
