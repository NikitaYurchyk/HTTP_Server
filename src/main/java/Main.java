import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.GZIPOutputStream;

public class Main {
    private final int port;
    private final String directory;

    public Main(int port, String directory) {
        this.port = port;
        this.directory = directory;
    }

    record HttpRequest(String method, String path, Map<String, String> headers, String body) {
        static HttpRequest parse(String data) {
            String[] lines = data.split("\r\n");
            String[] firstLine = lines[0].split(" ");
            String method = firstLine[0];
            String path = firstLine[1];

            Map<String, String> headers = new HashMap<>();
            int i = 1;
            for (; i < lines.length && !lines[i].isEmpty(); i++) {
                int colon = lines[i].indexOf(':');
                if (colon != -1) {
                    String name = lines[i].substring(0, colon).trim().toLowerCase();
                    String value = lines[i].substring(colon + 1).trim();
                    headers.put(name, value);
                }
            }

            int bodyStart = data.indexOf("\r\n\r\n") + 4;
            String body = bodyStart < data.length() ? data.substring(bodyStart) : "";

            return new HttpRequest(method, path, headers, body);
        }

        String header(String name) {
            return headers.get(name.toLowerCase());
        }
    }

    public void start() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            serverSocket.setReuseAddress(true);
            System.out.println("Server started");
            while (true) {
                Socket client = serverSocket.accept();
                new Thread(() -> handleClient(client)).start();
            }
        }
    }

    private void handleClient(Socket client) {
        try (client) {
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();

            byte[] buffer = new byte[1024];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                String data = new String(buffer, 0, bytesRead);
                HttpRequest req = HttpRequest.parse(data);

                boolean close = "close".equalsIgnoreCase(req.header("Connection"));

                if (req.method().equals("GET")) {
                    if (req.path().equals("/")) {
                        handleRoot(out, close);
                    } else if (req.path().startsWith("/echo/")) {
                        handleEcho(req, out, close);
                    } else if (req.path().startsWith("/user-agent")) {
                        handleUserAgent(req, out, close);
                    } else if (req.path().startsWith("/files/")) {
                        handleGetFile(req, out, close);
                    } else {
                        sendStatus(out, 404, close);
                    }
                } else if (req.method().equals("POST")) {
                    if (req.path().startsWith("/files/")) {
                        handlePostFile(req, out, close);
                    } else {
                        sendStatus(out, 404, close);
                    }
                }

                out.flush();
                if (close) break;
            }
        } catch (IOException e) {
            System.out.println("IOException: " + e.getMessage());
        }
    }

    private void handleRoot(OutputStream out, boolean close) throws IOException {
        sendResponse(out, 200, "text/plain", new byte[0], close);
    }

    private void handleEcho(HttpRequest req, OutputStream out, boolean close) throws IOException {
        String body = req.path().substring("/echo/".length());

        String acceptEncoding = req.header("Accept-Encoding");
        boolean supportsGzip = acceptEncoding != null &&
                Arrays.stream(acceptEncoding.split(","))
                        .map(String::trim)
                        .anyMatch(e -> e.equals("gzip"));

        if (supportsGzip) {
            byte[] compressed = compressString(body);
            sendResponse(out, 200, "text/plain", compressed, Map.of("Content-Encoding", "gzip"), close);
        } else {
            sendResponse(out, 200, "text/plain", body.getBytes(), close);
        }
    }

    private void handleUserAgent(HttpRequest req, OutputStream out, boolean close) throws IOException {
        String userAgent = req.header("User-Agent");
        sendResponse(out, 200, "text/plain", userAgent.getBytes(), close);
    }

    private void handleGetFile(HttpRequest req, OutputStream out, boolean close) throws IOException {
        String fileName = req.path().substring("/files/".length());
        Path filePath = Path.of(directory, fileName);
        if (!Files.exists(filePath)) {
            sendStatus(out, 404, close);
            return;
        }
        String content = Files.readString(filePath);
        sendResponse(out, 200, "application/octet-stream", content.getBytes(), close);
    }

    private void handlePostFile(HttpRequest req, OutputStream out, boolean close) throws IOException {
        String fileName = req.path().substring("/files/".length());
        String contentLengthStr = req.header("Content-Length");
        int contentLength = Integer.parseInt(contentLengthStr);
        String body = req.body().substring(0, contentLength);
        Path filePath = Path.of(directory, fileName);
        Files.writeString(filePath, body);
        sendStatus(out, 201, close);
    }

    private void sendResponse(OutputStream out, int status, String contentType, byte[] body, boolean close) throws IOException {
        sendResponse(out, status, contentType, body, Map.of(), close);
    }

    private void sendResponse(OutputStream out, int status, String contentType, byte[] body, Map<String, String> extraHeaders, boolean close) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(status).append(' ').append(statusText(status)).append("\r\n");
        sb.append("Content-Type: ").append(contentType).append("\r\n");
        sb.append("Content-Length: ").append(body.length).append("\r\n");
        if (close) {
            sb.append("Connection: close\r\n");
        }
        for (var entry : extraHeaders.entrySet()) {
            sb.append(entry.getKey()).append(": ").append(entry.getValue()).append("\r\n");
        }
        sb.append("\r\n");
        out.write(sb.toString().getBytes());
        out.write(body);
    }

    private void sendStatus(OutputStream out, int status, boolean close) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(status).append(' ').append(statusText(status)).append("\r\n");
        if (close) {
            sb.append("Connection: close\r\n");
        }
        sb.append("\r\n");
        out.write(sb.toString().getBytes());
    }

    private String statusText(int code) {
        return switch (code) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 404 -> "Not Found";
            default -> "Unknown";
        };
    }

    private byte[] compressString(String text) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
            gzip.write(text.getBytes());
        }
        return bos.toByteArray();
    }

    public static void main(String[] args) throws IOException {
        String directory = "";
        if (args.length >= 2 && args[0].equals("--directory")) {
            directory = args[1];
        }
        Main server = new Main(4221, directory);
        server.start();
    }
}
