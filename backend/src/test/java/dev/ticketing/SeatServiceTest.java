package dev.ticketing;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeatServiceTest {
    private final TestClock clock = new TestClock();
    private final SeatService service = new SeatService(clock, new SeatEvents());

    @Test
    void onlyOneBuyerCanWinTheSameSeat() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> attempt("a", start));
            var second = pool.submit(() -> attempt("b", start));
            boolean firstWon = first.get(5, TimeUnit.SECONDS);
            boolean secondWon = second.get(5, TimeUnit.SECONDS);
            assertNotEquals(firstWon, secondWon);
            assertEquals(firstWon, seat("a", "A1").mine());
            assertEquals(secondWon, seat("b", "A1").mine());
        }
    }

    private boolean attempt(String owner, CyclicBarrier start) throws Exception {
        start.await(3, TimeUnit.SECONDS);
        try {
            service.hold(owner, List.of("A1"));
            return true;
        } catch (SeatService.Conflict lost) {
            return false;
        }
    }

    @Test
    void unavailableSeatsRejectTheEntireGroup() {
        service.hold("a", List.of("A1"));
        assertThrows(SeatService.Conflict.class, () -> service.hold("b", List.of("A2", "A1")));
        assertThrows(SeatService.Conflict.class, () -> service.hold("b", List.of("A2", "A4")));
        assertEquals(SeatService.Status.AVAILABLE, seat("b", "A2").status());
        assertTrue(seat("a", "A1").mine());
    }

    @Test
    void onlyTheOwnerCanReleaseAndOnlyOneGroupIsAllowedPerSession() {
        service.hold("a", List.of("A1", "A2"));
        assertThrows(SeatService.Conflict.class, () -> service.hold("a", List.of("A3")));
        service.release("b");
        assertFalse(seat("b", "A1").mine());
        assertTrue(seat("a", "A1").mine());
        service.release("a");
        service.release("a");
        service.hold("b", List.of("A1", "A2"));
        assertTrue(seat("b", "A2").mine());
    }

    @Test
    void newHoldCanStartAtExactExpiryEvenBeforeTheSweep() {
        service.hold("a", List.of("B5"));
        assertEquals(clock.millis() + 300_000, seat("a", "B5").expiresAt());
        clock.advance(299_999);
        assertThrows(SeatService.Conflict.class, () -> service.hold("b", List.of("B5")));
        clock.advance(1);
        service.hold("b", List.of("B5"));
        service.sweep();
        assertTrue(seat("b", "B5").mine());
        clock.advance(300_000);
        service.sweep();
        assertEquals(SeatService.Status.AVAILABLE, seat("b", "B5").status());
        assertNull(seat("b", "B5").expiresAt());
    }

    @Test
    void rejectsBadSeatIdsAndInvalidGroupSizes() {
        assertThrows(IllegalArgumentException.class, () -> service.hold("a", null));
        assertThrows(IllegalArgumentException.class, () -> service.hold("a", Arrays.asList("A1", null)));
        assertThrows(IllegalArgumentException.class, () -> service.hold("a", List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.hold("a", List.of("A1", "A1")));
        assertThrows(IllegalArgumentException.class, () -> service.hold("a", List.of("Z99")));
        assertThrows(IllegalArgumentException.class,
                () -> service.hold("a", List.of("A1", "A2", "A3", "A6", "A7", "A8", "A9")));
        service.hold("a", List.of("A1", "A2", "A3", "A6", "A7", "A8"));
        assertEquals(6, service.seats("a").seats().stream().filter(SeatService.Seat::mine).count());
    }

    private SeatService.Seat seat(String owner, String id) {
        return service.seats(owner).seats().stream()
                .filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
    }

    // Advance time in tests without sleeping for five minutes.
    private static class TestClock extends Clock {
        private Instant time = Instant.parse("2026-01-01T12:00:00Z");

        void advance(long millis) {
            time = time.plusMillis(millis);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(time, zone); }
        @Override public Instant instant() { return time; }
    }
}
