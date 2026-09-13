package com.shadiwaley.server.common.exception;

import com.shadiwaley.server.common.response.ApiError;
import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import jakarta.persistence.EntityNotFoundException;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Object> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiError> errors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> new ApiError(
                        error.getField(),
                        "VALIDATION_ERROR",
                        error.getDefaultMessage()
                ))
                .toList();

        return ResponseFactory.failure("Validation failed", errors);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Object> handleNotFound(EntityNotFoundException ex) {
        return ResponseFactory.failure(
                "Resource not found",
                List.of(new ApiError(null, "NOT_FOUND", "Resource not found"))
        );
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class, TypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Object> handleBadRequest(Exception ex) {
        return ResponseFactory.failure(
                "Invalid request",
                List.of(new ApiError(null, "BAD_REQUEST", "Invalid request"))
        );
    }

    @ExceptionHandler({AuthenticationException.class, JwtException.class})
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiResponse<Object> handleAuthentication(Exception ex) {
        return ResponseFactory.failure("Authentication required",
                List.of(new ApiError("Authorization", "AUTHENTICATION_REQUIRED", "Missing or invalid credentials")));
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ApiResponse<Object> handleAccessDenied(AccessDeniedException ex) {
        return ResponseFactory.failure("You do not have permission to access this resource.",
                List.of(new ApiError(null, "ACCESS_DENIED", "Access denied")));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleGeneric(Exception ex) {
        // Preserve Spring MVC's status and protocol headers without exposing its exception details.
        if (ex instanceof ErrorResponse error) {
            HttpStatus status = HttpStatus.resolve(error.getStatusCode().value());
            String message = status != null ? status.getReasonPhrase() : "Request failed";
            String code = status != null ? status.name() : "REQUEST_FAILED";
            return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                    .body(ResponseFactory.failure(message, List.of(new ApiError(null, code, message))));
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ResponseFactory.failure(
                "Something went wrong",
                List.of(new ApiError(null, "INTERNAL_SERVER_ERROR", "Something went wrong"))
        ));
    }
}
