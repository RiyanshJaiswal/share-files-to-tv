package com.pixelmind.tvdrop;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;

public final class TvReceiveMeter {
    private static final class Reading {
        final Receiver.Phase phase;
        final long bytes, total;
        final double speed;
        final String name;
        Reading(Receiver.Phase phase, String name, long bytes, long total, double speed) {
            this.phase = phase; this.name = name; this.bytes = bytes; this.total = total; this.speed = speed;
        }
    }
    private static Reading expect(BlockingQueue<Reading> queue, Receiver.Phase phase)
            throws InterruptedException {
        Reading result = queue.poll(5, TimeUnit.SECONDS);
        if (result == null || result.phase != phase) {
            throw new AssertionError("Expected " + phase + " but got " + (result == null ? null : result.phase));
        }
        return result;
    }
    private static Socket start(URI base, String name, int length) throws IOException {
        Socket s = new Socket(base.getHost(), base.getPort()); s.setSoTimeout(5000);
        String h = "POST /upload HTTP/1.1\r\nHost: " + base.getAuthority()
            + "\r\nX-TV-Pair: " + base.getFragment()
            + "\r\nX-File-Name: " + name + "\r\nContent-Length: " + length + "\r\n\r\n";
        s.getOutputStream().write(h.getBytes(StandardCharsets.US_ASCII));
        return s;
    }
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("tv-receive-meter");
        LinkedBlockingQueue<Reading> queue = new LinkedBlockingQueue<>();
        try (Receiver r = new Receiver(InetAddress.getLoopbackAddress(), dir.toFile(), new byte[0],
                () -> {}, null, (p, name, b, t, speed) -> queue.add(new Reading(p, name, b, t, speed)))) {
            URI base = URI.create(r.url());
            int amount = 1_000_000;
            try (Socket s = start(base, "meter.bin", amount * 2)) {
                Reading start = expect(queue, Receiver.Phase.START);
                if (!"meter.bin".equals(start.name)) throw new AssertionError("Missing initial filename");
                if (r.closeIfIdle()) throw new AssertionError("Refresh unexpectedly closed an active session");
                Thread.sleep(430);
                s.getOutputStream().write(new byte[amount]);
                Reading live = expect(queue, Receiver.Phase.RECEIVING);
                if (!"meter.bin".equals(live.name) || live.bytes <= 0 || live.bytes >= live.total || live.total != amount * 2 || live.speed <= 0)
                    throw new AssertionError("Missing partial progress rate");
                s.getOutputStream().write(new byte[amount]);
                expect(queue, Receiver.Phase.SAVING);
                Reading saved = expect(queue, Receiver.Phase.SAVED);
                if (saved.bytes != amount * 2 || saved.speed <= 0 || Files.size(dir.resolve("meter.bin")) != amount * 2)
                    throw new AssertionError("Missing or incorrect saved update");
            }
            System.out.println("PASS TV meter reports filename, partial bytes, live MB/s and final average after save");
            try (Socket s = start(base, "unfinished.bin", amount)) {
                expect(queue, Receiver.Phase.START);
                s.getOutputStream().write(1);
                s.shutdownOutput();
                expect(queue, Receiver.Phase.DISCONNECTED);
                if (Files.exists(dir.resolve("unfinished.bin"))) throw new AssertionError("Unexpected unfinished file");
            }
            System.out.println("PASS interrupted transfer reports failure, not saved");
            if (!r.closeIfIdle()) throw new AssertionError("Refresh blocked after transfer finished");
            System.out.println("PASS refresh cannot close active transfer, but works once idle");
        } finally {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
                for (Path f : files) Files.deleteIfExists(f);
            }
            Files.deleteIfExists(dir);
        }
    }
}
