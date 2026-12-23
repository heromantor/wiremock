/*
 * Copyright (C) 2026 Thomas Akehurst
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.github.tomakehurst.wiremock;

import static com.github.tomakehurst.wiremock.testsupport.Network.findFreePort;
import static java.net.HttpURLConnection.HTTP_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.github.tomakehurst.wiremock.standalone.WireMockServerRunner;
import com.github.tomakehurst.wiremock.testsupport.WireMockTestClient;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Path;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class MultiInstanceWebSocketIsolationTest {

  private static final long SILENCE_TIMEOUT_MILLIS = 500;
  private static final long MESSAGE_TIMEOUT_MILLIS = 5000;

  @TempDir Path tempDir;

  private WireMockServerRunner runner;

  private int portA;
  private int portB;

  private WireMockTestClient clientA;
  private WireMockTestClient clientB;

  @BeforeEach
  void setUp() {
    portA = findFreePort();
    portB = findFreePort();

    Path rootA = tempDir.resolve("ws-instance-a");
    Path rootB = tempDir.resolve("ws-instance-b");

    runner = new WireMockServerRunner();
    runner.run(
        "--ports",
        portA + "," + portB,
        "--root-dirs",
        rootA.toAbsolutePath() + "," + rootB.toAbsolutePath(),
        "--disable-banner",
        "--max-request-journal",
        "20");

    clientA = new WireMockTestClient(portA);
    clientB = new WireMockTestClient(portB);
  }

  @AfterEach
  void tearDown() {
    runner.stop();
  }

  @Test
  void mappingsEventIsBroadcastOnlyToItsOwnInstance() throws Exception {
    Events eventsA = connect(portA);
    Events eventsB = connect(portB);

    clientA.addResponse(mapping("/only-on-a"));

    awaitMessage(eventsA, "mappings");
    awaitSilence(eventsB);

    assertTrue(eventsA.messages.contains("mappings"));
    assertFalse(eventsB.messages.contains("mappings"));
  }

  @Test
  void matchedEventIsBroadcastOnlyToItsOwnInstance() throws Exception {
    Events eventsA = connect(portA);
    Events eventsB = connect(portB);

    clientB.addResponse(mapping("/only-on-b"));
    assertThat(clientB.get("/only-on-b").statusCode(), is(HTTP_OK));

    awaitMessage(eventsB, "matched");
    awaitSilence(eventsA);

    assertTrue(eventsB.messages.contains("matched"));
    assertFalse(eventsA.messages.contains("matched"));
  }

  @Test
  void filesEventIsBroadcastOnlyToItsOwnInstance() throws Exception {
    Events eventsA = connect(portA);
    Events eventsB = connect(portB);

    assertThat(
        clientA.putWithBody("/__admin/files/a.txt", "content-a", "text/plain").statusCode(),
        is(HTTP_OK));

    awaitMessage(eventsA, "files");
    awaitSilence(eventsB);

    assertTrue(eventsA.messages.contains("files"));
    assertFalse(eventsB.messages.contains("files"));
  }

  private Events connect(int port) throws Exception {
    Events listener = new Events();
    HttpClient.newHttpClient()
        .newWebSocketBuilder()
        .buildAsync(URI.create("ws://localhost:" + port + "/__admin/events"), listener)
        .get(5, TimeUnit.SECONDS);

    return listener;
  }

  private static void awaitMessage(Events events, String expected) throws InterruptedException {
    long deadline = System.currentTimeMillis() + MESSAGE_TIMEOUT_MILLIS;
    while (System.currentTimeMillis() < deadline) {
      if (events.messages.contains(expected)) {
        return;
      }
      Thread.sleep(50);
    }

    fail("Expected websocket message [" + expected + "], got: " + events.messages);
  }

  private static void awaitSilence(Events events) throws InterruptedException {
    Thread.sleep(SILENCE_TIMEOUT_MILLIS);
  }

  private static final class Events implements WebSocket.Listener {

    private final Queue<String> messages = new ConcurrentLinkedQueue<>();
    private final StringBuilder buffer = new StringBuilder();
    private final CompletableFuture<WebSocket> opened = new CompletableFuture<>();

    @Override
    public void onOpen(WebSocket webSocket) {
      opened.complete(webSocket);
      webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
      buffer.append(data);
      if (last) {
        messages.add(buffer.toString());
        buffer.setLength(0);
      }
      webSocket.request(1);
      return null;
    }
  }

  private static String mapping(String url) {
    return "{\"request\":{\"method\":\"GET\",\"url\":\""
        + url
        + "\"},\"response\":{\"status\":200,\"body\":\"ok\"}}";
  }
}
