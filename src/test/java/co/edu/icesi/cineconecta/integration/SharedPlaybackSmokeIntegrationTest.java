package co.edu.icesi.cineconecta.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Opt-in HTTP/controller smoke against real Oracle and Atlas; cleans only its own new account/profile. */
@SpringBootTest(properties = {"cineconecta.mongo.ensure-indexes=false", "server.port=0"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "RUN_SHARED_PLAYBACK_SMOKE", matches = "true")
class SharedPlaybackSmokeIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired MongoTemplate mongo;

    private JsonNode response(MockHttpServletRequestBuilder request, int expected) throws Exception {
        return json.readTree(mvc.perform(request.accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object value) throws Exception {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(value));
    }

    @ParameterizedTest
    @CsvSource({"MV-tt0371746,Iron Man", "MV-tt0114709,Toy Story", "MV-tt0080321,AC/DC: Let There Be Rock"})
    void registrationPurchaseProfileAndDatasetPlaybackPersistAcrossBothDatabases(String contentId, String title) throws Exception {
        String email = "smoke." + UUID.randomUUID() + "@example.invalid";
        String password = UUID.randomUUID() + "Aa1!";
        Long accountId = null;
        try {
            var account = response(body(post("/api/auth/register"), Map.of(
                    "fullName", "Temporary shared playback smoke", "email", email, "password", password)), 201);
            accountId = account.path("accountId").asLong();
            var login = mvc.perform(post("/login").with(csrf()).accept(MediaType.APPLICATION_JSON)
                            .param("username", email).param("password", password))
                    .andExpect(status().isNoContent()).andReturn();
            var session = (MockHttpSession) login.getRequest().getSession(false);
            assertNotNull(session);
            var plans = response(get("/api/subscriptions/plans").session(session), 200);
            assertFalse(plans.isEmpty());
            response(body(post("/api/subscriptions/purchase").session(session), Map.of(
                    "planId", plans.get(0).path("planId").asLong(), "approvePayment", true)), 201);
            var profile = response(body(post("/api/profiles").session(session), Map.of(
                    "name", "Shared smoke", "maxAgeRating", 18)), 201);
            long profileId = profile.path("profileId").asLong();
            String base = "/api/profiles/" + profileId;
            var detail = response(get(base + "/catalog/" + contentId).session(session), 200);
            assertTrue(detail.toString().contains(title));
            var started = response(body(post(base + "/playback/sessions").session(session),
                    Map.of("contentId", contentId)), 201);
            String events = base + "/playback/sessions/" + started.path("sessionId").asText() + "/events";
            var seek = response(body(post(events).session(session), Map.of(
                    "seq", 1, "type", "SEEK", "positionSeconds", 120)), 200);
            assertEquals(120, seek.path("positionSeconds").asInt());
            assertEquals(0, seek.path("watchedSeconds").asInt());
            var paused = response(body(post(events).session(session), Map.of("seq", 2, "type", "PAUSE")), 200);
            assertFalse(paused.path("open").asBoolean());
            var pending = response(get(base + "/continue-watching").session(session), 200);
            assertEquals(1, pending.size());
            assertEquals(120, pending.get(0).path("positionSeconds").asInt());
            var resumed = response(body(post(base + "/playback/sessions").session(session),
                    Map.of("contentId", contentId)), 201);
            assertEquals(120, resumed.path("positionSeconds").asInt());
            assertNotEquals(started.path("sessionId"), resumed.path("sessionId"));
            assertEquals(1, mongo.getCollection("viewing_sessions").countDocuments(
                    new org.bson.Document("profileId", profileId).append("open", true)));
        } finally {
            // Also locates a partially committed registration by its unique synthetic email.
            var accounts = jdbc.queryForList("SELECT accountId FROM ACCOUNTS WHERE email = ?", Long.class, email);
            if (accountId == null && !accounts.isEmpty()) accountId = accounts.getFirst();
            if (accountId != null) {
                var profiles = jdbc.queryForList("SELECT profileId FROM PROFILES WHERE ACCOUNTS_accountId = ?",
                        Long.class, accountId);
                for (long profile : profiles) {
                    var own = Query.query(Criteria.where("profileId").is(profile));
                    mongo.remove(own, "viewing_progress");
                    mongo.remove(own, "viewing_sessions");
                    mongo.remove(own, "my_list");
                }
                jdbc.update("DELETE FROM PROFILES WHERE ACCOUNTS_accountId = ?", accountId);
                jdbc.update("DELETE FROM PAYMENTS WHERE SUBSCRIPTIONS_subscriptionId IN "
                        + "(SELECT subscriptionId FROM SUBSCRIPTIONS WHERE ACCOUNTS_accountId = ?)", accountId);
                jdbc.update("DELETE FROM SUBSCRIPTIONS WHERE ACCOUNTS_accountId = ?", accountId);
                jdbc.update("DELETE FROM ACCOUNTS WHERE accountId = ? AND email = ?", accountId, email);
            }
        }
    }
}
