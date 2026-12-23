/*
 * Copyright (C) 2023-2026 Thomas Akehurst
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

import jakarta.websocket.CloseReason;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;

/**
 * @author Christopher Holomek
 */
@ServerEndpoint("/events")
public class WebSocketEndpoint {

  static final String EVENT_BUS_KEY = WebSocketEventBus.class.getName();

  private WebSocketEventBus eventBus = WebSocketEventBus.GLOBAL;

  @OnOpen
  public void onWebSocketConnect(final Session session, final EndpointConfig config) {
    final Object bus = config.getUserProperties().get(EVENT_BUS_KEY);
    if (bus instanceof WebSocketEventBus) {
      this.eventBus = (WebSocketEventBus) bus;
    }

    this.eventBus.register(session);
  }

  @OnMessage
  public void onWebSocketText(final String message) {
    notifier().info("Received TEXT message: " + message);
  }

  @OnClose
  public void onWebSocketClose(final CloseReason reason, final Session session) {
    this.eventBus.unregister(session);
  }

  @OnError
  public void onWebSocketError(final Session session, final Throwable cause) {
    this.eventBus.unregister(session);
  }
}
