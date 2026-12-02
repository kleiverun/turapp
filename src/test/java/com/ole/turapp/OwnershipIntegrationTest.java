package com.ole.turapp;

import com.jayway.jsonpath.JsonPath;
import com.ole.turapp.service.NationalParkService;
import com.ole.turapp.service.NatureReserveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real filter chain, JWTs, services and repositories against in-memory H2,
 * to prove that one user cannot reach another user's data. The overlay services are
 * mocked so that startup does not call Miljødirektoratet.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ownership;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class OwnershipIntegrationTest {

    private static final String POINTS_JSON =
            "{\"tripId\":%d,\"points\":[{\"latitude\":59.9,\"longitude\":10.7,\"recordedAt\":\"2026-09-19T16:09:38Z\"}]}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NationalParkService nationalParkService;

    @MockitoBean
    private NatureReserveService natureReserveService;

    private record Account(long id, String token) {}

    private Account alice;
    private Account bob;
    private long aliceTrip;
    private long aliceRoute;

    @BeforeEach
    void createAliceDataAndBob() throws Exception {
        alice = register();
        bob = register();

        aliceTrip = createdId(as(alice, post("/api/users/" + alice.id() + "/trips"))
                .content("{\"name\":\"Alice's hike\",\"notes\":\"private\"}"));
        mockMvc.perform(as(alice, post("/api/trackpoints")).content(POINTS_JSON.formatted(aliceTrip)))
                .andExpect(status().isCreated());
        aliceRoute = createdId(as(alice, post("/api/users/" + alice.id() + "/routes"))
                .content("{\"name\":\"Alice's route\",\"points\":["
                        + "{\"latitude\":59.9,\"longitude\":10.7},{\"latitude\":60.0,\"longitude\":10.8}]}"));
    }

    private Account register() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String body = mockMvc.perform(post("/api/users")
                        .contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\",\"displayName\":\"Hiker\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(((Number) JsonPath.read(body, "$.id")).longValue(), JsonPath.read(body, "$.token"));
    }

    private MockHttpServletRequestBuilder as(Account account, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + account.token()).contentType("application/json");
    }

    private long createdId(MockHttpServletRequestBuilder request) throws Exception {
        String body = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void assertAliceTripUnchanged() throws Exception {
        mockMvc.perform(as(alice, get("/api/users/" + alice.id() + "/trips/" + aliceTrip)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice's hike"))
                .andExpect(jsonPath("$.endedAt").isEmpty());
        mockMvc.perform(as(alice, get("/api/trips/" + aliceTrip + "/trackpoints")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(1));
    }

    @Test
    void owner_CanReachOwnData() throws Exception {
        assertAliceTripUnchanged();
        mockMvc.perform(as(alice, get("/api/routes/" + aliceRoute + "/points")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(2));
        mockMvc.perform(as(alice, get("/api/users/" + alice.id())))
                .andExpect(status().isOk());
    }

    @Test
    void otherUser_CannotReachTripThroughOwnUserIdInUrl() throws Exception {
        String url = "/api/users/" + bob.id() + "/trips/" + aliceTrip;

        mockMvc.perform(as(bob, get(url))).andExpect(status().isNotFound());
        mockMvc.perform(as(bob, patch(url)).content("{\"name\":\"Hacked\"}")).andExpect(status().isNotFound());
        mockMvc.perform(as(bob, post(url + "/end")).content("{}")).andExpect(status().isNotFound());
        mockMvc.perform(as(bob, delete(url))).andExpect(status().isNotFound());

        assertAliceTripUnchanged();
    }

    @Test
    void otherUser_CannotReachTripThroughOwnersUserIdInUrl() throws Exception {
        String url = "/api/users/" + alice.id() + "/trips/" + aliceTrip;

        mockMvc.perform(as(bob, get(url))).andExpect(status().isForbidden());
        mockMvc.perform(as(bob, delete(url))).andExpect(status().isForbidden());

        assertAliceTripUnchanged();
    }

    @Test
    void otherUser_CannotReadOrAddTrackPoints() throws Exception {
        mockMvc.perform(as(bob, get("/api/trips/" + aliceTrip + "/trackpoints")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(bob, post("/api/trackpoints")).content(POINTS_JSON.formatted(aliceTrip)))
                .andExpect(status().isNotFound());

        assertAliceTripUnchanged();
    }

    @Test
    void otherUser_CannotReadRoutePoints() throws Exception {
        mockMvc.perform(as(bob, get("/api/routes/" + aliceRoute + "/points")))
                .andExpect(status().isNotFound());
    }

    @Test
    void otherUser_CannotReadUserDetails() throws Exception {
        mockMvc.perform(as(bob, get("/api/users/" + alice.id())))
                .andExpect(status().isForbidden());
    }

    @Test
    void noToken_IsRejected() throws Exception {
        mockMvc.perform(get("/api/trips/" + aliceTrip + "/trackpoints"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/routes/" + aliceRoute + "/points"))
                .andExpect(status().is4xxClientError());
    }
}
