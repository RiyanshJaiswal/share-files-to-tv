package com.pixelmind.tvdrop;
import javax.net.ssl.*;
import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
public final class LocalTlsSmoke {
    static String curl(URI uri, String cert, String... options) throws Exception {
        var args = new java.util.ArrayList<String>(List.of("curl", "-fsS", "--max-time", "5", "--noproxy", "*",
            "--resolve", uri.getHost()+":"+uri.getPort()+":127.0.0.1", "--cacert", cert));
        args.addAll(List.of(options));
        args.add(uri.toString());
        Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if(p.waitFor()!=0) throw new IOException(out);
        return out;
    }
    public static void main(String[] inputs) throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        char[] password = "local-test-only".toCharArray();
        try (InputStream in = Files.newInputStream(Path.of(inputs[0]))) { store.load(in, password); }
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(store, password);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(), null, null);
        Path dir=Path.of(inputs[2]);
        try(Receiver receiver = new Receiver(InetAddress.getByName("127.0.0.1"), dir.toFile(),
              "TV test page".getBytes(StandardCharsets.UTF_8), ()->{}, null, null, tls, "receiver.test")){
            URI url = URI.create(receiver.url());
            if(!curl(url.resolve("/"),inputs[1]).equals("TV test page")) throw new AssertionError("Wrong body");
            try {
                curl(URI.create("https://wrong.test:"+url.getPort()+"/"),inputs[1]);
                throw new AssertionError("Wrong certificate hostname accepted");
            } catch(IOException expected) {
                if(!expected.getMessage().contains("subject name")) throw expected;
            }
            String origin = url.getScheme()+"://"+url.getAuthority();
            String result = curl(url.resolve("/upload"), inputs[1], "-H", "Origin: "+origin,
                "-H", "X-TV-Pair: "+url.getFragment(), "-H", "X-File-Name: tls-smoke.txt", "--data-binary", "TLS smoke");
            if(!result.equals("Saved") || !Files.readString(dir.resolve("tls-smoke.txt")).equals("TLS smoke"))
                throw new AssertionError("Encrypted upload did not save");
            System.out.println("PASS localhost TLS hostname validation, wrong-name rejection and encrypted file upload");
        }
    }
}
