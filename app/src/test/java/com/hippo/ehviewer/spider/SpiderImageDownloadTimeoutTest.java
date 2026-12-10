package com.hippo.ehviewer.spider;

import com.hippo.ehviewer.client.BrowsingPriority;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SpiderImageDownloadTimeoutTest {
    @Test
    public void activeTransferCanOutlastTheConfiguredIdleTimeout() throws Exception {
        byte[] chunk = new byte[4096];
        byte[] chunkHeader = (Integer.toHexString(chunk.length) + "\r\n").getBytes(StandardCharsets.US_ASCII);
        byte[] lineEnd = "\r\n".getBytes(StandardCharsets.US_ASCII);
        int chunkCount = 12;
        int bodySize = chunkCount * chunk.length;
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            FutureTask<Void> transfer = new FutureTask<>(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    socket.setTcpNoDelay(true);
                    var input = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.US_ASCII));
                    String line;
                    while ((line = input.readLine()) != null && !line.isEmpty()) {
                        // Consume the request headers before streaming the response.
                    }
                    var output = socket.getOutputStream();
                    output.write(("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked"
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    for (int i = 0; i < chunkCount; i++) {
                        if (i > 0) Thread.sleep(200);
                        output.write(chunkHeader);
                        output.write(chunk);
                        output.write(lineEnd);
                        output.flush();
                    }
                    output.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                }
                return null;
            });
            Thread serverThread = new Thread(transfer, "image-test-server");
            serverThread.setDaemon(true);
            serverThread.start();
            Request request = new Request.Builder()
                    .url("http://127.0.0.1:" + server.getLocalPort() + "/image").build();
            // 12 chunks 200 ms apart take longer than the 1 s idle timeout in total.
            SpiderQueen.IdleTimeoutClient idle =
                    SpiderQueen.idleTimeoutClient(new OkHttpClient(), 1);
            Call call = BrowsingPriority.downloadCall(idle.client, request, () -> false);
            try (Response response = call.execute()) {
                assertEquals(bodySize, response.body().bytes().length);
                assertFalse(idle.timedOut.get());
                transfer.get(5, TimeUnit.SECONDS);
            } finally {
                transfer.cancel(true);
            }
        }
    }

    @Test
    public void reusedConnectionUsesTheCurrentIdleTimeout() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("warm up"));
            server.enqueue(new MockResponse().setBody("image").setBodyDelay(500, TimeUnit.MILLISECONDS));
            server.enqueue(new MockResponse().setBody("stalled").setBodyDelay(1500, TimeUnit.MILLISECONDS));
            OkHttpClient base = new OkHttpClient.Builder().readTimeout(150, TimeUnit.MILLISECONDS).build();
            Request request = new Request.Builder().url(server.url("/image")).build();
            try (Response response = base.newCall(request).execute()) {
                assertEquals("warm up", response.body().string());
            }

            SpiderQueen.IdleTimeoutClient image = SpiderQueen.idleTimeoutClient(base, 1);
            try (Response response = BrowsingPriority.downloadCall(image.client, request, () -> false).execute()) {
                assertEquals("image", response.body().string());
            }
            // The socket read timeout and the idle watch both fire at 1 s; either aborts the stall.
            SpiderQueen.IdleTimeoutClient stalled = SpiderQueen.idleTimeoutClient(base, 1);
            try (Response response = BrowsingPriority.downloadCall(stalled.client, request, () -> false).execute()) {
                IOException failure = assertThrows(IOException.class, () -> response.body().string());
                assertTrue(stalled.timedOut.get() || SpiderQueen.isIdleTimeoutFailure(failure));
            }
            assertEquals(0, server.takeRequest().getSequenceNumber());
            assertEquals(1, server.takeRequest().getSequenceNumber());
            assertEquals(2, server.takeRequest().getSequenceNumber());
        }
    }
}
