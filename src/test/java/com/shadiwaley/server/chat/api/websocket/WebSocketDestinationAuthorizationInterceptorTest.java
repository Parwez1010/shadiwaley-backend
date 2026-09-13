package com.shadiwaley.server.chat.api.websocket;

import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.security.ActorType;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebSocketDestinationAuthorizationInterceptorTest {
    private final FamilyChatRoomRepository rooms = mock(FamilyChatRoomRepository.class);
    private final WebSocketDestinationAuthorizationInterceptor interceptor =
            new WebSocketDestinationAuthorizationInterceptor(rooms);
    private final UUID roomId = UUID.randomUUID();
    private final UUID boyId = UUID.randomUUID();
    private final UUID girlId = UUID.randomUUID();
    private final UUID employeeId = UUID.randomUUID();
    private FamilyChatRoom room;

    @BeforeEach
    void setUp() {
        room = new FamilyChatRoom();
        UserAccount boy = new UserAccount();
        boy.setId(boyId);
        UserAccount girl = new UserAccount();
        girl.setId(girlId);
        EmployeeAccount employee = new EmployeeAccount();
        employee.setId(employeeId);
        room.setBoyUser(boy);
        room.setGirlUser(girl);
        room.setAssignedEmployee(employee);
        when(rooms.findById(roomId)).thenReturn(Optional.of(room));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/chat.room.", "/app/chat.send/", "/app/chat.typing/"})
    void onlyRoomMembersCanUseCustomerDestinations(String prefix) {
        StompCommand command = prefix.startsWith("/topic") ? StompCommand.SUBSCRIBE : StompCommand.SEND;
        allow(command, prefix + roomId, actor(boyId, ActorType.CUSTOMER, "USER"));
        allow(command, prefix + roomId, actor(girlId, ActorType.CUSTOMER, "USER"));
        deny(command, prefix + roomId, actor(UUID.randomUUID(), ActorType.CUSTOMER, "USER"));
        deny(command, prefix + UUID.randomUUID(), actor(boyId, ActorType.CUSTOMER, "USER"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/chat.room.", "/app/admin.chat.send/"})
    void employeeRoomAccessRequiresAdminOrAssignedCrm(String prefix) {
        StompCommand command = prefix.startsWith("/topic") ? StompCommand.SUBSCRIBE : StompCommand.SEND;
        for (String role : List.of("ADMIN", "SUPER_ADMIN")) {
            allow(command, prefix + roomId, actor(UUID.randomUUID(), ActorType.EMPLOYEE, role));
        }
        allow(command, prefix + roomId, actor(employeeId, ActorType.EMPLOYEE, "CRM_AGENT"));
        deny(command, prefix + roomId, actor(UUID.randomUUID(), ActorType.EMPLOYEE, "CRM_AGENT"));
        for (String role : List.of("SUPPORT_AGENT", "VERIFIER")) {
            deny(command, prefix + roomId, actor(employeeId, ActorType.EMPLOYEE, role));
        }
        room.setAssignedEmployee(null);
        deny(command, prefix + roomId, actor(employeeId, ActorType.EMPLOYEE, "CRM_AGENT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/admin.chat-monitor", "/topic/admin.communication-center"})
    void adminFeedsAreRestrictedAndEmployeeFeedsArePrivate(String feed) {
        var crm = actor(employeeId, ActorType.EMPLOYEE, "CRM_AGENT");
        var customer = actor(boyId, ActorType.CUSTOMER, "ADMIN");
        allow(StompCommand.SUBSCRIBE, feed, actor(employeeId, ActorType.EMPLOYEE, "ADMIN"));
        deny(StompCommand.SUBSCRIBE, feed, crm);
        deny(StompCommand.SUBSCRIBE, feed, customer);
        allow(StompCommand.SUBSCRIBE, feed + ".employee." + employeeId, crm);
        deny(StompCommand.SUBSCRIBE, feed + ".employee." + UUID.randomUUID(), crm);
        deny(StompCommand.SUBSCRIBE, feed + ".employee." + employeeId, customer);
        deny(StompCommand.SUBSCRIBE, feed + ".employee." + employeeId,
                actor(employeeId, ActorType.EMPLOYEE, "VERIFIER"));
    }

    @Test
    void supportCanSubscribeToOwnCommunicationFeedOnly() {
        var support = actor(employeeId, ActorType.EMPLOYEE, "SUPPORT_AGENT");
        allow(StompCommand.SUBSCRIBE, "/topic/admin.communication-center.employee." + employeeId, support);
        deny(StompCommand.SUBSCRIBE, "/topic/admin.chat-monitor.employee." + employeeId, support);
        deny(StompCommand.SUBSCRIBE, "/topic/admin.communication-center", support);
        deny(StompCommand.SUBSCRIBE, "/topic/admin.communication-center.employee." + UUID.randomUUID(), support);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/chat.room.", "/app/chat.send/", "/app/chat.typing/",
            "/app/admin.chat.send/"})
    void roomDestinationMustContainOnlyAnExactRoomId(String prefix) {
        StompCommand command = prefix.startsWith("/topic") ? StompCommand.SUBSCRIBE : StompCommand.SEND;
        var actor = prefix.contains("admin")
                ? actor(employeeId, ActorType.EMPLOYEE, "ADMIN") : actor(boyId, ActorType.CUSTOMER, "USER");
        for (String suffix : List.of("", "*", "**", "1-1-1-1-1", roomId + "/extra", roomId + ".*")) {
            deny(command, prefix + suffix, actor);
        }
        verifyNoInteractions(rooms);
    }

    @Test
    void membershipAndAssignmentAreCheckedAgainForEachFrame() {
        var crm = actor(employeeId, ActorType.EMPLOYEE, "CRM_AGENT");
        allow(StompCommand.SEND, "/app/admin.chat.send/" + roomId, crm);
        room.setAssignedEmployee(null);
        deny(StompCommand.SEND, "/app/admin.chat.send/" + roomId, crm);
        deny(StompCommand.SUBSCRIBE, "/topic/chat.room." + roomId, crm);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/**", "/topic/chat.room.*", "/topic/chat.room.bad",
            "/topic/admin.chat-monitor.employee.*", "/queue/private", "/user/queue/private", "/app/unknown", ""})
    void unknownPrivateAndWildcardDestinationsAreDenied(String destination) {
        for (StompCommand command : List.of(StompCommand.SEND, StompCommand.SUBSCRIBE)) {
            deny(command, destination, actor(employeeId, ActorType.EMPLOYEE, "SUPER_ADMIN"));
        }
    }

    @Test
    void directBrokerSendsAndWrongActorApplicationSendsAreDenied() {
        var customer = actor(boyId, ActorType.CUSTOMER, "USER");
        var admin = actor(employeeId, ActorType.EMPLOYEE, "ADMIN");
        deny(StompCommand.SEND, "/topic/chat.room." + roomId, customer);
        deny(StompCommand.SEND, "/topic/admin.chat-monitor", admin);
        deny(StompCommand.SEND, "/app/admin.chat.send/" + roomId, customer);
        deny(StompCommand.SEND, "/app/chat.send/" + roomId, admin);
        deny(StompCommand.SEND, "/app/chat.typing/" + roomId, admin);
    }

    @Test
    void requiresAuthenticatedPrincipalAndDestinationButAllowsLifecycleFrames() {
        for (StompCommand command : List.of(StompCommand.SEND, StompCommand.SUBSCRIBE)) {
            deny(command, "/topic/chat.room." + roomId, null);
            deny(command, null, actor(boyId, ActorType.CUSTOMER, "USER"));
            deny(command, "/topic/chat.room." + roomId,
                    new UsernamePasswordAuthenticationToken(boyId, null));
        }
        for (StompCommand command : List.of(StompCommand.CONNECT, StompCommand.DISCONNECT, StompCommand.UNSUBSCRIBE)) {
            allow(command, null, null);
        }
    }

    private UsernamePasswordAuthenticationToken actor(UUID id, ActorType type, String role) {
        var actor = new UsernamePasswordAuthenticationToken(id, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        actor.setDetails(type);
        return actor;
    }

    private Message<?> frame(StompCommand command, String destination, UsernamePasswordAuthenticationToken actor) {
        var headers = StompHeaderAccessor.create(command);
        headers.setDestination(destination);
        headers.setUser(actor);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    private void allow(StompCommand command, String destination, UsernamePasswordAuthenticationToken actor) {
        Message<?> message = frame(command, destination, actor);
        assertThat(interceptor.preSend(message, null)).isSameAs(message);
    }

    private void deny(StompCommand command, String destination, UsernamePasswordAuthenticationToken actor) {
        assertThatThrownBy(() -> interceptor.preSend(frame(command, destination, actor), null))
                .isInstanceOf(AccessDeniedException.class);
    }
}
