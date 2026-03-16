# HTTP Server

A lightweight, multithreaded HTTP/1.1 server built from scratch in Java — no frameworks, just raw sockets.

## Features

- **HTTP/1.1 Persistent Connections** — keeps connections alive across multiple requests, with proper `Connection: close` handling
- **Concurrent Clients** — each connection is handled on its own thread
- **Gzip Compression** — transparently compresses responses when the client sends `Accept-Encoding: gzip`
- **Static File Serving** — serve and upload files from a configurable directory
- **Clean Architecture** — structured request parsing via an `HttpRequest` record, dedicated route handlers, and reusable response helpers

## Endpoints

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/` | Returns `200 OK` |
| `GET` | `/echo/{message}` | Echoes back `{message}` as plain text |
| `GET` | `/user-agent` | Returns the client's `User-Agent` header value |
| `GET` | `/files/{filename}` | Serves a file from the configured directory |
| `POST` | `/files/{filename}` | Saves the request body as a file |

## Getting Started

### Prerequisites

- Java 21+
- Maven

### Build

```sh
mvn package
```

### Run

```sh
java --enable-preview -jar target/http-server.jar
```

To serve files from a specific directory:

```sh
java --enable-preview -jar target/http-server.jar --directory /path/to/files
```

### Example

```sh
# Echo
curl http://localhost:4221/echo/hello
# hello

# User-Agent
curl http://localhost:4221/user-agent
# curl/8.x.x

# File upload
curl -X POST http://localhost:4221/files/test.txt -d "hello world"
# 201 Created

# File download
curl http://localhost:4221/files/test.txt
# hello world

# Gzip
curl --compressed http://localhost:4221/echo/hello
# hello
```

## Project Structure

```
src/main/java/
└── Main.java          # Server, request parser, route handlers, response helpers
```
