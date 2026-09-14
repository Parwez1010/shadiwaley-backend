package com.shadiwaley.server.employee.bootstrap;

import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeBootstrapRunnerTest {
    @Mock EmployeeAccountRepository employees;
    @Mock PasswordEncoder encoder;
    private EmployeeBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        runner = new EmployeeBootstrapRunner(employees, encoder);
        ReflectionTestUtils.setField(runner, "enabled", true);
        ReflectionTestUtils.setField(runner, "email", "Admin@example.com");
        ReflectionTestUtils.setField(runner, "password", "explicit-bootstrap-password");
        ReflectionTestUtils.setField(runner, "fullName", "Initial admin");
    }

    @Test
    void disabledBootstrapDoesNothingWithoutCredentials() {
        ReflectionTestUtils.setField(runner, "enabled", false);
        ReflectionTestUtils.setField(runner, "email", "");
        ReflectionTestUtils.setField(runner, "password", "");
        runner.run();
        verifyNoInteractions(employees, encoder);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void enabledBootstrapRequiresEmail(String email) {
        ReflectionTestUtils.setField(runner, "email", email);
        assertThatThrownBy(() -> runner.run())
                .isInstanceOf(IllegalStateException.class).hasMessage("Bootstrap super admin email is required");
        verifyNoInteractions(employees, encoder);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void newAdminRequiresPassword(String password) {
        ReflectionTestUtils.setField(runner, "password", password);
        when(employees.findByEmailIgnoreCase("Admin@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> runner.run())
                .isInstanceOf(IllegalStateException.class).hasMessage("Bootstrap super admin password is required");
        verify(employees).findByEmailIgnoreCase("Admin@example.com");
        verifyNoMoreInteractions(employees);
        verifyNoInteractions(encoder);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "different-startup-password"})
    void existingAccountIsNeverUpdatedEvenWhenBootstrapPasswordChangesOrIsRemoved(String password) {
        EmployeeAccount existing = mock(EmployeeAccount.class);
        when(employees.findByEmailIgnoreCase("Admin@example.com")).thenReturn(Optional.of(existing));
        ReflectionTestUtils.setField(runner, "password", password);

        runner.run();

        // No setters, password encoding, save, role promotion, or status/lockout reset.
        verifyNoInteractions(existing, encoder);
        verify(employees).findByEmailIgnoreCase("Admin@example.com");
        verifyNoMoreInteractions(employees);
    }

    @Test
    void createsNewAdminWithEncodedPasswordAndLeavesItAloneOnNextStartup() {
        when(employees.findByEmailIgnoreCase("Admin@example.com")).thenReturn(Optional.empty());
        when(encoder.encode("explicit-bootstrap-password")).thenReturn("encoded-password");
        runner.run();

        ArgumentCaptor<EmployeeAccount> saved = ArgumentCaptor.forClass(EmployeeAccount.class);
        verify(employees).save(saved.capture());
        EmployeeAccount employee = saved.getValue();
        assertThat(employee.getEmail()).isEqualTo("admin@example.com");
        assertThat(employee.getFullName()).isEqualTo("Initial admin");
        assertThat(employee.getPasswordHash()).isEqualTo("encoded-password");
        assertThat(employee.getRole()).isEqualTo(EmployeeRole.SUPER_ADMIN);
        assertThat(employee.getStatus()).isEqualTo(EmployeeStatus.ACTIVE);

        when(employees.findByEmailIgnoreCase("Admin@example.com")).thenReturn(Optional.of(employee));
        runner.run();
        verify(employees, times(1)).save(any());
        verify(encoder, times(1)).encode(any());
    }
}
