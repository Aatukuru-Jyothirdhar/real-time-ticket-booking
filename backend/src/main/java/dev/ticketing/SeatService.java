package dev.ticketing;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
class SeatService {
    private static final long HOLD_MS = Duration.ofMinutes(5).toMillis();
    private static final Set<String> BOOKED = Set.of(
            "A4", "A5", "B2", "B8", "C6", "C7", "C8", "D3", "E9");

    enum Status { AVAILABLE, HELD, BOOKED }
    record Seat(String id, int priceCents, Status status, boolean mine, Long expiresAt) {}
    record Snapshot(int showId, long serverTime, List<Seat> seats) {}
    private record Hold(String owner, long expiresAt) {}

    static class Conflict extends RuntimeException {
        Conflict(String message) {
            super(message);
        }
    }

    private final Clock clock;
    private final SeatEvents events;
    private final Map<String, Integer> prices = new LinkedHashMap<>();
    private final Map<String, Hold> holds = new HashMap<>();

    SeatService(Clock clock, SeatEvents events) {
        this.clock = clock;
        this.events = events;
        for (char row = 'A'; row <= 'E'; row++) {
            int price = switch (row) {
                case 'A', 'B' -> 8500;
                case 'C', 'D' -> 6500;
                default -> 4500;
            };
            for (int number = 1; number <= 10; number++) {
                prices.put(row + Integer.toString(number), price);
            }
        }
    }

    synchronized Snapshot seats(String owner) {
        long now = clock.millis();
        expire(now);
        return snapshot(owner, now);
    }

    // The monitor covers both the check and the write. This only works in one JVM.
    synchronized Snapshot hold(String owner, List<String> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 6
                || new HashSet<>(ids).size() != ids.size() || !prices.keySet().containsAll(ids)) {
            throw new IllegalArgumentException();
        }
        long now = clock.millis();
        expire(now);
        if (holds.values().stream().anyMatch(hold -> hold.owner().equals(owner))) {
            throw new Conflict("Release your current seats before choosing another group.");
        }
        if (ids.stream().anyMatch(id -> BOOKED.contains(id) || holds.containsKey(id))) {
            throw new Conflict("At least one seat is unavailable. Please check the updated map.");
        }

        // Only write once every seat in the group has passed validation.
        Hold hold = new Hold(owner, now + HOLD_MS);
        ids.forEach(id -> holds.put(id, hold));
        events.changed();
        return snapshot(owner, now);
    }

    synchronized Snapshot release(String owner) {
        long now = clock.millis();
        expire(now);
        if (holds.values().removeIf(hold -> hold.owner().equals(owner))) {
            events.changed();
        }
        return snapshot(owner, now);
    }

    @Scheduled(fixedDelay = 1000)
    synchronized void sweep() {
        expire(clock.millis());
    }

    private void expire(long now) {
        if (holds.values().removeIf(hold -> hold.expiresAt() <= now)) {
            events.changed();
        }
    }

    private Snapshot snapshot(String owner, long now) {
        List<Seat> seats = prices.entrySet().stream().map(entry -> {
            String id = entry.getKey();
            Hold hold = holds.get(id);
            if (hold != null) {
                return new Seat(id, entry.getValue(), Status.HELD, hold.owner().equals(owner), hold.expiresAt());
            }
            Status status = BOOKED.contains(id) ? Status.BOOKED : Status.AVAILABLE;
            return new Seat(id, entry.getValue(), status, false, null);
        }).toList();
        return new Snapshot(1, now, seats);
    }
}
