package com.pixelmind.tvdrop;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

final class Receiver implements AutoCloseable {
    static final long MAX_FILE = 4L * 1024 * 1024 * 1024;
    private final byte[] page;
    private final String token;
    private final File directory;
    private final ServerSocket listener;
    private final Runnable changed;
    private final String scheme;
    private final String hostname;
    interface Meter { void update(Phase phase, String name, long received, long total, double mbps); }
    enum Phase { START, RECEIVING, SAVING, SAVED, DISCONNECTED, NO_SPACE, FAILED }
    private final Meter meter;
    private void report(Phase phase, String name, long received, long total, double mbps) {
        if (meter != null) try { meter.update(phase, name, received, total, mbps); }
        catch (RuntimeException ignored) { }
    }
    private static double rate(long bytes, long nanos) {
        return nanos > 0 ? (bytes / 1_000_000.0) / (nanos / 1_000_000_000.0) : 0;
    }
    private final Storage storage;
    interface Storage {
        Upload create(String name) throws IOException;
    }
    interface Upload extends AutoCloseable {
        OutputStream open() throws IOException;
        void commit() throws IOException;
        @Override void close();
    }
    private volatile Socket active;
    private volatile boolean closed;

    Receiver(InetAddress address, File directory, byte[] page, Runnable changed) throws IOException {
        this(address, directory, page, changed, null);
    }
    Receiver(InetAddress address, File directory, byte[] page, Runnable changed, Storage storage) throws IOException {
        this(address, directory, page, changed, storage, null);
    }
    Receiver(InetAddress address, File directory, byte[] page, Runnable changed, Storage storage,
            Meter meter) throws IOException {
        this(address, directory, page, changed, storage, meter, null, null);
    }
    Receiver(InetAddress address, File directory, byte[] page, Runnable changed, Storage storage,
            Meter meter, javax.net.ssl.SSLContext tls, String hostname) throws IOException {
        if (tls != null && (hostname == null || !hostname.matches(
            "(?i)(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{0,62}"))) {
            throw new IOException("HTTPS needs a DNS hostname");
        }
        if (tls == null && hostname != null) throw new IOException("Missing HTTPS context");
        this.scheme = tls == null ? "http" : "https";
        this.hostname = tls == null ? address.getHostAddress() : hostname.toLowerCase(Locale.ROOT);
        this.directory = directory; this.page = page; this.changed = changed; this.meter = meter;
        this.storage = storage == null ? this::localFile : storage;
        byte[] key = new byte[16];
        new SecureRandom().nextBytes(key);
        StringBuilder hex = new StringBuilder();
        for (byte b : key) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        token = hex.toString();
        listener = tls == null ? new ServerSocket() : tls.getServerSocketFactory().createServerSocket();
        if (listener instanceof javax.net.ssl.SSLServerSocket) {
            javax.net.ssl.SSLServerSocket secure = (javax.net.ssl.SSLServerSocket) listener;
            java.util.List<String> safe = new java.util.ArrayList<>();
            for (String protocol : secure.getSupportedProtocols()) {
                if (protocol.equals("TLSv1.2") || protocol.equals("TLSv1.3")) safe.add(protocol);
            }
            if (safe.isEmpty()) { listener.close(); throw new IOException("TLS 1.2+ unavailable"); }
            secure.setEnabledProtocols(safe.toArray(new String[0]));
        }
        try { listener.bind(new InetSocketAddress(address, 0), 8); }
        catch (IOException e) { listener.close(); throw e; }
        Thread loop = new Thread(this::serve, "tvdrop");
        loop.setDaemon(true); loop.start();
    }
    String url() { return scheme + "://" + host() + "/#" + token; }
    private String host() { return hostname + ":" + listener.getLocalPort(); }
    private void serve() {
        while (!closed) {
            try (Socket s = listener.accept()) {
                active = s;
                if (closed) break;
                s.setSoTimeout(15000);
                try { request(s); } catch (IOException ignored) { }
            } catch (IOException stopped) {
                break;
            } finally { active = null; }
        }
    }
    private boolean receiving;
    private synchronized boolean beginUpload() {
        if (closed) return false;
        receiving = true;
        return true;
    }
    private synchronized void finishUpload() { receiving = false; }
    synchronized boolean closeIfIdle() {
        if (receiving) return false;
        close();
        return true;
    }
    @Override public synchronized void close() {
        closed = true;
        try { listener.close(); } catch (IOException ignored) { }
        Socket s = active;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }
    private void request(Socket s) throws IOException {
        BufferedInputStream in = new BufferedInputStream(s.getInputStream(), 64 * 1024);
        OutputStream out = s.getOutputStream();
        long headerDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        String[] request = line(in, 2048, headerDeadline).split(" ");
        if (request.length != 3 || !request[2].equals("HTTP/1.1")) { error(out, 400, "Bad request"); return; }
        Map<String,String> headers = new HashMap<>();
        int size = 0;
        while (true) {
            String h = line(in, 4096, headerDeadline);
            if (h.isEmpty()) break;
            size += h.length() + 2;
            int colon = h.indexOf(':');
            if (size > 16 * 1024 || colon <= 0) { error(out, 400, "Invalid headers"); return; }
            String key = h.substring(0, colon).toLowerCase(Locale.ROOT);
            if (headers.put(key, h.substring(colon + 1).trim()) != null) { error(out, 400, "Duplicate header"); return; }
        }
        if (!host().equals(headers.get("host"))) { error(out, 403, "Use the TV QR address"); return; }
        if (request[0].equals("GET") && request[1].equals("/")) {
            response(out, 200, "text/html; charset=utf-8", page); return;
        }
        if (!request[0].equals("POST") || !request[1].equals("/upload")) { error(out, 404, "Not found"); return; }
        String origin = headers.get("origin");
        if (origin != null && !origin.equals(scheme + "://" + host())) { error(out, 403, "Wrong origin"); return; }
        String got = headers.get("x-tv-pair");
        if (got == null || !MessageDigest.isEqual(bytes(got), bytes(token))) { error(out, 403, "Scan the current QR code"); return; }
        if (headers.containsKey("transfer-encoding")) { error(out, 400, "Unsupported upload framing"); return; }
        String count = headers.get("content-length");
        if (count == null || !count.matches("[0-9]{1,12}")) { error(out, 411, "Missing file size"); return; }
        long remaining = Long.parseLong(count);
        if (remaining > MAX_FILE) { error(out, 413, "Maximum file size is 4 GiB"); return; }
        long free = directory.getUsableSpace();
        
        String name = headers.get("x-file-name");
        try { name = URLDecoder.decode(name == null ? "" : name, "UTF-8"); }
        catch (IllegalArgumentException e) { error(out, 400, "Invalid filename"); return; }
        name = safeName(name);
        if (free > 0 && remaining + 16L * 1024 * 1024 > free) {
            report(Phase.NO_SPACE, name, 0, remaining, 0);
            error(out, 507, "Not enough free space on TV");
            return;
        }
        String expect = headers.get("expect");
        if (expect != null && !expect.equalsIgnoreCase("100-continue")) { error(out, 417, "Unsupported request expectation"); return; }
        if (!beginUpload()) return;
        try {
            if (expect != null) out.write(bytes("HTTP/1.1 100 Continue\r\n\r\n"));
            final long total = remaining, started = System.nanoTime();
            long lastTime = started, lastBytes = 0;
            report(Phase.START, name, 0, total, 0);
            try (Upload target = storage.create(name)) {
                try (OutputStream disk = new BufferedOutputStream(target.open())) {
                    byte[] buffer = new byte[128 * 1024];
                    long deadline = System.nanoTime() + TimeUnit.HOURS.toNanos(2);
                    while (remaining > 0) {
                        if (closed || System.nanoTime() > deadline) throw new IOException("Transfer timed out");
                        int n = in.read(buffer, 0, (int)Math.min(remaining, buffer.length));
                        if (n < 0) throw new EOFException();
                        disk.write(buffer, 0, n); remaining -= n;
                        long now = System.nanoTime();
                        if (remaining > 0 && now - lastTime >= 350_000_000L) {
                            long received = total - remaining;
                            report(Phase.RECEIVING, name, received, total, rate(received - lastBytes, now - lastTime));
                            lastTime = now;
                            lastBytes = received;
                        }
                    }
                }
                report(Phase.SAVING, name, total, total, 0);
                if (closed) throw new IOException("Receiver closed");
                target.commit();
            } catch (IOException | RuntimeException e) {
                finishUpload();
                Phase why = (e instanceof EOFException || e instanceof java.net.SocketTimeoutException
                    || e instanceof java.net.SocketException) ? Phase.DISCONNECTED : Phase.FAILED;
                report(why, name, total - remaining, total, 0);
                if (!closed) error(out, 500, why == Phase.DISCONNECTED
                    ? "Transfer interrupted. Reconnect and send again." : "Couldn't save file. Check TV storage.");
                return;
            }
            double savedRate = rate(total, System.nanoTime() - started);
            changed.run();
            try { response(out, 201, "text/plain; charset=utf-8", bytes("Saved")); }
            finally {
                finishUpload();
                report(Phase.SAVED, name, total, total, savedRate);
            }
        } finally { finishUpload(); }
    }
    private Upload localFile(String name) throws IOException {
        File tmp = File.createTempFile(".part-", ".tmp", directory);
        return new Upload() {
            private boolean saved;
            @Override public OutputStream open() throws IOException { return new FileOutputStream(tmp); }
            @Override public void commit() throws IOException {
                File dest = new File(directory, name);
                for (int j=2; dest.exists(); j++) dest = new File(directory, j + "-" + name);
                if (!tmp.renameTo(dest)) throw new IOException("Can't save file");
                saved = true;
            }
            @Override public void close() { if (!saved) tmp.delete(); }
        };
    }
    static String safeName(String raw) {
        String n = raw.replaceAll("[\\\\/\\p{Cntrl}]", "_").trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.isEmpty()) n = "received-file";
        int chars = n.codePointCount(0, n.length());
        if (chars > 55) {
            int dot = n.lastIndexOf('.');
            String ext = dot > 0 && n.length()-dot <= 12 ? n.substring(dot) : "";
            n = n.substring(0, n.offsetByCodePoints(0, 43)) + ext;
        }
        return n;
    }
    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static String line(InputStream in, int limit, long deadline) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (b.size() <= limit) {
            if (System.nanoTime() > deadline) throw new SocketTimeoutException();
            int c = in.read();
            if (c == -1) throw new EOFException();
            if (c == '\r') {
                if (in.read() != '\n') throw new IOException("CRLF expected");
                return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
            }
            if (c < 32 && c != '\t') throw new IOException("Invalid request character");
            b.write(c);
        }
        throw new IOException("Header too long");
    }
    private static void error(OutputStream out,int code,String msg) throws IOException {
        response(out, code, "text/plain; charset=utf-8", bytes(msg));
    }
    private static void response(OutputStream out,int code,String type,byte[] body) throws IOException {
        out.write(bytes("HTTP/1.1 " + code + (code < 300 ? " OK" : " Error") + "\r\n"
                + "Content-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer"
                + "\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; "
                + "style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'\r\n\r\n"));
        out.write(body);
        out.flush();
    }
}
