package dev.ticketing;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
class SeatEvents {
    private final Set<SseEmitter> clients = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean pending = new AtomicBoolean();

    SseEmitter subscribe() {
        SseEmitter client = new SseEmitter(300_000L);
        client.onTimeout(() -> clients.remove(client));
        client.onCompletion(() -> clients.remove(client));
        client.onError(error -> clients.remove(client));
        clients.add(client);
        send(client, SseEmitter.event().name("ready").data("1"));
        return client;
    }

    void changed() {
        pending.set(true);
    }

    // Send from a scheduler so a slow connection never holds the seat service's lock.
    // Everyone gets just the show ID. Each browser fetches its own personalized map.
    @Scheduled(fixedDelay = 150)
    void broadcast() {
        if (pending.getAndSet(false)) {
            clients.forEach(client -> send(client, SseEmitter.event().name("seats-changed").data("1")));
        }
    }

    @Scheduled(fixedDelay = 15_000)
    void heartbeat() {
        clients.forEach(client -> send(client, SseEmitter.event().comment("keep-alive")));
    }

    private void send(SseEmitter client, SseEmitter.SseEventBuilder event) {
        try {
            client.send(event);
        } catch (IOException | IllegalStateException disconnected) {
            clients.remove(client);
        }
    }
}
