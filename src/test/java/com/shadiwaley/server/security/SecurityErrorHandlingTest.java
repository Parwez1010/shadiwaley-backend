package com.shadiwaley.server.security;

import com.shadiwaley.server.common.exception.GlobalExceptionHandler;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@ContextConfiguration(classes = {
        SecurityErrorHandlingTest.TestController.class, GlobalExceptionHandler.class,
        SecurityConfig.class, JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class
})
class SecurityErrorHandlingTest {
    private static final String INTERNAL = "internal-secret database-host SQL stack details";
    private static final String BASE = "/api/v1/public/error-test";
    @Autowired MockMvc mvc;
    @MockBean JwtService jwt;
    @MockBean UserAccountRepository users;
    @MockBean EmployeeAccountRepository employees;

    @Test
    void unauthenticatedRequestHasCompleteJsonIncludingTimestamp() throws Exception {
        envelope(mvc.perform(get("/api/v1/private")), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void forbiddenRequestHasCompleteJsonIncludingTimestamp() throws Exception {
        envelope(mvc.perform(get("/api/v1/admin/private").with(user("customer").roles("USER"))),
                403, "ACCESS_DENIED");
    }

    @Test
    void methodSecurityDenialIsForbiddenInsteadOfInternalServerError() throws Exception {
        envelope(mvc.perform(get(BASE + "/admin").with(user("customer").roles("USER"))),
                403, "ACCESS_DENIED");
    }

    @ParameterizedTest
    @CsvSource({"authentication,401,AUTHENTICATION_REQUIRED", "jwt,401,AUTHENTICATION_REQUIRED",
            "denied,403,ACCESS_DENIED", "missing,404,NOT_FOUND", "argument,400,BAD_REQUEST",
            "conflict,409,CONFLICT", "unexpected,500,INTERNAL_SERVER_ERROR"})
    void exceptionResponsesUseSafeMessagesAndCorrectStatus(String kind, int status, String code) throws Exception {
        envelope(mvc.perform(get(BASE + "/exception/" + kind)), status, code);
    }

    @Test
    void malformedJsonIsBadRequest() throws Exception {
        envelope(mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{broken")),
                400, "BAD_REQUEST");
    }

    @Test
    void invalidUuidIsBadRequest() throws Exception {
        envelope(mvc.perform(get(BASE + "/uuid/invalid")), 400, "BAD_REQUEST");
    }

    @Test
    void missingParameterIsBadRequest() throws Exception {
        envelope(mvc.perform(get(BASE)), 400, "BAD_REQUEST");
    }

    @Test
    void unsupportedMethodPreservesAllowHeader() throws Exception {
        envelope(mvc.perform(delete(BASE)), 405, "METHOD_NOT_ALLOWED")
                .andExpect(header().string("Allow", containsString("GET")));
    }

    @Test
    void unsupportedMediaTypeIsClientError() throws Exception {
        envelope(mvc.perform(post(BASE).contentType(MediaType.TEXT_PLAIN).content("text")),
                415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void unknownResourceIsNotFound() throws Exception {
        envelope(mvc.perform(get(BASE + "/unknown")), 404, "NOT_FOUND");
    }

    @Test
    void validationRetainsFieldErrors() throws Exception {
        envelope(mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}")),
                400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("Name is required"));
    }

    @Test
    void validRequestStillSucceeds() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Alice\"}"))
                .andExpect(status().isOk()).andExpect(content().string("Alice"));
    }

    private ResultActions envelope(ResultActions result, int status, String code) throws Exception {
        return result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.errors[0].code").value(code))
                .andExpect(jsonPath("$.meta.timestamp").exists())
                .andExpect(jsonPath("$.meta.requestId").isString())
                .andExpect(content().string(not(containsString(INTERNAL))));
    }

    @RestController
    @RequestMapping(BASE)
    static class TestController {
        @GetMapping("/exception/{kind}")
        String fail(@PathVariable String kind) {
            throw switch (kind) {
                case "authentication" -> new BadCredentialsException(INTERNAL);
                case "jwt" -> new MalformedJwtException(INTERNAL);
                case "denied" -> new AccessDeniedException(INTERNAL);
                case "missing" -> new EntityNotFoundException(INTERNAL);
                case "argument" -> new IllegalArgumentException(INTERNAL);
                case "conflict" -> new ResponseStatusException(HttpStatus.CONFLICT, INTERNAL);
                default -> new RuntimeException(INTERNAL);
            };
        }

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/admin")
        public String admin() { return "ok"; }

        @GetMapping("/uuid/{id}")
        String uuid(@PathVariable UUID id) { return id.toString(); }

        @GetMapping
        String query(@RequestParam String required) { return required; }

        @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
        String create(@Valid @RequestBody Input input) { return input.name(); }
    }

    record Input(@NotBlank(message = "Name is required") String name) { }
}
