package com.connectly.media;

import com.connectly.block.service.BlockService;
import com.connectly.conversation.service.ConversationService;
import com.connectly.media.service.OrphanCleanup;
import com.connectly.media.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static java.nio.charset.StandardCharsets.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "connectly.media.max-image-size=128B", "connectly.media.max-video-size=64KB"
})
class MediaIntegrationTest {
    @TempDir
    static Path directory;

    @DynamicPropertySource
    static void storageLocation(DynamicPropertyRegistry properties) {
        properties.add("connectly.media.directory", () -> directory.toString());
    }

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
    private static final byte[] MP4 = HexFormat.of().parseHex("000000186674797069736f6d0000000069736f6d6d703432");
    private final HttpClient client = HttpClient.newHttpClient();
    private final String base;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final JsonMapper json;
    private final ConversationService conversations;
    private final BlockService blocks;
    private final FileStorage storage;
    private final OrphanCleanup cleanup;
    private long a, b, stranger, chat;

    @Autowired
    MediaIntegrationTest(@LocalServerPort int port, JdbcClient db, JwtEncoder encoder, JsonMapper json,
                         ConversationService conversations, BlockService blocks, FileStorage storage,
                         OrphanCleanup cleanup) {
        this.base = "http://127.0.0.1:" + port + "/api/media/";
        this.db = db;
        this.encoder = encoder;
        this.json = json;
        this.conversations = conversations;
        this.blocks = blocks;
        this.storage = storage;
        this.cleanup = cleanup;
    }

    private long user() {
        String name = "media_" + UUID.randomUUID().toString().substring(0, 8);
        return db.sql("""
                INSERT INTO users(username,email,password_hash,display_name)
                VALUES (?, ?, 'test-only', ?) RETURNING id
                """).params(name, name + "@example.test", name).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        a = user();
        b = user();
        stranger = user();
        chat = conversations.createDirect(a,b);
    }

    @AfterEach
    void teardown() {
        client.close();
        db.sql("DELETE FROM conversations WHERE id=?").param(chat).update();
        db.sql("DELETE FROM users WHERE id IN (?,?,?)").params(a,b,stranger).update();
    }

