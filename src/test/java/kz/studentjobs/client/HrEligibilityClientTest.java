package kz.studentjobs.client;

import com.sun.net.httpserver.HttpServer;
import kz.studentjobs.config.DownstreamConfig;
import kz.studentjobs.config.DownstreamProperties;
import kz.studentjobs.domain.DownstreamRejected;
import kz.studentjobs.domain.DownstreamUnavailable;
import kz.studentjobs.handler.CorrelationFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class HrEligibilityClientTest {

    @Test
    void realSocketTimeoutAfter200ms() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/eligibility-checks", ex -> {
            calls.incrementAndGet();
            try {
                Thread.sleep(1000);
                ex.sendResponseHeaders(204, -1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                ex.close();
            }
        });
        server.start();
        try {
            assertThrows(DownstreamUnavailable.class,
                    () -> client(server, Duration.ofMillis(200)).checkBeforeSubmit("APP-1042"));
            assertEquals(1, calls.get());
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503, 504, 400, 401, 404, 409})
    void mapsStatusAndAttemptsPostExactlyOnce(int status) throws Exception {
        HttpServer server = server();
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<String> id = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        server.createContext("/eligibility-checks", ex -> {
            calls.incrementAndGet();
            id.set(ex.getRequestHeaders().getFirst(CorrelationFilter.HEADER));
            method.set(ex.getRequestMethod());
            ex.getRequestBody().readAllBytes();
            ex.sendResponseHeaders(status, -1);
            ex.close();
        });
        server.start();
        MDC.put(CorrelationFilter.KEY, "studentjobs-4421");
        try {
            Class<? extends RuntimeException> expected = status == 429 || status >= 500
                    ? DownstreamUnavailable.class : DownstreamRejected.class;
            assertThrows(expected, () -> client(server, Duration.ofSeconds(2)).checkBeforeSubmit("APP-1042"));
            assertEquals(1, calls.get());
            assertEquals("POST", method.get());
            assertEquals("studentjobs-4421", id.get());
        } finally {
            MDC.remove(CorrelationFilter.KEY);
            server.stop(0);
        }
    }

    private HttpServer server() throws Exception {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private HrEligibilityClient client(HttpServer server, Duration timeout) {
        var props = new DownstreamProperties(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), timeout);
        return new HrEligibilityClient(DownstreamConfig.downstream(RestClient.builder(), props));
    }
}
