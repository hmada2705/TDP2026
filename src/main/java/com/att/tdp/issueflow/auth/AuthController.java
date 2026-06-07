package com.att.tdp.issueflow.auth;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.security.AuthenticatedUser;
import com.att.tdp.issueflow.security.JwtService;
import com.att.tdp.issueflow.security.RevokedToken;
import com.att.tdp.issueflow.security.RevokedTokenRepository;
import com.att.tdp.issueflow.user.UserResponse;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RevokedTokenRepository revokedTokenRepository;
    private final AuditLogService auditLogService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        JwtService.IssuedToken issued = jwtService.generateToken(principal);

        auditLogService.record(AuditAction.LOGIN, AuditEntityType.AUTH, principal.getId(), Actor.USER, principal.getId(),
                "User '" + principal.getUsername() + "' logged in");

        return new LoginResponse(issued.token(), "Bearer", jwtService.getExpirationSeconds());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthenticatedUser principal,
                                       @RequestHeader("Authorization") String authorizationHeader) {
        String token = authorizationHeader.substring("Bearer ".length());
        Claims claims = jwtService.parseClaims(token);
        String jti = claims.getId();
        Instant expiresAt = claims.getExpiration().toInstant();

        revokedTokenRepository.save(new RevokedToken(jti, expiresAt));

        auditLogService.record(AuditAction.LOGOUT, AuditEntityType.AUTH, principal.getId(), Actor.USER, principal.getId(),
                "User '" + principal.getUsername() + "' logged out");

        return ResponseEntity.ok().build();
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return UserResponse.from(principal.getUser());
    }
}
