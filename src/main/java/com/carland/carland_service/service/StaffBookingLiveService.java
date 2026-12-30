package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffBookingArrival;
import com.carland.carland_service.dto.booking.StaffChatBookingContext;
import com.carland.carland_service.repository.BranchRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * tr: Şube başına açık ekran bağlantıları. Cron yok. Rezervasyon commit olunca o şubeye bir satır gider, əməliyyat poçtuna mail düşür və staff cihazına FCM gedir.
 * en: Open screen connections per branch. No cron. One line goes to that branch after the booking commits, the ops mailbox is mailed, and staff devices get FCM.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StaffBookingLiveService {

    /** Kong/nginx küçük satırı tamponda tutar. Bu dolgu tamponu doldurup satırı tarayıcıya iter. */
    private static final String FLUSH = "x".repeat(32 * 1024);

    private final ObjectMapper objectMapper;
    private final BookingCreatedMailService bookingCreatedMailService;
    private final StaffBookingPushService staffBookingPushService;
    private final BranchRepository branchRepository;
    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> open = new ConcurrentHashMap<>();
    /** Head admin: tüm şubelerin chat/arrival olayları tek hatta. */
    private final CopyOnWriteArrayList<SseEmitter> headOpen = new CopyOnWriteArrayList<>();
    /** Partner admin: yalnız o partnerin şubeleri. */
    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> partnerOpen = new ConcurrentHashMap<>();

    public SseEmitter listen(Long branchId) {
        SseEmitter emitter = new SseEmitter(0L);
        open.computeIfAbsent(branchId, id -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(branchId, emitter));
        emitter.onTimeout(() -> remove(branchId, emitter));
        emitter.onError(error -> remove(branchId, emitter));
        try {
            emitter.send(SseEmitter.event().comment("open"));
            push(emitter);
        } catch (Exception ex) {
            remove(branchId, emitter);
        }
        return emitter;
    }

    /** tr: Head için tüm şube olayları. en: All branch events for head. */
    public SseEmitter listenHead() {
        SseEmitter emitter = new SseEmitter(0L);
        headOpen.add(emitter);
        emitter.onCompletion(() -> headOpen.remove(emitter));
        emitter.onTimeout(() -> headOpen.remove(emitter));
        emitter.onError(error -> headOpen.remove(emitter));
        try {
            emitter.send(SseEmitter.event().comment("open"));
            push(emitter);
        } catch (Exception ex) {
            headOpen.remove(emitter);
        }
        return emitter;
    }

    /** tr: Partner admin için o partnerin bütün şube olayları. en: All of one partner's branch events. */
    public SseEmitter listenPartner(Long partnerId) {
        SseEmitter emitter = new SseEmitter(0L);
        partnerOpen.computeIfAbsent(partnerId, id -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removePartner(partnerId, emitter));
        emitter.onTimeout(() -> removePartner(partnerId, emitter));
        emitter.onError(error -> removePartner(partnerId, emitter));
        try {
            emitter.send(SseEmitter.event().comment("open"));
            push(emitter);
        } catch (Exception ex) {
            removePartner(partnerId, emitter);
        }
        return emitter;
    }

    public void publishAfterCommit(StaffBookingArrival arrival) {
        if (arrival == null || arrival.getBranchId() == null || arrival.getBookingId() == null) {
            return;
        }
        afterCommit(() -> {
            bookingCreatedMailService.send(arrival);
            staffBookingPushService.sendNewBooking(arrival);
            deliver(arrival);
            deliverRefresh(arrival.getBranchId(), null);
        });
    }

    /**
     * tr: İptal sonrası açık panele sessiz yenileme. Kart ve ses yok.
     * en: Silent refresh for open panels after a cancel. No card and no sound.
     */
    public void refreshAfterCommit(Long branchId) {
        refreshAfterCommit(branchId, null);
    }

    /**
     * tr: İptal veya gizleme sonrası açık panele yenileme. bookingId varsa kart ve zil o rezervasyonda kapanır.
     * en: Refresh for open panels after a cancel or hide. A bookingId closes that reservation card and ring.
     */
    public void refreshAfterCommit(Long branchId, Long bookingId) {
        if (branchId == null) {
            return;
        }
        afterCommit(() -> deliverRefresh(branchId, bookingId));
    }

    /**
     * tr: Şube sohbet kutusuna haber. fromRole=customer ise panel ses çalar; branch ve seen sadece listeyi yeniler.
     * en: Notifies the branch chat dock. fromRole=customer plays the sound; branch and seen only refresh the list.
     */
    public void publishChatAfterCommit(Long branchId, Long bookingId, String fromRole) {
        publishChatAfterCommit(branchId, bookingId, fromRole, null, 0);
    }

    /**
     * tr: Şube sohbet kutusuna haber. booking null ise aktif rezervasyon yok.
     * en: Notifies the branch chat dock. booking is null when no active booking exists.
     */
    public void publishChatAfterCommit(
            Long branchId,
            Long bookingId,
            String fromRole,
            StaffChatBookingContext booking,
            int otherActiveBookings) {
        if (branchId == null || bookingId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchId);
        payload.put("bookingId", bookingId);
        payload.put("fromRole", fromRole == null ? "" : fromRole);
        payload.put("booking", booking);
        payload.put("otherActiveBookings", otherActiveBookings);
        afterCommit(() -> deliverEvent(branchId, "chat", payload));
    }

    /**
     * tr: Birbaşa konuşma kutusu. bookingId yok; panel bu satırı rezervasyon listesine yazmaz.
     * en: Direct-thread dock event. No bookingId; the panel does not treat the row as a booking chat.
     */
    public void publishDirectChatAfterCommit(Long branchId, Long conversationId, String fromRole) {
        if (branchId == null || conversationId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchId);
        payload.put("conversationId", conversationId);
        payload.put("direct", true);
        payload.put("fromRole", fromRole == null ? "" : fromRole);
        afterCommit(() -> deliverEvent(branchId, "chat", payload));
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

    @Scheduled(fixedRate = 15000)
    public void heartbeat() {
        open.forEach((branchId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                    push(emitter);
                } catch (Exception ex) {
                    remove(branchId, emitter);
                }
            }
        });
        for (SseEmitter emitter : headOpen) {
            try {
                emitter.send(SseEmitter.event().comment("ping"));
                push(emitter);
            } catch (Exception ex) {
                headOpen.remove(emitter);
            }
        }
        partnerOpen.forEach((partnerId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                    push(emitter);
                } catch (Exception ex) {
                    removePartner(partnerId, emitter);
                }
            }
        });
    }

    private void deliver(StaffBookingArrival arrival) {
        String json;
        try {
            json = objectMapper.writeValueAsString(arrival);
        } catch (Exception ex) {
            log.warn("BOOKING_LIVE_SKIP | {}", ex.getMessage());
            return;
        }
        List<SseEmitter> emitters = open.get(arrival.getBranchId());
        if (emitters != null) {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().name("arrival").data(json));
                    push(emitter);
                } catch (Exception ex) {
                    remove(arrival.getBranchId(), emitter);
                }
            }
        }
        for (SseEmitter emitter : headOpen) {
            try {
                emitter.send(SseEmitter.event().name("arrival").data(json));
                push(emitter);
            } catch (Exception ex) {
                headOpen.remove(emitter);
            }
        }
        deliverPartner(arrival.getBranchId(), "arrival", json);
    }

    private void deliverRefresh(Long branchId, Long bookingId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (bookingId != null) {
            payload.put("bookingId", bookingId);
        }
        deliverEvent(branchId, "refresh", payload);
    }

    private void deliverEvent(Long branchId, String name, Map<String, Object> payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            log.warn("BOOKING_LIVE_SKIP | {}", ex.getMessage());
            return;
        }
        List<SseEmitter> emitters = open.get(branchId);
        if (emitters != null) {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().name(name).data(json));
                    push(emitter);
                } catch (Exception ex) {
                    remove(branchId, emitter);
                }
            }
        }
        for (SseEmitter emitter : headOpen) {
            try {
                emitter.send(SseEmitter.event().name(name).data(json));
                push(emitter);
            } catch (Exception ex) {
                headOpen.remove(emitter);
            }
        }
        deliverPartner(branchId, name, json);
    }

    private void deliverPartner(Long branchId, String name, String json) {
        Long partnerId = partnerIdOf(branchId);
        if (partnerId == null) {
            return;
        }
        List<SseEmitter> emitters = partnerOpen.get(partnerId);
        if (emitters == null) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(name).data(json));
                push(emitter);
            } catch (Exception ex) {
                removePartner(partnerId, emitter);
            }
        }
    }

    private Long partnerIdOf(Long branchId) {
        if (branchId == null) {
            return null;
        }
        return branchRepository.findByIdWithPartner(branchId)
                .map(branch -> branch.getPartner() == null ? null : branch.getPartner().getId())
                .orElse(null);
    }

    private static void push(SseEmitter emitter) throws IOException {
        emitter.send(SseEmitter.event().comment(FLUSH));
    }

    private void remove(Long branchId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = open.get(branchId);
        if (emitters == null) {
            return;
        }
        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            open.remove(branchId, emitters);
        }
    }

    private void removePartner(Long partnerId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = partnerOpen.get(partnerId);
        if (emitters == null) {
            return;
        }
        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            partnerOpen.remove(partnerId, emitters);
        }
    }
}
