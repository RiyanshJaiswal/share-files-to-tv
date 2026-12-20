package com.pixelmind.tvdrop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
public class ReceiverExtended {
 static void check(boolean ok, String label) {
   if (!ok) throw new AssertionError(label);
   System.out.println("PASS "+label);
 }
 static String request(URI u,String headers,byte[] data) throws Exception {
   try(Socket s = new Socket(u.getHost(),u.getPort())) {
     s.setSoTimeout(3500);
     OutputStream out=s.getOutputStream();
     out.write(("POST /upload HTTP/1.1\r\nHost: "+u.getAuthority()+"\r\n"+headers+"\r\n").getBytes(StandardCharsets.US_ASCII));
     out.write(data); out.flush(); s.shutdownOutput();
     BufferedReader reader=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII));
     return reader.readLine();
   }
 }
 public static void main(String[] args) throws Exception {
   File d=Files.createTempDirectory("test-tvdrop").toFile();
   URI endpoint;
   try {
    java.util.concurrent.atomic.AtomicInteger completed=new java.util.concurrent.atomic.AtomicInteger();
    try(Receiver r=new Receiver(InetAddress.getByName("127.0.0.1"),d,new byte[]{65},completed::incrementAndGet)) {
     endpoint=URI.create(r.url());
     String auth="X-TV-Pair: "+endpoint.getFragment()+"\r\n";
     byte[] empty=new byte[0];
     check(request(endpoint,auth+"Content-Length: 0\r\nOrigin: https://elsewhere.example\r\n",empty).contains("403"),"cross-origin upload blocked");
     check(request(endpoint,auth,empty).contains("411"),"missing length handled");
     check(request(endpoint,auth+"Content-Length: 4294967297\r\n",empty).contains("413"),"over-limit request rejected before write");
     check(request(endpoint,auth+"Content-Length: 11\r\nX-File-Name: dropped.mov\r\n",new byte[]{1,2}).contains("500"),"interrupted upload handled");
     check(!new File(d,"dropped.mov").exists() && d.list().length==0,"interrupted upload leaves no partial file");
     check(request(endpoint,auth+"Content-Length: 0\r\nX-File-Name: empty.txt\r\n",empty).contains("201"),"empty file accepted");
     check(new File(d,"empty.txt").length()==0 && completed.get()==1,"empty file saved once");
     byte[] payload=new byte[32*1024*1024]; new java.util.Random(42).nextBytes(payload);
     check(ReceiverSmoke.status(endpoint,"POST","/upload",endpoint.getFragment(),URLEncoder.encode("फ़ाइल 01.mp4","UTF-8"),payload)==201,"32 MiB file with Unicode name uploaded");
     byte[] got=Files.readAllBytes(new File(d,"फ़ाइल 01.mp4").toPath());
     MessageDigest sha=MessageDigest.getInstance("SHA-256");
     check(Arrays.equals(sha.digest(payload),sha.digest(got)) && completed.get()==2,"32 MiB SHA-256 matches; one completion per file");
    }
    try { int old=ReceiverSmoke.status(endpoint,"GET","/",null,null,null); throw new AssertionError("Receiver still returns HTTP "+old); }
    catch(IOException expected) { check(true,"receiver shuts down"); }
   } finally {
    File[] files=d.listFiles(); if(files!=null) for(File f: files)f.delete(); d.delete();
   }
 }
}
