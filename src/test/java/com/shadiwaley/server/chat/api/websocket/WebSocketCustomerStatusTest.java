package com.shadiwaley.server.chat.api.websocket;

import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.security.JwtService;
import com.shadiwaley.server.security.ActorType;
import org.springframework.security.core.Authentication;
import com.shadiwaley.server.user.domain.UserRole;
import com.shadiwaley.server.user.domain.UserSide;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketCustomerStatusTest {
    @Mock UserAccountRepository users;
    @Mock EmployeeAccountRepository employees;
    @Mock MessageChannel channel;
    private JwtService jwt;
    private WebSocketAuthChannelInterceptor interceptor;
    private UserAccount customer;

    @BeforeEach
    void setUp() {
        jwt = new JwtService();
        ReflectionTestUtils.setField(jwt, "jwtSecret",
                "websocket-test-only-signing-secret-at-least-64-bytes-for-regressions");
        ReflectionTestUtils.setField(jwt, "accessTokenExpiryMinutes", 60L);
        interceptor = new WebSocketAuthChannelInterceptor(jwt, users, employees);
        customer = new UserAccount();
        customer.setId(UUID.randomUUID());
        customer.setPhone("9876543210");
        customer.setSide(UserSide.BOY);
        customer.setRole(UserRole.USER);
        customer.setAccountStatus("ACTIVE");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"SUSPENDED", "INACTIVE", "suspended", "UNKNOWN"})
    void existingCustomerJwtCannotConnectAfterAccountBecomesInactive(String status) {
        Message<?> connect = connect(jwt.generateCustomerAccessToken(customer));
        customer.setAccountStatus(status);
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> interceptor.preSend(connect, channel))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User account is not active");
        verify(users).findById(customer.getId());
        verifyNoInteractions(employees);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "active"})
    void activeCustomerConnectRemainsAccepted(String status) {
        customer.setAccountStatus(status);
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));
        Message<?> connect = connect(jwt.generateCustomerAccessToken(customer));

        assertThat(StompHeaderAccessor.wrap(interceptor.preSend(connect, channel)).getUser()).isNotNull();
        verify(users).findById(customer.getId());
        verifyNoInteractions(employees);
    }

    @Test
    void connectRetainsAuthenticatedPrincipalOnSpringSessionHeaders() {
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + jwt.generateCustomerAccessToken(customer));
        accessor.setLeaveMutable(true);
        var sessionPrincipal = new java.util.concurrent.atomic.AtomicReference<java.security.Principal>();
        accessor.setUserChangeCallback(sessionPrincipal::set);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(message, channel);

        assertThat(sessionPrincipal.get()).isSameAs(accessor.getUser());
        assertThat(accessor.getUser()).isInstanceOf(Authentication.class);
        Authentication authentication = (Authentication) accessor.getUser();
        assertThat(authentication.getPrincipal()).isEqualTo(customer.getId());
        assertThat(authentication.getDetails()).isEqualTo(ActorType.CUSTOMER);
        assertThat(authentication.isAuthenticated()).isTrue();
    }

    @Test
    void deletedCustomerRemainsRejected() {
        Message<?> connect = connect(jwt.generateCustomerAccessToken(customer));
        when(users.findById(customer.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> interceptor.preSend(connect, channel))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User account not found");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void employeeStatusEnforcementIsUnchanged(boolean active) {
        EmployeeAccount employee = new EmployeeAccount();
        employee.setId(UUID.randomUUID());
        employee.setEmail("employee@example.com");
        employee.setRole(EmployeeRole.CRM_AGENT);
        employee.setStatus(active ? EmployeeStatus.ACTIVE : EmployeeStatus.SUSPENDED);
        when(employees.findById(employee.getId())).thenReturn(Optional.of(employee));
        Message<?> connect = connect(jwt.generateEmployeeAccessToken(employee));

        if (active) {
            Authentication authentication = (Authentication) StompHeaderAccessor.wrap(
                    interceptor.preSend(connect, channel)).getUser();
            assertThat(authentication.getPrincipal()).isEqualTo(employee.getId());
            assertThat(authentication.getDetails()).isEqualTo(ActorType.EMPLOYEE);
        } else {
            assertThatThrownBy(() -> interceptor.preSend(connect, channel))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("Employee account is not active");
        }
        verify(employees).findById(employee.getId());
        verifyNoInteractions(users);
    }

    private Message<?> connect(String token) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + token);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
