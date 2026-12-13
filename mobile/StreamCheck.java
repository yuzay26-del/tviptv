package net.yuzay.ulusal.mobil;

import java.io.*;
import java.net.*;
import java.util.*;

final class StreamCheck {
    static boolean check(String address, Map<String,String> headers) {
        try {
            URL url=new URL(address);
            for(int step=0;step<3;step++){
                if(Thread.currentThread().isInterrupted())return false;
                HttpURLConnection con=(HttpURLConnection)url.openConnection();
                con.setConnectTimeout(3500);
                con.setReadTimeout(3500);
                for(Map.Entry<String,String> h:headers.entrySet())con.setRequestProperty(h.getKey(),h.getValue());
                try(InputStream in=new BufferedInputStream(con.getInputStream())){
                    byte[] data=new byte[32768];
                    int n=0;
                    while(n<data.length){
                        int read=in.read(data,n,data.length-n);
                        if(read<0)break;
                        n+=read;
                        if(n>=256 && !new String(data,0,64,"UTF-8").contains("#EXTM3U"))break;
                    }
                    String text=new String(data,0,n,"UTF-8").replace("\uFEFF","").trim();
                    if(!text.startsWith("#EXTM3U")){
                        return n>=188 && !text.startsWith("<") && !text.startsWith("{")
                            && (step>0 || data[0]==0x47 || String.valueOf(con.getContentType()).startsWith("video/"));
                    }
                    String next=null;
                    for(String s:text.split("\n")){
                        s=s.trim();
                        if(!s.isEmpty()&&!s.startsWith("#")){next=s;break;}
                    }
                    if(next==null)return false;
                    url=new URL(con.getURL(),next);
                    if(!url.getProtocol().matches("https?"))return false;
                }finally{con.disconnect();}
            }
        }catch(IOException|RuntimeException ignored){}
        return false;
    }
}
