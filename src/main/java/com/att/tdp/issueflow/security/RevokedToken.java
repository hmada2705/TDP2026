package com.att.tdp.issueflow.security;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Server-side deny-list entry for a logged-out JWT, keyed by its "jti" claim. */
@Entity
@Table(name = "revoked_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RevokedToken {

    @Id
    @jakarta.persistence.Column(length = 64)
    private String jti;

    private Instant expiresAt;
}
