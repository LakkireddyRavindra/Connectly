package com.connectly.message;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

final class StompClient implements WebSocket.Listener, AutoCloseable {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private final WebSocket socket;
    private final StringBuilder buffer = new StringBuilder();
    private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
    private final CompletableFuture<Integer> closed = new CompletableFuture<>();
    private int subscription;

    StompClient(int port, String token) {
        socket = HTTP.newWebSocketBuilder().subprotocols("v12.stomp")
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), this).join();
        String auth = token == null ? "" : "Authorization:Bearer " + token + "\n";
        write("CONNECT\naccept-version:1.2\nhost:localhost\n" + auth + "\n");
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence text, boolean last) {
        buffer.append(text);
        if (last) {
            frames.add(buffer.toString());
            buffer.setLength(0);
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
        closed.complete(status);
        return null;
    }

    private void write(String frame) {
        socket.sendText(frame + '\0', true).join();
    }

    void sendToBroker() {
        write("SEND\ndestination:/topic/conversations/1\n\n{}");
    }

    void subscribe(String destination) {
        write("SUBSCRIBE\nid:" + (++subscription) + "\ndestination:" + destination + "\n\n");
    }

    void send(String destination, String json) {
        write("SEND\ndestination:/app/chat." + destination + "\ncontent-type:application/json\n\n" + json);
    }

    String expect(String command) throws InterruptedException {
        String frame = frames.poll(6, TimeUnit.SECONDS);
        assertNotNull(frame, "No " + command + " frame");
        assertEquals(command, frame.split("\n", 2)[0]);
        if ("ERROR".equals(command)) {
            // Spring closes the transport immediately after an ERROR frame.
            closed.orTimeout(5, TimeUnit.SECONDS).join();
        }
        return frame;
    }

    String payload(String queue) throws InterruptedException {
        String frame = expect("MESSAGE");
        assertTrue(frame.contains("\ndestination:/user/queue/" + queue + "\n"));
        return frame.substring(frame.indexOf("\n\n") + 2, frame.indexOf('\0'));
    }

    void expectSilence() throws InterruptedException {
        assertTrue(frames.poll(250, TimeUnit.MILLISECONDS) == null, "Unexpected frame");
    }

    void expectExpiry() throws Exception {
        assertEquals(1008, closed.get(7, TimeUnit.SECONDS));
    }

    @Override
    public void close() {
        if (!closed.isDone() && !socket.isOutputClosed()) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "").join();
        }
    }
}
