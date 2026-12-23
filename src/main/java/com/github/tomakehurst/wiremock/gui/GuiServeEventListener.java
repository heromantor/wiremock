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
package com.github.tomakehurst.wiremock.gui;

import com.github.tomakehurst.wiremock.extension.Parameters;
import com.github.tomakehurst.wiremock.extension.ServeEventListener;
import com.github.tomakehurst.wiremock.jetty.websockets.Message;
import com.github.tomakehurst.wiremock.jetty.websockets.WebSocketEventBus;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;

/**
 * @author Christopher Holomek
 * @since 17.09.2023
 */
public class GuiServeEventListener implements ServeEventListener {

  private final WebSocketEventBus eventBus;

  public GuiServeEventListener() {
    this(WebSocketEventBus.GLOBAL);
  }

  public GuiServeEventListener(final WebSocketEventBus eventBus) {
    this.eventBus = eventBus;
  }

  @Override
  public void beforeResponseSent(ServeEvent serveEvent, Parameters parameters) {
    if (serveEvent.getWasMatched()) {
      eventBus.broadcast(Message.MATCHED);
    } else {
      eventBus.broadcast(Message.UNMATCHED);
    }
  }

  @Override
  public String getName() {
    return "wiremock-gui";
  }
}
