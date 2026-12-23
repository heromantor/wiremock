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
package com.github.tomakehurst.wiremock.jetty.websockets;

import static com.github.tomakehurst.wiremock.common.LocalNotifier.notifier;

import jakarta.websocket.Session;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Per-instance registry of websocket sessions for the wiremock-gui events channel.
 *
 * <p>Each WireMock instance owns its own bus so that events (mappings, matched, unmatched, files,
 * scenario, recording) are broadcast only to the clients connected to that instance. {@link
 * #GLOBAL} is a fallback for legacy/custom servers registering {@link WebSocketEndpoint} without a
 * per-instance bus.
 */
public class WebSocketEventBus {

  public static final WebSocketEventBus GLOBAL = new WebSocketEventBus();

  private final Set<Session> sessions = new CopyOnWriteArraySet<>();

  public void register(final Session session) {
    sessions.add(session);
  }

  public void unregister(final Session session) {
    sessions.remove(session);
  }

  public void broadcast(final Message message) {
    for (final Session session : sessions) {
      // we need to synchronize the messages send to client.
      synchronized (session) {
        try {
          session.getBasicRemote().sendText(message.getMessage());
        } catch (final IOException e) {
          notifier().error("Could not broadcast websocket message", e);
        }
      }
    }
  }
}