    private HttpRequest.Builder request(String path, long caller) {
        var builder = HttpRequest.newBuilder(URI.create(base + path));
        if (caller == 0) {
            return builder;
        }
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(caller))
                .issuedAt(now).expiresAt(now.plusSeconds(300)).build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return builder.header("Authorization", "Bearer " + token.getTokenValue());
    }

    private JsonNode upload(long caller, String filename, byte[] data, int status) throws Exception {
        var out = new ByteArrayOutputStream();
        out.write(("--boundary\r\nContent-Disposition: form-data; name=\"conversationId\"\r\n\r\n" + chat
                + "\r\n--boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename
                + "\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(UTF_8));
        out.write(data);
        out.write("\r\n--boundary--\r\n".getBytes(UTF_8));
        var request = request("upload",caller).header("Content-Type","multipart/form-data; boundary=boundary")
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        var result = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(status, result.statusCode());
        return json.readTree(result.body());
    }

    private HttpResponse<byte[]> get(long caller, long id, String range) throws Exception {
        var builder = request(Long.toString(id), caller);
        if (range != null) {
            builder.header("Range",range);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void spoofedExtensionAndClientMimeCannotOverrideContent() throws Exception {
        upload(a,"fake.jpg","<html>not an image</html>".getBytes(UTF_8),415);
        var result = upload(a,"fake.jpg",PNG,201);
        assertEquals("image/png",result.get("contentType").asString());
        assertFalse(result.has("storageKey"));
        long id = result.get("id").asLong();
        var response = get(b,id,null);
        assertEquals(200,response.statusCode());
        assertArrayEquals(PNG,response.body());
        assertEquals("image/png",response.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("nosniff",response.headers().firstValue("X-Content-Type-Options").orElseThrow());
        assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        assertEquals(id,conversations.messages(chat,b,null,0L,10).content().getFirst().mediaId());
        assertEquals(1,conversations.detail(chat,b).unreadCount());
        assertEquals("IMAGE",conversations.detail(chat,b).lastMessage().messageType());
        UUID key = key(id);
        assertFalse(storage.load(key).getFilename().contains("fake"));
        assertNotEquals(key,key(upload(a,"fake.jpg",PNG,201).get("id").asLong()));
    }

    @Test
    void rejectsWrongTypesEmptyAndTraversal() throws Exception {
        upload(a,"evil.mp4","%PDF-1.4".getBytes(UTF_8),415);
        upload(a,"file.webm",HexFormat.of().parseHex("1a45dfa34282886d6174726f736b61"),415);
        upload(a,"empty.png",new byte[0],400);
        upload(a,"../escape.png",PNG,400);
        upload(a,"..\\escape.png",PNG,400);
        assertTrue(conversations.messages(chat,b,null,0L,10).content().isEmpty());
    }

    @Test
    void capsDependOnDetectedTypeAndServletLimit() throws Exception {
        upload(a,"large.mp4",Arrays.copyOf(PNG,129),413);
        upload(a,"large.png",Arrays.copyOf(MP4,65537),413);
        byte[] atLimit = Arrays.copyOf(MP4,65536);
        atLimit[65535] = 42;
        long id = upload(a,"video",atLimit,201).get("id").asLong();
        assertArrayEquals(atLimit,get(b,id,null).body());
    }

    @Test
    void membershipPrecedesDownloadsAndRanges() throws Exception {
        long id = upload(a,"video.mp4",MP4,201).get("id").asLong();
        assertEquals(401,get(0,id,null).statusCode());
        assertEquals(404,get(stranger,id,"bytes=0-1").statusCode());
        assertEquals(404,get(b,Long.MAX_VALUE,null).statusCode());
        upload(stranger,"file.png",PNG,404);
        blocks.block(b,a);
        upload(a,"file.png",PNG,403);
    }

    @Test
    void videoRangesAndInvalidOffsets() throws Exception {
        long id = upload(a,"clip",MP4,201).get("id").asLong();
        var partial = get(b,id,"bytes=4-7");
        assertEquals(206,partial.statusCode());
        assertEquals("video/mp4",partial.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("bytes 4-7/24",partial.headers().firstValue("Content-Range").orElseThrow());
        assertArrayEquals("ftyp".getBytes(US_ASCII),partial.body());
        assertArrayEquals(Arrays.copyOfRange(MP4,20,24),get(b,id,"bytes=-4").body());
        assertEquals(416,get(b,id,"bytes=50-").statusCode());
    }

    @Test
    void otherAllowedSignatures() throws Exception {
        for (var entry : Map.of("image/jpeg","ffd8ffe000104a4649460001",
                "image/gif","47494638396101000100", "image/webp","524946460c000000574542505650384c00000000",
                "video/webm","1a45dfa3874282847765626d").entrySet()) {
            var result = upload(a,"example",HexFormat.of().parseHex(entry.getValue()),201);
            assertEquals(entry.getKey(),result.get("contentType").asString());
        }
    }

    private UUID key(long id) {
        return UUID.fromString(db.sql("SELECT storage_key FROM message_attachments WHERE id=?")
                .param(id).query(String.class).single());
    }

    @Test
    void cleanupOnlyDeletesExpiredUnreferencedManagedFiles() throws Exception {
        UUID linked = key(upload(a,"test.png",PNG,201).get("id").asLong());
        UUID stale = UUID.randomUUID();
        UUID recent = UUID.randomUUID();
        storage.store(stale,new ByteArrayInputStream(PNG),PNG.length);
        storage.store(recent,new ByteArrayInputStream(PNG),PNG.length);
        var old = FileTime.from(Instant.now().minusSeconds(90000));
        var unmanaged = Files.writeString(directory.resolve("unmanaged.txt"),"keep");
        Path orphan = storage.load(stale).getFile().toPath();
        Files.setLastModifiedTime(orphan, old);
        Files.setLastModifiedTime(storage.load(linked).getFile().toPath(),old);
        Files.setLastModifiedTime(unmanaged,old);
        cleanup.clean();
        assertFalse(Files.exists(orphan));
        assertTrue(Files.exists(unmanaged));
        assertTrue(storage.load(linked).exists());
        assertTrue(storage.load(recent).exists());
    }
}
