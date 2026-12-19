package com.connectly.media.storage;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SupabaseFileStorageTest {
    @Test
    void streamsPrivateObjectsAndRejectsFailedWrites() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var calls = new ConcurrentLinkedQueue<String>();
        var key = UUID.randomUUID();
        String path = "/connectly-media/" + key;
        byte[] file = {1, 2, 3};
        server.createContext("/", exchange -> {
            try (exchange) {
                String method = exchange.getRequestMethod();
                calls.add(method + " " + exchange.getRequestURI());
                boolean valid = "test".equals(exchange.getRequestHeaders().getFirst("apikey"));
                if (method.equals("POST")) {
                    valid &= java.util.Arrays.equals(file, exchange.getRequestBody().readAllBytes());
                }
                exchange.sendResponseHeaders(valid ? 200 : 403, file.length);
                exchange.getResponseBody().write(file);
            }
        });
        server.start();
        try (var client = HttpClient.newHttpClient()) {
            var jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
            when(jdbc.sql(anyString()).params("connectly-media", key.toString())
                    .query(Long.class).optional()).thenReturn(Optional.of(3L));
            String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
            var storage = new SupabaseFileStorage(jdbc, client, base, "test");
            storage.store(key, new ByteArrayInputStream(file), file.length);
            var resource = storage.load(key);
            assertEquals(3, resource.contentLength());
            for (int i = 0; i < 2; i++) {
                try (var stream = resource.getInputStream()) {
                    assertArrayEquals(file, stream.readAllBytes());
                }
            }
            storage.delete(key);
            assertEquals("POST " + path, calls.remove());
            assertEquals("GET /authenticated" + path, calls.remove());
            assertEquals("GET /authenticated" + path, calls.remove());
            assertEquals("DELETE " + path, calls.remove());
            var denied = new SupabaseFileStorage(jdbc, client, base, "invalid");
            assertThrows(IOException.class, () -> denied.store(key, new ByteArrayInputStream(file), file.length));
        } finally {
            server.stop(0);
        }
    }
}
