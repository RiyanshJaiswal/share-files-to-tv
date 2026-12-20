package com.pixelmind.tvdrop;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
public class ReceiverSpeed {
 static final long SIZE=300_000_000;
 public static void main(String[] args) throws Exception {
  File d=Files.createTempDirectory(new File("out").toPath(),"tvdrop-speed").toFile();
  MessageDigest before=MessageDigest.getInstance("SHA-256"), after=MessageDigest.getInstance("SHA-256");
  try(Receiver r=new Receiver(InetAddress.getByName("127.0.0.1"),d,new byte[0],()->{})) {
   URI u=URI.create(r.url());
   HttpURLConnection c=(HttpURLConnection)u.resolve("/upload").toURL().openConnection();
   c.setRequestMethod("POST"); c.setDoOutput(true); c.setFixedLengthStreamingMode(SIZE);
   c.setRequestProperty("X-TV-Pair",u.getFragment()); c.setRequestProperty("X-File-Name","300MB.bin");
   byte[] block=new byte[256*1024]; new Random(123).nextBytes(block);
   long left=SIZE; long start=System.nanoTime();
   try(OutputStream out=c.getOutputStream()){
    while(left>0){int n=(int)Math.min(left,block.length); out.write(block,0,n);before.update(block,0,n);left-=n;}
   }
   int code=c.getResponseCode(); double elapsed=(System.nanoTime()-start)/1e9; c.disconnect();
   if(code!=201) throw new AssertionError("Expected 201, got "+code);
   File f=new File(d,"300MB.bin");
   try(InputStream in=new FileInputStream(f)){
    for(int n;(n=in.read(block))!=-1;) after.update(block,0,n);
   }
   if(f.length()!=SIZE || !Arrays.equals(before.digest(),after.digest())) throw new AssertionError("Content mismatch");
   System.out.printf(Locale.ROOT,"PASS 300 MB local upload, %.3f seconds, %.1f MB/s, SHA-256 match%n",elapsed,300/elapsed);
  } finally { File[] files=d.listFiles(); if(files!=null) for(File f: files)f.delete();d.delete(); }
 }
}
