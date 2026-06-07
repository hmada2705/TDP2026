package com.att.tdp.issueflow.user;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.ConflictException;
import com.att.tdp.issueflow.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public User getById(Long id) {
        return userRepository.findById(id).orElseThrow(() -> NotFoundException.of("User", id));
    }

    public User getByUsername(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new NotFoundException("User '" + username + "' was not found"));
    }

    @Transactional
    public User create(CreateUserRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("Username '" + request.username() + "' is already taken");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ConflictException("Email '" + request.email() + "' is already registered");
        }
        // Random password generated when none supplied, since the contract's example
        // bodies omit it but /auth/login still requires one.
        String rawPassword = (request.password() != null && !request.password().isBlank())
                ? request.password()
                : UUID.randomUUID().toString();

        User user = User.builder()
                .username(request.username())
                .email(request.email())
                .fullName(request.fullName())
                .role(request.role())
                .passwordHash(passwordEncoder.encode(rawPassword))
                .build();
        user = userRepository.save(user);
        auditLogService.record(AuditAction.CREATE, AuditEntityType.USER, user.getId(), Actor.USER, user.getId(),
                "Registered user '" + user.getUsername() + "'");
        return user;
    }

    @Transactional
    public User update(Long id, UpdateUserRequest request, Long performedBy) {
        User user = getById(id);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName());
        }
        if (request.role() != null) {
            user.setRole(request.role());
        }
        user = userRepository.save(user);
        auditLogService.record(AuditAction.UPDATE, AuditEntityType.USER, user.getId(), Actor.USER, performedBy,
                "Updated user '" + user.getUsername() + "'");
        return user;
    }

    @Transactional
    public void delete(Long id, Long performedBy) {
        User user = getById(id);
        userRepository.delete(user);
        auditLogService.record(AuditAction.DELETE, AuditEntityType.USER, id, Actor.USER, performedBy,
                "Deleted user '" + user.getUsername() + "'");
    }
}
