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
import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static java.net.HttpURLConnection.HTTP_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.tomakehurst.wiremock.standalone.WireMockServerRunner;
import com.github.tomakehurst.wiremock.testsupport.WireMockTestClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class MultiInstanceAcceptanceTest {

  private static final String MAPPING_ID = "11111111-2222-3333-4444-555555555555";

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

    Path rootA = tempDir.resolve("instance-a");
    Path rootB = tempDir.resolve("instance-b");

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
  void healthIsServedOnEveryInstance() {
    assertThat(clientA.get("/__admin/health").statusCode(), is(HTTP_OK));
    assertThat(clientB.get("/__admin/health").statusCode(), is(HTTP_OK));
  }

  @Test
  void stubsAreIsolatedPerInstance() {
    clientA.addResponse(mapping("/only-on-a", "from-a"));

    assertThat(clientA.get("/only-on-a").statusCode(), is(HTTP_OK));
    assertThat(clientA.get("/only-on-a").content(), is("from-a"));
    assertThat(clientB.get("/only-on-a").statusCode(), is(HTTP_NOT_FOUND));
  }

  @Test
  void requestJournalIsIsolatedPerInstance() {
    clientA.addResponse(mapping("/only-on-a", "from-a"));
    clientA.get("/only-on-a");

    assertThat(clientA.get("/__admin/requests").content(), containsString("/only-on-a"));
    assertThat(clientB.get("/__admin/requests").content(), not(containsString("/only-on-a")));
  }

  @Test
  void savedMappingsAreStoredInOwnRootDirAndResetIsIsolated() throws Exception {
    Path rootA = tempDir.resolve("instance-a");
    Path rootB = tempDir.resolve("instance-b");

    clientA.addResponse(mappingWithId(MAPPING_ID, "/persisted-on-a", "persisted"));
    assertThat(clientA.postJson("/__admin/mappings/save", "{}").statusCode(), is(HTTP_OK));

    assertTrue(savedMappingFile(rootA, MAPPING_ID).isPresent());
    assertFalse(savedMappingFile(rootB, MAPPING_ID).isPresent());

    clientA.resetDefaultMappings();
    clientB.resetDefaultMappings();

    assertThat(clientA.get("/persisted-on-a").statusCode(), is(HTTP_OK));
    assertThat(clientA.get("/persisted-on-a").content(), is("persisted"));
    assertThat(clientB.get("/persisted-on-a").statusCode(), is(HTTP_NOT_FOUND));
  }

  @Test
  void filesAreIsolatedPerInstance() {
    assertThat(
        clientA.putWithBody("/__admin/files/a.txt", "content-a", "text/plain").statusCode(),
        is(HTTP_OK));

    assertThat(clientA.get("/__files/a.txt").statusCode(), is(HTTP_OK));
    assertThat(clientA.get("/__files/a.txt").content(), is("content-a"));
    assertThat(clientB.get("/__files/a.txt").statusCode(), is(HTTP_NOT_FOUND));
  }

  @Test
  void stopStopsAllInstances() {
    assertThat(runner.isRunning(), is(true));
    runner.stop();
    assertThat(runner.isRunning(), is(false));

    assertThrows(RuntimeException.class, () -> clientA.get("/__admin/health"));
    assertThrows(RuntimeException.class, () -> clientB.get("/__admin/health"));
  }

  @Test
  void derivedRootDirsAreUsedEndToEndWhenRootDirsNotProvided() throws Exception {
    Path baseRoot = tempDir.resolve("default-base");
    int port = findFreePort();

    WireMockServerRunner derivedRunner = new WireMockServerRunner();
    try {
      derivedRunner.run(
          "--ports",
          String.valueOf(port),
          "--root-dir",
          baseRoot.toAbsolutePath().toString(),
          "--disable-banner",
          "--max-request-journal",
          "20");

      WireMockTestClient client = new WireMockTestClient(port);
      client.addResponse(mapping("/default-root-scheme", "ok"));

      assertThat(client.get("/default-root-scheme").statusCode(), is(HTTP_OK));
      assertThat(client.get("/default-root-scheme").content(), is("ok"));
      assertTrue(Files.isDirectory(baseRoot.resolve(String.valueOf(port))));
    } finally {
      derivedRunner.stop();
    }
  }

  private static String mapping(String url, String body) {
    return mappingWithId(null, url, body);
  }

  private static Optional<Path> savedMappingFile(Path root, String mappingId) throws Exception {
    try (Stream<Path> paths = Files.list(root.resolve("mappings"))) {
      return paths.filter(path -> path.getFileName().toString().contains(mappingId)).findFirst();
    }
  }

  private static String mappingWithId(String id, String url, String body) {
    String idJson = id == null ? "" : "\"id\":\"" + id + "\",";
    return "{"
        + idJson
        + "\"request\":{\"method\":\"GET\",\"url\":\""
        + url
        + "\"},\"response\":{\"status\":200,\"body\":\""
        + body
        + "\"}}";
  }
}
