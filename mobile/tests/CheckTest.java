package net.yuzay.ulusal.mobil;
import java.io.*;
import java.net.*;
import java.util.*;

public class CheckTest {
    public static void main(String[] args){
        URL.setURLStreamHandlerFactory(protocol->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){
                return new HttpURLConnection(u){
                    public void connect(){}
                    public void disconnect(){}
                    public boolean usingProxy(){return false;}
                    public InputStream getInputStream()throws IOException{
                        if(!"test".equals(getRequestProperty("User-Agent")))throw new IOException();
                        String path=u.getPath();
                        if(path.equals("/channel/video.ts")){
                            byte[] data=new byte[376];data[0]=0x47;
                            return new ByteArrayInputStream(data);
                        }
                        String s;
                        switch(path){
                            case "/master":s="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=200000\nchannel/list";break;
                            case "/channel/list":s="#EXTM3U\n#EXTINF:4,\nvideo.ts";break;
                            case "/broken":s="#EXTM3U\n#EXTINF:4,\nerror";break;
                            case "/empty":s="#EXTM3U\n";break;
                            case "/error":s="<html>"+String.join("",Collections.nCopies(300,"X"));break;
                            default:throw new IOException();
                        }
                        return new ByteArrayInputStream(s.getBytes("UTF-8"));
                    }
                };
            }
        });
        for(String path:new String[]{"master","channel/list","empty","error","broken","missing"}){
            boolean got=StreamCheck.check("http://example.test/"+path,Collections.singletonMap("User-Agent","test"));
            if(got!=("master".equals(path)||"channel/list".equals(path)))throw new AssertionError(path);
            System.out.println("OK "+path);
        }
    }
}
