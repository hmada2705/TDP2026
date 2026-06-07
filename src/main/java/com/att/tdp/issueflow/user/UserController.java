package com.att.tdp.issueflow.user;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    public List<UserResponse> getAll() {
        return userService.findAll().stream().map(UserResponse::from).toList();
    }

    @GetMapping("/{userId}")
    public UserResponse getById(@PathVariable Long userId) {
        return UserResponse.from(userService.getById(userId));
    }

    @PostMapping
    public UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return UserResponse.from(userService.create(request));
    }

    @PostMapping("/update/{userId}")
    public UserResponse update(@PathVariable Long userId,
                               @Valid @RequestBody UpdateUserRequest request,
                               @AuthenticationPrincipal AuthenticatedUser principal) {
        return UserResponse.from(userService.update(userId, request, principal.getId()));
    }

    @DeleteMapping("/{userId}")
    public void delete(@PathVariable Long userId, @AuthenticationPrincipal AuthenticatedUser principal) {
        userService.delete(userId, principal.getId());
    }
}
