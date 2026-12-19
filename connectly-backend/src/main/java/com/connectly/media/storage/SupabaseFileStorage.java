package com.connectly.media.storage;

import com.connectly.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@Profile("render")
public class SupabaseFileStorage implements FileStorage {
    private static final String BUCKET = "connectly-media";
    private final JdbcClient db;
    private final HttpClient client;
    private final String endpoint;
    private final String secret;

    @Autowired
    public SupabaseFileStorage(JdbcClient db, @Value("${SUPABASE_PROJECT_REF}") String project,
                               @Value("${SUPABASE_SECRET_KEY}") String secret) {
        this(db, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                "https://" + project + ".supabase.co/storage/v1/object/", secret);
        if (!project.matches("[a-z0-9]+") || !secret.startsWith("sb_secret_")) {
            throw new IllegalArgumentException("Invalid Supabase project reference or secret key");
        }
    }

    SupabaseFileStorage(JdbcClient db, HttpClient client, String endpoint, String secret) {
        this.db = db;
        this.client = client;
        this.endpoint = endpoint;
        this.secret = secret;
    }

    private HttpRequest.Builder request(UUID key, boolean download) {
        String path = (download ? "authenticated/" : "") + BUCKET + "/" + key;
        return HttpRequest.newBuilder(URI.create(endpoint + path))
                .timeout(Duration.ofMinutes(2)).header("apikey", secret);
    }

    private <T> T send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        try {
            var response = client.send(request, handler);
            if (response.statusCode() / 100 != 2) {
                if (response.body() instanceof InputStream stream) stream.close();
                throw new IOException("Storage request failed with status " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Storage request interrupted", ex);
        }
    }

    @Override
    public void store(UUID key, InputStream data, long size) throws IOException {
        var body = HttpRequest.BodyPublishers.ofInputStream(() -> data);
        var upload = request(key, false).header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.fromPublisher(body, size)).build();
        send(upload, HttpResponse.BodyHandlers.discarding());
    }

    @Override
    public Resource load(UUID key) {
        // Read metadata only. Spring can reopen the stream for video byte ranges.
        long size = db.sql("""
                SELECT (metadata->>'size')::bigint FROM storage.objects
                WHERE bucket_id = ? AND name = ?
                """).params(BUCKET, key.toString()).query(Long.class).optional()
                .orElseThrow(() -> new ResourceNotFoundException("Media unavailable"));
        return new AbstractResource() {
            @Override public long contentLength() { return size; }
            @Override public String getDescription() { return "Private Connectly media"; }
            @Override public InputStream getInputStream() throws IOException {
                return send(request(key, true).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            }
        };
    }

    @Override
    public void visitOlderThan(Instant cutoff, Consumer<UUID> visitor) {
        db.sql("""
                SELECT name FROM storage.objects WHERE bucket_id = ? AND created_at < ?
                AND name ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                """).params(BUCKET, java.sql.Timestamp.from(cutoff)).query(String.class).list()
                .forEach(name -> visitor.accept(UUID.fromString(name)));
    }

    @Override
    public void delete(UUID key) throws IOException {
        send(request(key, false).DELETE().build(), HttpResponse.BodyHandlers.discarding());
    }
}
