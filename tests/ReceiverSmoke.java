package com.pixelmind.tvdrop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
public class ReceiverSmoke {
 static void check(boolean value, String label) {
  if (!value) throw new AssertionError(label);
  System.out.println("PASS " + label);
 }
 static int status(URI source, String method, String endpoint, String token, String fn, byte[] data) throws Exception {
  HttpURLConnection h = (HttpURLConnection)source.resolve(endpoint).toURL().openConnection();
  h.setReadTimeout(3000); h.setRequestMethod(method);
  if (token != null) h.setRequestProperty("X-TV-Pair",token);
  if (fn != null) h.setRequestProperty("X-File-Name",fn);
  if (data != null) {
   h.setDoOutput(true); h.setFixedLengthStreamingMode(data.length);
   try (OutputStream out=h.getOutputStream()) {out.write(data);}
  }
  int status=h.getResponseCode(); h.disconnect(); return status;
 }
 public static void main(String[] args) throws Exception {
  File dir = Files.createTempDirectory("tvdrop-smoke").toFile();
  try (Receiver r = new Receiver(InetAddress.getByName("127.0.0.1"),dir,new byte[]{65},()->{})) {
   URI u=URI.create(r.url()); String key=u.getFragment();
   byte[] content = "test bytes".getBytes(StandardCharsets.UTF_8);
   check(status(u,"GET","/",null,null,null)==200,"sender page is served");
   check(status(u,"POST","/upload",null,"sample.txt",content)==403,"unpaired upload rejected");
   check(status(u,"POST","/upload","invalid","sample.txt",content)==403,"invalid pairing token rejected");
   check(status(u,"POST","/upload",key,"malformed%XX",content)==400,"invalid filename rejected");
   check(status(u,"POST","/upload",key,"sample.txt",content)==201,"paired file upload succeeds");
   check(Arrays.equals(content,Files.readAllBytes(new File(dir,"sample.txt").toPath())),"uploaded bytes match");
   check(status(u,"POST","/upload",key,"sample.txt",content)==201 && new File(dir,"2-sample.txt").isFile(),"duplicate filename preserves both copies");
   check(status(u,"POST","/upload",key,"..%2Foutside.txt",content)==201 && new File(dir,"_outside.txt").isFile(),"path separators cannot escape upload directory");
  } finally {
   File[] files=dir.listFiles(); if(files!=null) for(File f: files)f.delete();
   dir.delete();
  }
 }
}
