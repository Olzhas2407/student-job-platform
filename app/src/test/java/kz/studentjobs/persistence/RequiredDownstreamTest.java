package kz.studentjobs.persistence;

import com.sun.net.httpserver.HttpServer;
import kz.studentjobs.config.Application;
import kz.studentjobs.config.ApplicationService;
import kz.studentjobs.domain.ApplicationId;
import kz.studentjobs.handler.CorrelationFilter;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@ExtendWith(OutputCaptureExtension.class)
class RequiredDownstreamTest {

    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final AtomicInteger RESPONSE = new AtomicInteger(204);
    private static final AtomicInteger DELAY = new AtomicInteger();
    private static final AtomicReference<String> CORRELATION = new AtomicReference<>();
    private static final AtomicReference<String> PAYLOAD = new AtomicReference<>();
    private static final ExecutorService EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private static final HttpServer SERVER = startServer();

    @Autowired private MockMvc mvc;
    @Autowired private ApplicationService service;
    @Autowired private JdbcTemplate jdbc;

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(EXECUTOR);
            server.createContext("/eligibility-checks", ex -> {
                CALLS.incrementAndGet();
                CORRELATION.set(ex.getRequestHeaders().getFirst(CorrelationFilter.HEADER));
                PAYLOAD.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                int status = RESPONSE.get();
                try {
                    Thread.sleep(DELAY.get());
                    ex.sendResponseHeaders(status, -1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    ex.close();
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        registry.add("app.downstream.base-url",
                () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @BeforeEach
    void reset() {
        CALLS.set(0);
        RESPONSE.set(204);
        DELAY.set(0);
        CORRELATION.set(null);
        PAYLOAD.set(null);
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
        EXECUTOR.shutdownNow();
    }

    @Test
    void downstream503LeavesDraftAndCarriesSameId(CapturedOutput output) throws Exception {
        UUID id = draft();
        RESPONSE.set(503);
        submit(id, "studentjobs-503")
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(CorrelationFilter.HEADER, "studentjobs-503"))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM"))
                .andExpect(jsonPath("$.message").value("downstream unavailable"))
                .andExpect(jsonPath("$.correlationId").value("studentjobs-503"));
        assertEquals("DRAFT", rowStatus(id));
        assertEquals(1, CALLS.get());
        assertEquals("studentjobs-503", CORRELATION.get());
        assertTrue(output.getAll().lines().anyMatch(line ->
                line.contains("correlationId=studentjobs-503") && line.contains("downstream unavailable")));
    }

    @Test
    void downstream400LeavesDraft() throws Exception {
        UUID id = draft();
        RESPONSE.set(400);
        submit(id, "studentjobs-400")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(header().string(CorrelationFilter.HEADER, "studentjobs-400"))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM_REJECTED"))
                .andExpect(jsonPath("$.message").value("downstream rejected the request"))
                .andExpect(jsonPath("$.correlationId").value("studentjobs-400"));
        assertEquals("DRAFT", rowStatus(id));
        assertEquals(1, CALLS.get());
        assertEquals("studentjobs-400", CORRELATION.get());
    }

    @Test
    void actualDevTimeoutLeavesDraft() throws Exception {
        UUID id = draft();
        DELAY.set(2600); // More than the unchanged dev timeout of 2s.
        submit(id, "studentjobs-timeout")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DOWNSTREAM"))
                .andExpect(jsonPath("$.correlationId").value("studentjobs-timeout"));
        assertEquals("DRAFT", rowStatus(id));
        assertEquals(1, CALLS.get());
    }

    @Test
    void successfulSubmitChangesRowAndRepeatDoesNotCallAgain() throws Exception {
        UUID id = draft();
        submit(id, "studentjobs-first")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        assertEquals("SUBMITTED", rowStatus(id));
        assertEquals(1, CALLS.get());
        assertEquals("studentjobs-first", CORRELATION.get());
        assertTrue(PAYLOAD.get().contains("\"businessKey\""));
        assertFalse(PAYLOAD.get().contains("private title"));
        RESPONSE.set(503);
        submit(id, "studentjobs-repeat")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        assertEquals("SUBMITTED", rowStatus(id));
        assertEquals(1, CALLS.get());
    }

    private UUID draft() {
        return service.register(ApplicationId.newId(), "APP-" + UUID.randomUUID(), "private title").id();
    }

    private String rowStatus(UUID id) {
        return jdbc.queryForObject("SELECT status FROM job_application WHERE id = ?", String.class, id);
    }

    private ResultActions submit(UUID id, String correlation) throws Exception {
        return mvc.perform(post("/api/v1/applications/" + id + "/submit")
                .with(jwt().jwt(jwt -> jwt.subject("manager"))
                        .authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                .header(CorrelationFilter.HEADER, correlation));
    }
}
