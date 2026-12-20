package com.pixelmind.tvdrop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
public class ReceiverStorage {
 static String raw(URI u,String fields,byte[] data) throws Exception {
   try(Socket s=new Socket(u.getHost(),u.getPort())) {
     s.setSoTimeout(3000);
     s.getOutputStream().write(("POST /upload HTTP/1.1\r\nHost: "+u.getAuthority()+"\r\nX-TV-Pair: "+u.getFragment()+"\r\n"+fields+"\r\n").getBytes(StandardCharsets.US_ASCII));
     s.getOutputStream().write(data);s.shutdownOutput();
     return new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();
   }
 }
 public static void main(String[] args) throws Exception {
   File d=Files.createTempDirectory("tvdrop-storage").toFile();
   ByteArrayOutputStream stored=new ByteArrayOutputStream();
   AtomicInteger commits=new AtomicInteger(), aborted=new AtomicInteger(), visible=new AtomicInteger();
   Receiver.Storage storage=name -> new Receiver.Upload() {
     boolean done;
     @Override public OutputStream open(){stored.reset();return stored;}
     @Override public void commit() throws IOException {
       if(name.equals("publish-fails.mov")) throw new IOException("Simulated unavailable Downloads");
       done=true;commits.incrementAndGet();
     }
     @Override public void close(){if(!done)aborted.incrementAndGet();}
   };
   try(Receiver r=new Receiver(InetAddress.getByName("127.0.0.1"),d,new byte[0],visible::incrementAndGet,storage)){
     URI u=URI.create(r.url());
     byte[] movie={1,2,3,4,5};
     String s=raw(u,"Content-Length: 5\r\nX-File-Name: clip.mov\r\n",movie);
     ReceiverSmoke.check(s.contains("201") && commits.get()==1 && visible.get()==1 && Arrays.equals(movie,stored.toByteArray()),"sink commits full bytes before success and UI notification");
     s=raw(u,"Content-Length: 10\r\nX-File-Name: interrupted.mov\r\n",movie);
     ReceiverSmoke.check(s.contains("500") && aborted.get()==1 && commits.get()==1 && visible.get()==1,"interrupted sink aborts without committing or updating UI");
     s=raw(u,"Content-Length: 5\r\nX-File-Name: publish-fails.mov\r\n",movie);
     ReceiverSmoke.check(s.contains("500") && aborted.get()==2 && commits.get()==1 && visible.get()==1,"publish failure never returns success");
   } finally { d.delete(); }
 }
}
