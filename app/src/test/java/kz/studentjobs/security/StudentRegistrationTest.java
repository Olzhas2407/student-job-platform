package kz.studentjobs.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.studentjobs.config.Application;
import kz.studentjobs.domain.ApplicationEligibilityPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class StudentRegistrationTest {
    @MockitoBean private ApplicationEligibilityPort eligibility;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder encoder;

    private static final String PASSWORD = "testing-password-123";

    @Test
    void registrationPersistsHashedPasswordAndAllowsRealJwtLogin() throws Exception {
        String username = username();
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username, username + "@example.com", PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String stored = jdbc.queryForObject(
                "SELECT password_hash FROM student_account WHERE username = ?", String.class, username);
        assertNotEquals(PASSWORD, stored);
        assertTrue(stored.startsWith("{bcrypt}"));
        assertTrue(encoder.matches(PASSWORD, stored));

        String token = login(username.toUpperCase(java.util.Locale.ROOT), PASSWORD);
        mvc.perform(get("/api/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.authorities[0]").value("ROLE_STUDENT"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateCaseInsensitiveUsernameEmailAndReservedNameReturn409() throws Exception {
        String username = username();
        register(username, username + "@example.com");
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username.toUpperCase(java.util.Locale.ROOT),
                                username() + "@example.com", PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username(), username.toUpperCase(java.util.Locale.ROOT)
                                + "@EXAMPLE.COM", PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration("MANAGER", username() + "@example.com", PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRegistrationReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username(), "invalid-email", "short")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username(), username() + "@example.com", "я".repeat(40))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentOwnsApplicationsAndCannotBecomeManager() throws Exception {
        String first = username();
        String second = username();
        // Even if a client submits role=MANAGER, registration creates only STUDENT.
        register(first, first + "@example.com");
        register(second, second + "@example.com");
        String firstToken = login(first, PASSWORD);
        String secondToken = login(second, PASSWORD);

        String key = "APP-" + UUID.randomUUID();
        String body = mvc.perform(post("/api/v1/applications")
                        .header("Authorization", bearer(firstToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("businessKey", key, "title", "Student job"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("id").asText();

        mvc.perform(get("/api/v1/applications/" + id).header("Authorization", bearer(firstToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/applications/" + id).header("Authorization", bearer(secondToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/applications/mine").header("Authorization", bearer(firstToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/v1/applications/mine").header("Authorization", bearer(secondToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/v1/applications/" + id + "/submit").header("Authorization", bearer(firstToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/applications/mine")).andExpect(status().isUnauthorized());

        // The original dev staff can still log in repeatedly and submit.
        login("manager", "student-dev");
        String manager = login("manager", "student-dev");
        mvc.perform(post("/api/v1/applications/" + id + "/submit").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    private void register(String username, String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registration(username, email, PASSWORD)))
                .andExpect(status().isCreated());
    }

    private String registration(String username, String email, String password) throws Exception {
        return json.writeValueAsString(Map.of("username", username, "email", email,
                "fullName", "Test Student", "password", password, "role", "MANAGER"));
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("accessToken").asText();
    }

    private String username() { return "student_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16); }
    private String bearer(String token) { return "Bearer " + token; }
}
