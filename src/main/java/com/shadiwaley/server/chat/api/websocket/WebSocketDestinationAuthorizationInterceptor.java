package com.shadiwaley.server.chat.api.websocket;

import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.security.ActorType;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WebSocketDestinationAuthorizationInterceptor implements ChannelInterceptor {
    private final FamilyChatRoomRepository rooms;

    @Override
    @Transactional(readOnly = true)
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor headers = StompHeaderAccessor.wrap(message);
        boolean subscribe = headers.getCommand() == StompCommand.SUBSCRIBE;
        if (!subscribe && headers.getCommand() != StompCommand.SEND) {
            return message;
        }
        if (!(headers.getUser() instanceof Authentication actor) || !actor.isAuthenticated()
                || headers.getDestination() == null) {
            throw denied();
        }
        String destination = headers.getDestination();
        boolean customer = actor.getDetails() == ActorType.CUSTOMER;
        boolean employee = actor.getDetails() == ActorType.EMPLOYEE;
        boolean admin = employee && (hasRole(actor, "ADMIN") || hasRole(actor, "SUPER_ADMIN"));
        boolean crm = employee && hasRole(actor, "CRM_AGENT");
        UUID actorId = parseId(actor.getName());

        String roomPrefix = null;
        if (subscribe && destination.startsWith("/topic/chat.room.")) {
            roomPrefix = "/topic/chat.room.";
        } else if (!subscribe && customer && destination.startsWith("/app/chat.send/")) {
            roomPrefix = "/app/chat.send/";
        } else if (!subscribe && customer && destination.startsWith("/app/chat.typing/")) {
            roomPrefix = "/app/chat.typing/";
        } else if (!subscribe && employee && destination.startsWith("/app/admin.chat.send/")) {
            roomPrefix = "/app/admin.chat.send/";
        }
        if (roomPrefix != null) {
            var room = rooms.findById(parseId(destination.substring(roomPrefix.length())))
                    .orElseThrow(WebSocketDestinationAuthorizationInterceptor::denied);
            if ((customer && (actorId.equals(room.getBoyUser().getId())
                    || actorId.equals(room.getGirlUser().getId())))
                    || admin || (crm && room.getAssignedEmployee() != null
                    && actorId.equals(room.getAssignedEmployee().getId()))) {
                return message;
            }
            throw denied();
        }
        if (subscribe) {
            for (String feed : new String[]{"/topic/admin.chat-monitor", "/topic/admin.communication-center"}) {
                if (destination.equals(feed) && admin) {
                    return message;
                }
                if (destination.startsWith(feed + ".employee.")) {
                    UUID owner = parseId(destination.substring((feed + ".employee.").length()));
                    boolean allowedRole = crm || (feed.endsWith("communication-center")
                            && employee && hasRole(actor, "SUPPORT_AGENT"));
                    if (admin || (allowedRole && actorId.equals(owner))) {
                        return message;
                    }
                }
            }
        }
        // Clients may only send to application handlers, never directly to broker topics/queues.
        throw denied();
    }

    private static boolean hasRole(Authentication actor, String role) {
        return actor.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }

    private static UUID parseId(String value) {
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equals(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Reject malformed IDs and broker wildcard destinations alike.
        }
        throw denied();
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("WebSocket destination access denied");
    }
}
