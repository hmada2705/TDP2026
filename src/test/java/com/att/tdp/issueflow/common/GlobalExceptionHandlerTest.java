package com.att.tdp.issueflow.common;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final HttpServletRequest request = mock(HttpServletRequest.class);

    {
        when(request.getRequestURI()).thenReturn("/tickets/1");
    }

    @Test
    void mapsOptimisticLockingFailureTo409Conflict() {
        ResponseEntity<ApiError> response = handler.handleOptimisticLock(
                new OptimisticLockingFailureException("stale"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).contains("modified concurrently");
        assertThat(response.getBody().path()).isEqualTo("/tickets/1");
    }

    @Test
    void mapsNotFoundExceptionTo404() {
        ResponseEntity<ApiError> response = handler.handleNotFound(NotFoundException.of("Ticket", 1L), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().message()).contains("Ticket with id 1");
    }

    @Test
    void mapsBusinessRuleExceptionTo422UnprocessableEntity() {
        ResponseEntity<ApiError> response = handler.handleBusinessRule(
                new BusinessRuleException("cannot move backward"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void mapsConflictExceptionTo409() {
        ResponseEntity<ApiError> response = handler.handleConflict(new ConflictException("duplicate username"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void mapsBadCredentialsTo401WithoutLeakingDetails() {
        ResponseEntity<ApiError> response = handler.handleBadCredentials(new BadCredentialsException("bad"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().message()).isEqualTo("Invalid username or password");
    }

    @Test
    void mapsAccessDeniedTo403() {
        ResponseEntity<ApiError> response = handler.handleAccessDenied(new AccessDeniedException("denied"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void mapsUnknownExceptionsTo500WithASafeGenericMessage() {
        ResponseEntity<ApiError> response = handler.handleGeneric(new RuntimeException("leaky internal detail"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().message()).doesNotContain("leaky internal detail");
    }
}
