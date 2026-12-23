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
package com.github.tomakehurst.wiremock.core;

import com.github.tomakehurst.wiremock.admin.model.SingleStubMappingResult;
import com.github.tomakehurst.wiremock.http.ResponseDefinition;
import com.github.tomakehurst.wiremock.jetty.websockets.Message;
import com.github.tomakehurst.wiremock.jetty.websockets.WebSocketEventBus;
import com.github.tomakehurst.wiremock.stubbing.StubMapping;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Christopher Holomek
 */
public class ProxyHandler {
  private final Map<UUID, String> proxyUrl = new ConcurrentHashMap<>();

  private final Admin admin;

  private final WebSocketEventBus eventBus;

  public ProxyHandler(final Admin admin) {
    this(admin, WebSocketEventBus.GLOBAL);
  }

  public ProxyHandler(final Admin admin, final WebSocketEventBus eventBus) {
    this.admin = admin;
    this.eventBus = eventBus;
  }

  public void clear() {
    this.proxyUrl.clear();
  }

  public void removeProxyConfig(final UUID uuid) {
    this.proxyUrl.remove(uuid);
  }

  public void disableProxyUrl(final UUID uuid) {
    final SingleStubMappingResult result = this.admin.getStubMapping(uuid);

    if (!result.isPresent()) {
      return;
    }

    final StubMapping mapping = result.getItem();

    if (mapping.getResponse().isProxyResponse() && !this.proxyUrl.containsKey(uuid)) {
      this.storeProxyUrl(mapping);
      this.disableProxyUrlInMapping(mapping);
    }
    this.eventBus.broadcast(Message.MAPPINGS);
  }

  public void enableProxyUrl(final UUID uuid) {
    final SingleStubMappingResult result = this.admin.getStubMapping(uuid);

    if (!result.isPresent()) {
      return;
    }

    final StubMapping mapping = result.getItem();

    if (this.proxyUrl.containsKey(uuid)) {
      this.enableProxyUrlInMapping(mapping);
      this.removeProxyUrl(mapping);
    }
    this.eventBus.broadcast(Message.MAPPINGS);
  }

  private void disableProxyUrlInMapping(final StubMapping mapping) {

    final ResponseDefinition response = mapping.getResponse();
    final ResponseDefinition copy = this.copyResponseDefinition(response, null);

    // we are manipulation the mapping directly instead of editing.
    // The editing function would replace the complete stubmapping. Not sure if this is a good idea.
    mapping.setResponse(copy);
  }

  private void enableProxyUrlInMapping(final StubMapping mapping) {

    final ResponseDefinition response = mapping.getResponse();
    final ResponseDefinition copy =
        this.copyResponseDefinition(response, this.proxyUrl.get(mapping.getUuid()));

    // we are manipulation the mapping directly instead of editing.
    // The editing function would replace the complete stubmapping. Not sure if this is a good idea.
    mapping.setResponse(copy);
  }

  private void storeProxyUrl(final StubMapping mapping) {
    this.proxyUrl.put(mapping.getUuid(), mapping.getResponse().getProxyBaseUrl());
  }

  private void removeProxyUrl(final StubMapping mapping) {
    this.proxyUrl.remove(mapping.getUuid());
  }

  private ResponseDefinition copyResponseDefinition(
      final ResponseDefinition response, final String proxyUrl) {
    final ResponseDefinition copy;
    if (response.getByteBodyIfBinary() != null) {
      // Binary body
      copy =
          new ResponseDefinition(
              response.getStatus(),
              response.getStatusMessage(),
              response.getByteBody(),
              response.getJsonBody(),
              response.getBase64Body(),
              response.getBodyFileName(),
              response.getHeaders(),
              response.getAdditionalProxyRequestHeaders(),
              response.getRemoveProxyRequestHeaders(),
              response.getFixedDelayMilliseconds(),
              response.getDelayDistribution(),
              response.getChunkedDribbleDelay(),
              // proxy url
              proxyUrl,
              response.getProxyUrlPrefixToRemove(),
              // end
              response.getFault(),
              response.getTransformers(),
              response.getTransformerParameters(),
              response.wasConfigured());
    } else {
      // String body
      copy =
          new ResponseDefinition(
              response.getStatus(),
              response.getStatusMessage(),
              response.getBody(),
              response.getJsonBody(),
              response.getBase64Body(),
              response.getBodyFileName(),
              response.getHeaders(),
              response.getAdditionalProxyRequestHeaders(),
              response.getRemoveProxyRequestHeaders(),
              response.getFixedDelayMilliseconds(),
              response.getDelayDistribution(),
              response.getChunkedDribbleDelay(),
              // proxy url
              proxyUrl,
              response.getProxyUrlPrefixToRemove(),
              // end
              response.getFault(),
              response.getTransformers(),
              response.getTransformerParameters(),
              response.wasConfigured());
    }

    return copy;
  }

  public Map<String, String> getConfig() {
    final Set<UUID> keys = this.proxyUrl.keySet();

    final HashMap<String, String> copy = new HashMap<>();

    for (final UUID uuid : keys) {
      final String s = this.proxyUrl.get(uuid);
      if (s != null) {
        copy.put(uuid.toString(), s);
      }
    }
    return copy;
  }
}
