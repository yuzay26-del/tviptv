package net.yuzay.ulusal.mobil;

import android.app.*;
import android.media.MediaPlayer;
import java.util.concurrent.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.util.regex.*;

public class Main extends Activity {
    static final int BG=0xff091421, PANEL=0xff152438, MINT=0xff57eed1, MUTED=0xffacc0d6, WHITE=0xfff2f7ff;
    static final String[] codes={"tr","az","de","fr","it","local","world","custom"};
    static final String[] titles={"Türkiye","Azerbaycan","Almanya","Fransa","İtalya","Yerel","Dünya","M3U"};
    static final Pattern ID=Pattern.compile("tvg-id=\"([^\"]+)\"");
    static class Channel {
        String id,name;
        ArrayList<String> urls=new ArrayList<>();
        Channel(String i,String n){id=i;name=n;}
    }
    SharedPreferences prefs;
    LinearLayout root,side,tabs,header;
    FrameLayout stage;
    ListView list;
    EditText query;
    TextView title,status,star,count,full;
    MediaPlayer video;
    SurfaceView screen;
    final ExecutorService release=Executors.newSingleThreadExecutor();
    ExecutorService checks;
    TextView scan;
    int checked,passed;
    final Map<String,Map<String,String>> headers=new ConcurrentHashMap<>();
    final Map<String,Boolean> health=new HashMap<>();
    final Set<String> tried=new HashSet<>();
    View infoSplash;
    Channel current;
    int tab,revision,session,source;
    boolean fav,expanded;
    ArrayList<Channel> all=new ArrayList<>(), shown=new ArrayList<>();
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?1:0);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    GradientDrawable bg(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(12),0,dp(12),0);
        return t;
    }
    TextView action(String s,View.OnClickListener fn){
        TextView t=label(s,15,MINT);t.setGravity(Gravity.CENTER);t.setMinWidth(dp(48));t.setMinHeight(dp(48));
        t.setFocusable(true);t.setOnClickListener(fn);
        t.setOnFocusChangeListener((v,f)->v.setAlpha(f?0.65f:1f));
        return t;
    }
    void stretch(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("mobile",0);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        root=box(true);root.setBackgroundColor(BG);setContentView(root);
        LinearLayout player=box(true);root.addView(player);
        header=box(false);player.addView(header,-1,dp(48));
        TextView brand=label("▶  UlusalTV",21,MINT);brand.setTypeface(Typeface.DEFAULT_BOLD);
        stretch(header,brand);
        header.addView(action("Aç ↗",v->{
            if(current==null)return;
            Intent open=new Intent(Intent.ACTION_VIEW);
            open.setDataAndType(Uri.parse(current.urls.get(Math.max(0,source))),"video/*");
            try{startActivity(open);}catch(ActivityNotFoundException ex){status.setText("Harici oynatıcı bulunamadı");}
        }));
        header.addView(action("Yedek +",v->edit(true)));
        full=action("⛶",v->{expanded=!expanded;layout();});full.setContentDescription("Tam ekran");header.addView(full);
        stage=new FrameLayout(this);stage.setBackgroundColor(Color.BLACK);
        stage.addOnLayoutChangeListener((view,l,t,r,bottom,ol,ot,or,ob)->{if(video!=null)try{fit(video.getVideoWidth(),video.getVideoHeight());}catch(RuntimeException ignored){}});
        player.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout splash=box(true);
        splash.setGravity(Gravity.CENTER);
        splash.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff144c51,0xff122941,0xff101728}));
        TextView logo=label("▶  UlusalTV",26,MINT);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        splash.addView(logo);
        splash.addView(label("İzlemek için bir kanal seçin",14,WHITE));
        stage.addView(splash);
        screen=new SurfaceView(this);
        screen.setVisibility(View.GONE);
        stage.addView(screen,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        screen.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){if(video!=null)video.setDisplay(h);}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int z){}
            public void surfaceDestroyed(SurfaceHolder h){if(video!=null)video.setDisplay(null);}
        });
        infoSplash=splash;
        LinearLayout info=box(false);player.addView(info,-1,dp(56));
        LinearLayout meta=box(true);stretch(info,meta);
        title=label("Bir kanal seçin",16,WHITE);meta.addView(title);
        status=label("Canlı yayın",12,MUTED);meta.addView(status);
        info.addView(action("Sonraki",v->{if(current!=null)play((source+1)%current.urls.size());}));
        star=action("☆",v->{
            if(current==null)return;
            prefs.edit().putBoolean(current.id,!liked(current)).apply();filter();
        });star.setTextSize(25);star.setContentDescription("Favori");info.addView(star);
        side=box(true);root.addView(side);
        LinearLayout row=box(false);side.addView(row,-1,dp(52));
        query=new EditText(this);query.setHint("Kanal ara");query.setHintTextColor(MUTED);query.setTextColor(WHITE);
        query.setSingleLine();query.setTextSize(16);query.setPadding(dp(14),0,0,0);query.setBackground(bg(PANEL,14));
        row.addView(query,new LinearLayout.LayoutParams(0,dp(44),1));
        row.addView(action("☆",v->{fav=!fav;((TextView)v).setText(fav?"★":"☆");filter();}));
        scan=action("Tara",v->scanList());
        row.addView(scan);
        row.addView(action("Yenile",v->load(tab)));
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter();}
            public void afterTextChanged(android.text.Editable s){}
        });
        HorizontalScrollView rail=new HorizontalScrollView(this);rail.setHorizontalScrollBarEnabled(false);
        tabs=box(false);rail.addView(tabs);side.addView(rail,-1,dp(52));
        for(int i=0;i<titles.length;i++){
            final int idx=i;
            tabs.addView(action(titles[i],v->{if(idx==7)edit(false);else load(idx);}));
        }
        count=label("",12,MUTED);side.addView(count,-1,dp(26));
        list=new ListView(this);side.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setDivider(new ColorDrawable(BG));list.setDividerHeight(dp(5));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup p){
                LinearLayout r=(LinearLayout)old;
                if(r==null){
                    r=box(false);r.setPadding(dp(10),dp(8),dp(6),dp(8));
                    TextView badge=label("",14,WHITE);badge.setPadding(0,0,0,0);badge.setGravity(Gravity.CENTER);
                    r.addView(badge,dp(40),dp(40));stretch(r,label("",16,WHITE));r.addView(label("",13,MINT));
                }
                Channel c=shown.get(i);
                TextView badge=(TextView)r.getChildAt(0);
                badge.setText(c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT));
                badge.setBackground(bg(new int[]{0xff14625f,0xff48468b,0xff885038,0xff285680}[c.id.hashCode()&3],12));
                ((TextView)r.getChildAt(1)).setText(c.name);
                ((TextView)r.getChildAt(2)).setText((liked(c)?"★  ":"")+(c.urls.size()>1?c.urls.size()+" link  ":"")+(c==current?"●":health.containsKey(c.id)?health.get(c.id)?"✓":"×":"▶"));
                StateListDrawable d=new StateListDrawable();
                d.addState(new int[]{android.R.attr.state_selected},bg(0xff396084,14));
                d.addState(new int[]{android.R.attr.state_pressed},bg(0xff396084,14));
                d.addState(new int[]{},bg(c==current?0xff104540:PANEL,14));r.setBackground(d);
                return r;
            }
        });
        list.setOnItemClickListener((p,v,i,id)->{
            current=shown.get(i);title.setText(current.name);filter();play(preferred(current));
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);
        });
        stage.setOnTouchListener(new View.OnTouchListener(){
            float startX,startY;
            public boolean onTouch(View view,MotionEvent event){
                if(event.getAction()==MotionEvent.ACTION_DOWN){
                    startX=event.getX();startY=event.getY();
                }else if(event.getAction()==MotionEvent.ACTION_UP){
                    float dx=event.getX()-startX;
                    if(Math.abs(dx)>dp(64)&&Math.abs(dx)>Math.abs(event.getY()-startY)){
                        changeChannel(dx<0?1:-1);
                    }else view.performClick();
                }
                return true;
            }
        });
        side.setPadding(dp(10),0,dp(10),0);
        layout();load(0);
    }
    void changeChannel(int step){
        if(shown.isEmpty())return;
        int pos=step>0?-1:0;
        for(int i=0;i<shown.size();i++)if(current!=null&&shown.get(i).id.equals(current.id))pos=i;
        for(int n=1;n<=shown.size();n++){
            int next=(pos+step*n+shown.size()*2)%shown.size();
            Channel c=shown.get(next);
            if(Boolean.FALSE.equals(health.get(c.id)))continue;
            current=c;
            title.setText(c.name);
            star.setText(liked(c)?"★":"☆");
            list.setSelection(next);
            ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
            play(preferred(c));
            return;
        }
    }
    public boolean onKeyDown(int key,KeyEvent e){
        if(key==KeyEvent.KEYCODE_CHANNEL_UP||key==KeyEvent.KEYCODE_CHANNEL_DOWN){
            if(e.getRepeatCount()==0)changeChannel(key==KeyEvent.KEYCODE_CHANNEL_UP?1:-1);
            return true;
        }
        return super.onKeyDown(key,e);
    }
    void layout(){
        android.content.res.Configuration c=getResources().getConfiguration();
        boolean wide=c.screenWidthDp>c.screenHeightDp;
        root.setOrientation(wide?0:1);
        side.setVisibility(expanded?8:0);header.setVisibility(expanded?8:0);
        root.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,expanded?1:wide?6:4));
        side.setLayoutParams(new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,wide?4:6));
        stage.setOnClickListener(v->{expanded=!expanded;layout();});
    }
    public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);layout();}
    public void onBackPressed(){if(expanded){expanded=false;layout();}else super.onBackPressed();}
    boolean liked(Channel c){return prefs.getBoolean(c.id,false);}
    void filter(){
        shown.clear();
        String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(Channel c:all)if((!fav||liked(c))&&c.name.toLowerCase(Locale.ROOT).contains(q))shown.add(c);
        count.setText((fav?"Favoriler  ·  ":titles[tab]+"  ·  ")+shown.size()+" kanal");
        star.setText(current!=null&&liked(current)?"★":"☆");
        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
    }
    boolean valid(String url){
        Uri u=Uri.parse(url);
        return ("https".equals(u.getScheme())||"http".equals(u.getScheme()))&&u.getHost()!=null;
    }
    void edit(boolean backup){
        Channel target=current;
        if(backup&&target==null){status.setText("Önce kanal seçin");return;}
        String key=backup?"url:"+target.id:"playlist";
        EditText field=new EditText(this);field.setSingleLine();field.setHint("https://…");field.setText(prefs.getString(key,""));
        new AlertDialog.Builder(this).setTitle(backup?target.name+" · Yedek yayın":"M3U liste adresi").setView(field)
            .setNegativeButton("İptal",null).setPositiveButton("Kaydet",(d,i)->{
                String u=field.getText().toString().trim();
                if(!valid(u)){Toast.makeText(this,"Geçersiz adres",0).show();return;}
                prefs.edit().putString(key,u).apply();
                if(backup){
                    if(!target.urls.contains(u))target.urls.add(u);
                    for(Channel c:all)if(c.id.equals(target.id)&&!c.urls.contains(u))c.urls.add(u);
                    filter();play(target.urls.indexOf(u));
                }else load(7);
            }).show();
    }
    void parse(InputStream stream,String code,Map<String,Channel> map)throws IOException{
        try(BufferedReader br=new BufferedReader(new InputStreamReader(stream,"UTF-8"))){
            Map<String,String> opts=new HashMap<>();
            String line,name=null,id=null;
            int bytes=0;
            while((line=br.readLine())!=null){
                bytes+=line.length();if(bytes>8000000)break;
                line=line.trim();
                if(line.startsWith("#EXTINF:")){
                    if(!code.equals("custom")&&line.matches("(?i).*(adult|nsfw|beIN Sports|S Sport|Exxen|Digiturk).*")){
                        name=null;continue;
                    }
                    opts=new HashMap<>();
                    Matcher attr=Pattern.compile("http-(referrer|user-agent)=\"([^\"]+)\"").matcher(line);
                    while(attr.find())opts.put(attr.group(1).equals("referrer")?"Referer":"User-Agent",attr.group(2));
                    name=line.substring(line.lastIndexOf(',')+1).replaceAll("\\s*[\\[(].*","").trim();
                    Matcher m=ID.matcher(line);
                    id=code+":"+(m.find()&&!m.group(1).isEmpty()?m.group(1).split("@",2)[0]:name);
                }else if(line.startsWith("#EXTVLCOPT:http-")&&line.contains("=")){
                    String value=line.substring(line.indexOf('=')+1);
                    if(line.startsWith("#EXTVLCOPT:http-user-agent="))opts.put("User-Agent",value);
                    if(line.startsWith("#EXTVLCOPT:http-referrer="))opts.put("Referer",value);
                }else if(name!=null&&!name.isEmpty()&&valid(line)){
                    if(!opts.isEmpty())headers.put(line,opts);
                    Channel c=map.get(id);
                    if(c==null){c=new Channel(id,name);map.put(id,c);}
                    if(!c.urls.contains(line))c.urls.add(line);
                    name=null;
                }
            }
        }
    }
    void load(int i){
        final int request=++revision;
        cancelScan();health.clear();tab=i;all.clear();query.setText("");filter();
        for(int j=0;j<tabs.getChildCount();j++){
            TextView t=(TextView)tabs.getChildAt(j);t.setBackground(bg(j==i?MINT:BG,20));t.setTextColor(j==i?BG:MUTED);
        }
        count.setText("Listeler yükleniyor…");
        new Thread(()->{
            String code=codes[i];
            LinkedHashMap<String,Channel> map=new LinkedHashMap<>();
            boolean failed=false;
            try{
                if(i<5)parse(getAssets().open(code+".m3u"),code,map);
                {
                    String url=i==7?prefs.getString("playlist",""):i>=5?"http://127.0.0.1:8091/"+(i==5?"ulusal":"dunya")+".m3u":
                        "https://iptv-org.github.io/iptv/countries/"+code+".m3u";
                    if(!map.isEmpty()){
                        ArrayList<Channel> snapshot=new ArrayList<>();
                        for(Channel c:map.values()){
                            Channel copy=new Channel(c.id,c.name);copy.urls.addAll(c.urls);snapshot.add(copy);
                        }
                        runOnUiThread(()->{if(request==revision){all=snapshot;
                        for(Channel c:all){
                            String extra=prefs.getString("url:"+c.id,"");
                            if(!extra.isEmpty()&&!c.urls.contains(extra))c.urls.add(extra);
                        }
                        filter();}});
                    }
                    HttpURLConnection con=(HttpURLConnection)new URL(url).openConnection();
                    con.setConnectTimeout(5000);con.setReadTimeout(6000);
                    try{parse(con.getInputStream(),code,map);}finally{con.disconnect();}
                }
            }catch(Exception e){failed=true;}
            final boolean offline=failed;
            runOnUiThread(()->{
                if(request!=revision||isDestroyed())return;
                all=new ArrayList<>(map.values());
                for(Channel c:all){
                    String u=prefs.getString("url:"+c.id,"");
                    if(!u.isEmpty()&&!c.urls.contains(u))c.urls.add(u);
                    if(current!=null&&c.id.equals(current.id)){
                        for(String link:c.urls)if(!current.urls.contains(link))current.urls.add(link);
                    }
                }
                if(!health.isEmpty())Collections.sort(all,(a,b)->Integer.compare(rank(a),rank(b)));
                filter();
                if(all.isEmpty())count.setText(i==5||i==6?"Termux tviptv sunucusunu başlatın":"Liste alınamadı · Yenile");
                else if(offline)count.append(" · Kayıtlı liste");
            });
        }).start();
    }
    int preferred(Channel c){
        int i=c.urls.indexOf(prefs.getString("ok:"+c.id,""));
        return Math.max(0,i);
    }
    Map<String,String> options(String url){
        Map<String,String> h=headers.get(url);
        return h==null?Collections.emptyMap():h;
    }
    void cancelScan(){
        if(checks!=null)checks.shutdownNow();
        checks=null;
        scan.setText("Tara");
    }
    void scanList(){
        if(checks!=null){cancelScan();filter();return;}
        if(shown.isEmpty())return;
        final ExecutorService pool=Executors.newFixedThreadPool(4);
        checks=pool;
        scan.setText("Dur");
        checked=passed=0;
        final int total=shown.size();
        count.setText("Kontrol ediliyor · "+total);
        for(Channel c:shown){
            ArrayList<String> links=new ArrayList<>(c.urls);
            Collections.swap(links,0,preferred(c));
            pool.execute(()->{
                String good=null;
                for(String u:links){
                    if(Thread.currentThread().isInterrupted())return;
                    if(StreamCheck.check(u,options(u))){good=u;break;}
                }
                final String result=good;
                runOnUiThread(()->{
                    if(checks!=pool)return;
                    health.put(c.id,result!=null);
                    if(result!=null){
                        passed++;
                        prefs.edit().putString("ok:"+c.id,result).apply();
                    }
                    checked++;
                    if(checked==total){
                        cancelScan();
                        Collections.sort(all,(a,b)->Integer.compare(rank(a),rank(b)));
                        filter();
                    }else ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
                    count.setText(checked+"/"+total+" kontrol  ·  "+passed+" yanıt verdi");
                });
            });
        }
    }
    int rank(Channel c){return !health.containsKey(c.id)?1:health.get(c.id)?0:2;}
    void closePlayer(){
        session++;
        MediaPlayer old=video;
        video=null;
        if(old!=null){
            try{old.setVolume(0,0);old.setDisplay(null);}catch(RuntimeException ignored){}
            release.execute(old::release);
        }
        screen.setKeepScreenOn(false);
    }
    void play(int index){
        tried.clear();
        attempt(index);
    }
    void fit(int w,int h){
        if(w<=0||h<=0||stage.getWidth()==0||stage.getHeight()==0)return;
        float scale=Math.min(stage.getWidth()/(float)w,stage.getHeight()/(float)h);
        screen.setLayoutParams(new FrameLayout.LayoutParams(Math.round(w*scale),Math.round(h*scale),Gravity.CENTER));
    }
    void attempt(int index){
        closePlayer();
        final int ticket=session;
        infoSplash.setVisibility(View.GONE);
        screen.setVisibility(View.VISIBLE);
        source=index;
        final String url=current.urls.get(index);
        tried.add(url);
        String suffix="  ·  "+(index+1)+"/"+current.urls.size();
        status.setText("Bağlanıyor"+suffix);
        MediaPlayer v=new MediaPlayer();
        video=v;
        Runnable next=()->{
            if(ticket!=session)return;
            for(int j=0;j<current.urls.size();j++){
                if(!tried.contains(current.urls.get(j))){attempt(j);return;}
            }
            closePlayer();
            screen.setVisibility(View.GONE);
            health.put(current.id,false);
            prefs.edit().remove("ok:"+current.id).apply();
            status.setText("Açılamadı · Tekrar dokunun");
            ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
        };
        v.setOnErrorListener((mp,a,b)->{stage.post(next);return true;});
        v.setOnCompletionListener(mp->stage.post(next));
        v.setOnVideoSizeChangedListener((mp,w,h)->{if(ticket==session)fit(w,h);});
        v.setOnInfoListener((mp,what,extra)->{
            if(ticket!=session)return true;
            if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START){
                status.setText("Yükleniyor"+suffix);
                if(screen.getKeepScreenOn()){
                    stage.removeCallbacks(next);
                    stage.postDelayed(next,10000);
                }
            }
            if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START){
                stage.removeCallbacks(next);
                health.put(current.id,true);
                prefs.edit().putString("ok:"+current.id,url).apply();
                status.setText("● CANLI"+suffix);
                screen.setKeepScreenOn(true);
            }
            if(what==MediaPlayer.MEDIA_INFO_BUFFERING_END&&screen.getKeepScreenOn()){
                stage.removeCallbacks(next);status.setText("● CANLI"+suffix);
            }
            return true;
        });
        v.setOnPreparedListener(mp->{
            if(ticket==session){
                try{mp.start();}catch(RuntimeException e){stage.post(next);}
            }
        });
        stage.postDelayed(next,current.urls.size()>tried.size()?5500:11000);
        try{
            v.setDisplay(screen.getHolder());
            v.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            v.setDataSource(this,Uri.parse(url),options(url));
            v.prepareAsync();
        }catch(IOException|RuntimeException e){stage.post(next);}
    }
    protected void onStop(){cancelScan();closePlayer();super.onStop();}
    protected void onRestart(){super.onRestart();if(current!=null)play(preferred(current));}
    protected void onDestroy(){revision++;release.shutdown();super.onDestroy();}
}
