package com.hippo.ehviewer.spider;

import com.hippo.ehviewer.client.BrowsingPriority;
import com.sun.net.httpserver.HttpServer;

import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class SpiderImageDownloadTimeoutTest {
    @Test
    public void activeTransferCanOutlastTheConfiguredReadTimeout() throws Exception {
        byte[] chunk = new byte[4096];
        int chunkCount = 12;
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/image", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (var output = exchange.getResponseBody()) {
                for (int i = 0; i < chunkCount; i++) {
                    if (i > 0) {
                        try {
                            Thread.sleep(200);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                    output.write(chunk);
                    output.flush();
                }
            }
        });
        server.start();
        try {
            Request request = new Request.Builder()
                    .url("http://127.0.0.1:" + server.getAddress().getPort() + "/image").build();
            OkHttpClient base = new OkHttpClient.Builder().callTimeout(100, TimeUnit.MILLISECONDS).build();
            OkHttpClient client = SpiderQueen.imageDownloadClient(base, 2);
            Call call = BrowsingPriority.downloadCall(client, request, () -> false);
            try (Response response = call.execute()) {
                assertEquals(chunkCount * chunk.length, response.body().bytes().length);
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void reusedConnectionUsesTheCurrentRequestTimeout() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("warm up"));
            server.enqueue(new MockResponse().setBody("image").setBodyDelay(500, TimeUnit.MILLISECONDS));
            server.enqueue(new MockResponse().setBody("stalled").setBodyDelay(1500, TimeUnit.MILLISECONDS));
            OkHttpClient base = new OkHttpClient.Builder().readTimeout(150, TimeUnit.MILLISECONDS).build();
            Request request = new Request.Builder().url(server.url("/image")).build();
            assertSame(base, SpiderQueen.imageDownloadClient(base, 0));
            try (Response response = base.newCall(request).execute()) {
                assertEquals("warm up", response.body().string());
            }

            OkHttpClient client = SpiderQueen.imageDownloadClient(base, 1);
            try (Response response = BrowsingPriority.downloadCall(client, request, () -> false).execute()) {
                assertEquals("image", response.body().string());
            }
            try (Response response = BrowsingPriority.downloadCall(client, request, () -> false).execute()) {
                assertThrows(SocketTimeoutException.class, () -> response.body().string());
            }
            assertEquals(0, server.takeRequest().getSequenceNumber());
            assertEquals(1, server.takeRequest().getSequenceNumber());
            assertEquals(2, server.takeRequest().getSequenceNumber());
        }
    }
}
