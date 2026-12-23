/*
 * Copyright (C) 2022-2026 Thomas Akehurst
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
package com.github.tomakehurst.wiremock.store.files;

import static com.github.tomakehurst.wiremock.common.Exceptions.throwUnchecked;
import static com.github.tomakehurst.wiremock.common.LocalNotifier.notifier;

import com.github.tomakehurst.wiremock.common.FileSource;
import com.github.tomakehurst.wiremock.common.InputStreamSource;
import com.github.tomakehurst.wiremock.common.Json;
import com.github.tomakehurst.wiremock.common.SingleRootFileSource;
import com.github.tomakehurst.wiremock.common.StreamSources;
import com.github.tomakehurst.wiremock.common.TextFile;
import com.github.tomakehurst.wiremock.jetty.websockets.Message;
import com.github.tomakehurst.wiremock.jetty.websockets.WebSocketEventBus;
import com.github.tomakehurst.wiremock.store.BlobStore;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Optional;
import java.util.stream.Stream;
import org.wiremock.annotations.Beta;

@Beta(justification = "Externalized State API: https://github.com/wiremock/wiremock/issues/2144")
public class FileSourceBlobStore implements BlobStore, PathBased {

  private final FileSource fileSource;

  private final WebSocketEventBus eventBus;

  FileSourceBlobStore(String root) {
    this(new SingleRootFileSource(root), WebSocketEventBus.GLOBAL);
  }

  public FileSourceBlobStore(FileSource fileSource) {
    this(fileSource, WebSocketEventBus.GLOBAL);
  }

  public FileSourceBlobStore(FileSource fileSource, WebSocketEventBus eventBus) {
    this.fileSource = fileSource;
    this.eventBus = eventBus;
  }

  @Override
  public Optional<InputStream> getStream(String key) {
    try {
      return Optional.of(fileSource.getBinaryFileNamed(key).getStream());
    } catch (Exception exception) {
      if (!(exception instanceof FileNotFoundException)) {
        notifier()
            .error("Error when working with FileSource:\n" + Json.write(exception.getMessage()));
        return Optional.of(throwUnchecked(exception, InputStream.class));
      } else {
        return Optional.empty();
      }
    }
  }

  @Override
  public InputStreamSource getStreamSource(String key) {
    return StreamSources.forBlobStoreItem(this, key);
  }

  @Override
  public Stream<String> getAllKeys() {
    final String rootPath = new File(fileSource.getUri().getSchemeSpecificPart()).getPath();
    return fileSource.listFilesRecursively().stream()
        .map(TextFile::getPath)
        .map(path -> path.substring(rootPath.length() + 1));
  }

  @Override
  public Optional<byte[]> get(String key) {
    try {
      return Optional.of(fileSource.getBinaryFileNamed(key).readContents());
    } catch (Exception exception) {
      if (!(exception instanceof FileNotFoundException)) {
        notifier()
            .error("Error when working with FileSource:\n" + Json.write(exception.getMessage()));
        return Optional.of(throwUnchecked(exception, byte[].class));
      } else {
        return Optional.empty();
      }
    }
  }

  @Override
  public void put(String key, byte[] content) {
    fileSource.writeBinaryFile(key, content);
    eventBus.broadcast(Message.FILES);
  }

  @Override
  public void remove(String key) {
    fileSource.deleteFile(key);
    eventBus.broadcast(Message.FILES);
  }

  @Override
  public void clear() {
    fileSource.listFilesRecursively().forEach(file -> fileSource.deleteFile(file.getPath()));
    eventBus.broadcast(Message.FILES);
  }

  public FileSource getFileSource() {
    return fileSource;
  }

  @Override
  public String getPath() {
    return fileSource.getPath();
  }
}
