package dev.ticketing;

import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/shows/1")
class SeatController {
    record HoldRequest(List<String> seatIds) {}

    private final SeatService service;
    private final SeatEvents events;

    SeatController(SeatService service, SeatEvents events) {
        this.service = service;
        this.events = events;
    }

    @GetMapping("/seats")
    SeatService.Snapshot seats(HttpSession session, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return service.seats(session.getId());
    }

    @PostMapping(value = "/hold", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    SeatService.Snapshot hold(@RequestBody HoldRequest request, HttpSession session) {
        return service.hold(session.getId(), request.seatIds());
    }

    @DeleteMapping("/hold")
    SeatService.Snapshot release(HttpSession session) {
        return service.release(session.getId());
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no");
        return events.subscribe();
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> badSelection() {
        return Map.of("message", "Choose between one and six different seats from the map.");
    }

    @ExceptionHandler(SeatService.Conflict.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Map<String, String> conflict(SeatService.Conflict conflict) {
        return Map.of("message", conflict.getMessage());
    }
}
