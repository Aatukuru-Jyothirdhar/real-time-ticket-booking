package dev.ticketing;

import java.time.Clock;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SeatControllerTest {
    private static final String SHOW = "/api/shows/1";
    private final SeatEvents events = new SeatEvents();
    private final SeatService service = new SeatService(Clock.systemUTC(), events);
    private final MockMvc api = MockMvcBuilders.standaloneSetup(new SeatController(service, events)).build();

    @Test
    void holdsArePersonalizedBySessionAndConflictsReturn409() throws Exception {
        MockHttpSession alice = new MockHttpSession();
        MockHttpSession bob = new MockHttpSession();
        String selection = "{\"seatIds\":[\"A1\"]}";

        api.perform(get(SHOW + "/seats").session(alice))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.seats.length()").value(50))
                .andExpect(jsonPath("$.seats[0].id").value("A1"))
                .andExpect(jsonPath("$.seats[0].status").value("AVAILABLE"));
        api.perform(post(SHOW + "/hold").session(alice)
                        .contentType(MediaType.APPLICATION_JSON).content(selection))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seats[0].mine").value(true))
                .andExpect(jsonPath("$.seats[0].expiresAt").isNumber());
        api.perform(post(SHOW + "/hold").session(bob)
                        .contentType(MediaType.APPLICATION_JSON).content(selection))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString());
        api.perform(delete(SHOW + "/hold").session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seats[0].status").value("HELD"))
                .andExpect(jsonPath("$.seats[0].mine").value(false));
        api.perform(delete(SHOW + "/hold").session(alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seats[0].status").value("AVAILABLE"));
    }

    @Test
    void streamAnnouncesChangesWithoutSendingPersonalizedSeatData() throws Exception {
        var stream = api.perform(get(SHOW + "/events"))
                .andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn().getResponse();
        String ready = "event:ready\ndata: 1\n\n";
        String update = "event:seats-changed\ndata: 1\n\n";
        assertEquals(ready, stream.getContentAsString());
        service.hold("alice", List.of("A1", "A2"));
        events.broadcast();
        assertEquals(ready + update, stream.getContentAsString());
        service.release("alice");
        events.broadcast();
        assertEquals(ready + update + update, stream.getContentAsString());
    }

    @Test
    void invalidSelectionsAndMalformedJsonReturn400() throws Exception {
        for (String body : new String[]{"{}", "{", "{\"seatIds\":[\"Z99\"]}"}) {
            api.perform(post(SHOW + "/hold").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isString());
        }
    }
}
