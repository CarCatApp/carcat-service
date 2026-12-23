package com.carland.carland_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * tr: Sohbet canlı hattı (SSE). Rezervasyon anahtarı {@code b:} , birbaşa konuşma {@code d:}.
 *     Aynı yayın, aynı ping. new_message / message_deleted / delivery / read / typing / presence.
 * en: Chat live line (SSE). Booking key is {@code b:}, a direct thread is {@code d:}.
 *     Same publish path, same ping. new_message / message_deleted / delivery / read / typing / presence.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingChatLiveService {

    private static final String FLUSH = "x".repeat(32 * 1024);

    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Listener>> open = new ConcurrentHashMap<>();

    public SseEmitter listen(Long bookingId, String viewerRole) {
        return listen(bookingChannel(bookingId), viewerRole);
    }

    /** tr: Rezervasyonsuz şube–müşteri hattı. en: Branch–customer line with no booking. */
    public SseEmitter listenDirect(Long conversationId, Long branchId, String viewerRole) {
        return listen(directChannel(conversationId, branchId), viewerRole);
    }

    /** Karşı taraf (farklı rol) canlı dinliyor mu? */
    public boolean hasPeerListener(Long bookingId, String myRole) {
        return hasPeerListener(bookingChannel(bookingId), myRole);
    }

    public boolean hasDirectPeerListener(Long conversationId, String myRole) {
        return hasPeerListener(directChannel(conversationId, null), myRole);
    }

    public void publishTimeProposalAfterCommit(Long bookingId, Object messageView) {
        Channel channel = bookingChannel(bookingId);
        if (channel == null || messageView == null) {
            return;
        }
        afterCommit(() -> publish(channel, "time_proposal", Map.of(
                "event", "time_proposal",
                "reservationId", channel.publicId(),
                "message", messageView)));
    }

    public void publishNewMessageAfterCommit(Long bookingId, Object messageView) {
        publishNewMessageAfterCommit(bookingChannel(bookingId), messageView);
    }

    public void publishDirectNewMessageAfterCommit(Long conversationId, Long branchId, Object messageView) {
        publishNewMessageAfterCommit(directChannel(conversationId, branchId), messageView);
    }

    public void publishDeletedAfterCommit(Long bookingId, String clientMessageId, String serverId) {
        publishDeletedAfterCommit(bookingChannel(bookingId), clientMessageId, serverId);
    }

    public void publishDirectDeletedAfterCommit(
            Long conversationId, Long branchId, String clientMessageId, String serverId) {
        publishDeletedAfterCommit(directChannel(conversationId, branchId), clientMessageId, serverId);
    }

    public void publishDelivery(Long bookingId, String clientMessageId, String serverId, String delivery) {
        publishDelivery(bookingChannel(bookingId), clientMessageId, serverId, delivery);
    }

    public void publishDirectDelivery(
            Long conversationId, Long branchId, String clientMessageId, String serverId, String delivery) {
        publishDelivery(directChannel(conversationId, branchId), clientMessageId, serverId, delivery);
    }

    public void publishRead(Long bookingId, List<String> clientMessageIds) {
        publishRead(bookingChannel(bookingId), clientMessageIds);
    }

    public void publishDirectRead(Long conversationId, Long branchId, List<String> clientMessageIds) {
        publishRead(directChannel(conversationId, branchId), clientMessageIds);
    }

    public void publishTyping(Long bookingId, String authorId, String fromRole, boolean isTyping) {
        publishTyping(bookingChannel(bookingId), authorId, fromRole, isTyping);
    }

    public void publishDirectTyping(
            Long conversationId, Long branchId, String authorId, String fromRole, boolean isTyping) {
        publishTyping(directChannel(conversationId, branchId), authorId, fromRole, isTyping);
    }

    private SseEmitter listen(Channel channel, String viewerRole) {
        SseEmitter emitter = new SseEmitter(0L);
        if (channel == null) {
            emitter.complete();
            return emitter;
        }
        Listener listener = new Listener(emitter, viewerRole == null ? "" : viewerRole, channel.branchId());
        open.computeIfAbsent(channel.key(), id -> new CopyOnWriteArrayList<>()).add(listener);
        emitter.onCompletion(() -> remove(channel, listener));
        emitter.onTimeout(() -> remove(channel, listener));
        emitter.onError(error -> remove(channel, listener));
        try {
            emitter.send(SseEmitter.event().comment("open"));
            push(emitter);
            sendSnapshot(channel, listener);
            listener.announced = true;
            if (hasRole(channel, listener.role)) {
                publishPresence(channel, listener.role, true, listener);
            }
        } catch (Exception ex) {
            remove(channel, listener);
        }
        return emitter;
    }

    private boolean hasPeerListener(Channel channel, String myRole) {
        if (channel == null || myRole == null) {
            return false;
        }
        List<Listener> emitters = open.get(channel.key());
        if (emitters == null || emitters.isEmpty()) {
            return false;
        }
        for (Listener listener : emitters) {
            if (listener.role != null && !listener.role.isBlank() && !myRole.equals(listener.role)) {
                return true;
            }
        }
        return false;
    }

    private void publishNewMessageAfterCommit(Channel channel, Object messageView) {
        if (channel == null || messageView == null) {
            return;
        }
        Map<String, Object> payload = eventPayload(channel, "new_message");
        payload.put("message", messageView);
        afterCommit(() -> publish(channel, "new_message", payload));
    }

    private void publishDeletedAfterCommit(Channel channel, String clientMessageId, String serverId) {
        if (channel == null || serverId == null || serverId.isBlank()) {
            return;
        }
        Map<String, Object> payload = eventPayload(channel, "message_deleted");
        payload.put("clientMessageId", clientMessageId);
        payload.put("serverId", serverId);
        afterCommit(() -> publish(channel, "message_deleted", payload));
    }

    private void publishDelivery(Channel channel, String clientMessageId, String serverId, String delivery) {
        if (channel == null || clientMessageId == null) {
            return;
        }
        Map<String, Object> payload = eventPayload(channel, "message_delivery");
        payload.put("clientMessageId", clientMessageId);
        payload.put("serverId", serverId);
        payload.put("delivery", delivery);
        publishNowOrAfterCommit(channel, "message_delivery", payload);
    }

    private void publishRead(Channel channel, List<String> clientMessageIds) {
        if (channel == null || clientMessageIds == null || clientMessageIds.isEmpty()) {
            return;
        }
        Map<String, Object> payload = eventPayload(channel, "message_read");
        payload.put("clientMessageIds", new ArrayList<>(clientMessageIds));
        payload.put("delivery", "seen");
        publishNowOrAfterCommit(channel, "message_read", payload);
    }

    private void publishTyping(Channel channel, String authorId, String fromRole, boolean isTyping) {
        if (channel == null) {
            return;
        }
        Map<String, Object> payload = eventPayload(channel, "typing");
        payload.put("authorId", authorId);
        payload.put("fromRole", fromRole);
        payload.put("isTyping", isTyping);
        publish(channel, "typing", payload);
    }

    private Map<String, Object> eventPayload(Channel channel, String event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", event);
        if (channel.direct()) {
            if (channel.branchId() != null) {
                payload.put("branchId", channel.branchId());
            }
            payload.put("conversationId", channel.publicId());
            return payload;
        }
        payload.put("reservationId", channel.publicId());
        return payload;
    }

    private void publishNowOrAfterCommit(Channel channel, String eventName, Map<String, Object> payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            afterCommit(() -> publish(channel, eventName, payload));
        } else {
            publish(channel, eventName, payload);
        }
    }

    private void sendSnapshot(Channel channel, Listener listener) throws IOException {
        sendOne(channel, listener, presencePayload(channel, "customer", hasRole(channel, "customer")));
        sendOne(channel, listener, presencePayload(channel, "branch", hasRole(channel, "branch")));
    }

    private void publishPresence(Channel channel, String role, boolean online, Listener skip) {
        if (channel == null || role == null || role.isBlank()) {
            return;
        }
        publish(channel, "presence", presencePayload(channel, role, online), skip);
    }

    private Map<String, Object> presencePayload(Channel channel, String role, boolean online) {
        Map<String, Object> payload = eventPayload(channel, "presence");
        payload.put("role", role);
        payload.put("online", online);
        return payload;
    }

    private void sendOne(Channel channel, Listener listener, Map<String, Object> payload) throws IOException {
        try {
            String json = objectMapper.writeValueAsString(payload);
            listener.emitter.send(SseEmitter.event().name("presence").data(json));
            push(listener.emitter);
        } catch (Exception ex) {
            remove(channel, listener);
            if (ex instanceof IOException io) {
                throw io;
            }
            throw new IOException(ex);
        }
    }

    private boolean hasRole(Channel channel, String role) {
        List<Listener> emitters = open.get(channel.key());
        if (emitters == null || emitters.isEmpty() || role == null) {
            return false;
        }
        for (Listener listener : emitters) {
            if (role.equals(listener.role)) {
                return true;
            }
        }
        return false;
    }

    private void publish(Channel channel, String eventName, Map<String, Object> payload) {
        publish(channel, eventName, payload, null);
    }

    private void publish(Channel channel, String eventName, Map<String, Object> payload, Listener skip) {
        if (channel == null) {
            return;
        }
        List<Listener> emitters = open.get(channel.key());
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            log.warn("CHAT_LIVE_SKIP | {}", ex.getMessage());
            return;
        }
        for (Listener listener : emitters) {
            if (listener == skip) {
                continue;
            }
            try {
                listener.emitter.send(SseEmitter.event().name(eventName).data(json));
                push(listener.emitter);
            } catch (Exception ex) {
                remove(channel, listener);
            }
        }
    }

    @Scheduled(fixedRate = 15000)
    public void heartbeat() {
        open.forEach((key, emitters) -> {
            for (Listener listener : emitters) {
                try {
                    listener.emitter.send(SseEmitter.event().comment("ping"));
                    push(listener.emitter);
                } catch (Exception ex) {
                    remove(channelOf(key), listener);
                }
            }
        });
    }

    private static void afterCommit(Runnable send) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private static void push(SseEmitter emitter) throws IOException {
        emitter.send(SseEmitter.event().comment(FLUSH));
    }

    private void remove(Channel channel, Listener listener) {
        if (channel == null) {
            return;
        }
        CopyOnWriteArrayList<Listener> emitters = open.get(channel.key());
        if (emitters == null) {
            return;
        }
        boolean removed = emitters.remove(listener);
        if (emitters.isEmpty()) {
            open.remove(channel.key(), emitters);
        }
        if (!removed || !listener.announced || hasRole(channel, listener.role)) {
            return;
        }
        Channel presence = channel;
        if (channel.direct() && channel.branchId() == null && listener.branchId != null) {
            presence = new Channel(channel.key(), channel.publicId(), true, listener.branchId);
        }
        publishPresence(presence, listener.role, false, null);
    }

    private static Channel bookingChannel(Long bookingId) {
        if (bookingId == null) {
            return null;
        }
        return new Channel("b:" + bookingId, Long.toString(bookingId), false, null);
    }

    private static Channel directChannel(Long conversationId, Long branchId) {
        if (conversationId == null) {
            return null;
        }
        String branch = branchId == null ? null : Long.toString(branchId);
        return new Channel("d:" + conversationId, Long.toString(conversationId), true, branch);
    }

    private static Channel channelOf(String key) {
        boolean direct = key != null && key.startsWith("d:");
        String publicId = key == null || key.length() < 3 ? "" : key.substring(2);
        return new Channel(key, publicId, direct, null);
    }

    private record Channel(String key, String publicId, boolean direct, String branchId) {
    }

    private static final class Listener {
        private final SseEmitter emitter;
        private final String role;
        private final String branchId;
        private boolean announced;

        private Listener(SseEmitter emitter, String role, String branchId) {
            this.emitter = emitter;
            this.role = role;
            this.branchId = branchId;
        }
    }
}
