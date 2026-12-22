package in.bilalsalmani.photoorbit;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;

public final class MainActivity extends Activity {
    static final int BG=0xffe4e4e4,PANEL=0xffeeeeee,BORDER=0xffbdbdbd,INK=0xff212121,MUTED=0xff575757,LIME=0xff575757,DARK=0xffffffff;
    static final int PERM=51,TRASH=52,VAULT_AUTH=53,EXPORT=54,IMPORT=55,RESTORE=56;
    final ExecutorService work=Executors.newSingleThreadExecutor(), thumbs=Executors.newFixedThreadPool(2);
    final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(12*1024){protected int sizeOf(String k,Bitmap v){return v.getByteCount()/1024+1;}};
    final ArrayList<PhotoIndex.Item> items=new ArrayList<>();
    private PhotoIndex index;ModelStore models;Vault vault;LinearLayout root,body,nav;TextView title,sub,status,scanState,scanBtn,libraryStats;ProgressBar progress;OrbitView orbit;String screen="Orbit",filter="All",query="";boolean loading=false,scanning=false,vaultUnlocked=false,orbitLoading=false;volatile boolean paused=false,stop=false;int processed=0,failures=0;
    File restoreFile; boolean semanticSearching=false;ArrayList<PhotoIndex.Item> semanticResults=null;String semanticQuery="";int searchGeneration=0;final Handler modelHandler=new Handler(Looper.getMainLooper());TextView downloadStatus,downloadAction;ProgressBar downloadProgress;boolean downloadWasRunning;String scanMode=ModelStore.SMART,selectedMode=ModelStore.SMART; TextView indexedStat, foldersStat, duplicateStat, storageStat; LinearLayout albumList;
    @Override public void onCreate(Bundle b){super.onCreate(b);index=new PhotoIndex(this);models=new ModelStore(this);vault=new Vault(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);build();if(access())refresh();}
    @Override protected void onStop(){super.onStop();paused=true;if(scanning)updateStatus();vaultUnlocked=false;}
    @Override protected void onDestroy(){stop=true;modelHandler.removeCallbacksAndMessages(null);work.shutdownNow();thumbs.shutdownNow();super.onDestroy();}
    @Override public void onBackPressed(){if(!screen.equals("Orbit")){screen="Orbit";build();}else super.onBackPressed();}
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    GradientDrawable shape(int fill,int radius,int stroke){GradientDrawable d=fill==PANEL?new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xedffffff,0xa8e6e6e6,0xcfffffff}):new GradientDrawable();if(fill!=PANEL)d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView txt(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    TextView button(String s,boolean primary,Runnable action){TextView t=txt(s,14,primary?DARK:INK,true);t.setGravity(Gravity.CENTER);pad(t,12,13,12,13);t.setMinHeight(dp(46));t.setBackground(SilverUI.glass(this,15,primary));t.setOnClickListener(v->action.run());return t;}
    void weighted(LinearLayout parent,View child,float weight){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,weight);lp.setMargins(dp(3),0,dp(3),0);parent.addView(child,lp);}
    void heading(LinearLayout l,String s){TextView t=txt(s,20,INK,true);l.addView(t);gap(l,10);}
    void build(){
        modelHandler.removeCallbacksAndMessages(null);selectedMode=models.active();
        if(!screen.equals("Vault")||!vaultUnlocked)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); root=col();root.setBackground(SilverUI.background(this));root.setOnApplyWindowInsetsListener((v,in)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}else v.setPadding(0,in.getSystemWindowInsetTop(),0,in.getSystemWindowInsetBottom());return in;});setContentView(root);
        LinearLayout top=row();pad(top,15,8,15,8);
        SilverUI.Icon brandIcon=new SilverUI.Icon(this,"Orbit",INK);top.addView(brandIcon,new LinearLayout.LayoutParams(dp(33),dp(33)));
        LinearLayout brand=col();pad(brand,8,0,0,0);TextView word=txt("Photo Orbit",21,INK,true);word.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));word.setLetterSpacing(-.035f);brand.addView(word);TextView by=txt("BY BILAL SALMANI",9,MUTED,true);by.setLetterSpacing(.10f);brand.addView(by);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout privacy=row();pad(privacy,10,0,10,0);privacy.setBackground(SilverUI.glass(this,22,false));privacy.addView(new SilverUI.Icon(this,"Shield",INK),new LinearLayout.LayoutParams(dp(17),dp(17)));TextView local=txt("  "+ModelStore.title(models.active())+"  ▾",11,INK,true);privacy.addView(local);privacy.setContentDescription("Choose on-device AI model");privacy.setOnClickListener(v->{screen="Models";build();});top.addView(privacy,new LinearLayout.LayoutParams(-2,dp(38)));root.addView(top);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);body=col();pad(body,12,4,12,14);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();pad(nav,4,4,4,4);nav.setBackground(SilverUI.glass(this,27,false));nav.setElevation(dp(3));
        for(String name:new String[]{"Orbit","Library","Clean","Vault"}){boolean selected=screen.equals(name);int color=selected?Color.WHITE:INK;LinearLayout tab=col();tab.setGravity(Gravity.CENTER);pad(tab,1,5,1,5);
            if(selected)tab.setBackground(SilverUI.glass(this,21,true));SilverUI.Icon icon=new SilverUI.Icon(this,name,color);tab.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));TextView label=txt(name,11,color,true);label.setGravity(Gravity.CENTER);tab.addView(label);tab.setContentDescription(name+" tab");tab.setOnClickListener(v->{screen=name;filter="All";query="";resetSemantic();page=0;build();});weighted(nav,tab,1);}
        LinearLayout.LayoutParams navParams=new LinearLayout.LayoutParams(-1,dp(62));navParams.setMargins(dp(10),dp(4),dp(10),dp(7));root.addView(nav,navParams);
        if(screen.equals("Orbit"))home();else if(screen.equals("Library"))library();else if(screen.equals("Clean"))clean();else if(screen.equals("Models"))modelScreen();else showVault();
    }
    boolean access(){if(Build.VERSION.SDK_INT>=33)return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)==PackageManager.PERMISSION_GRANTED||(Build.VERSION.SDK_INT>=34&&checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED);return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    void permission(){if(Build.VERSION.SDK_INT>=34)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED},PERM);else if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO},PERM);else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},PERM);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==PERM){if(access()){refresh();}else toast("Choose photo access to organize your media.");}}
    void refresh(){
        if(loading||scanning)return;loading=true;updateStatus();
        work.submit(()->{List<PhotoIndex.Item> data=index.load();runOnUiThread(()->{if(isFinishing())return;resetSemantic();items.clear();items.addAll(data);loading=false;build();});});
    }
    int count(Predicate<PhotoIndex.Item> pred){int n=0;for(PhotoIndex.Item p:items)if(pred.test(p))n++;return n;}
    long total(Predicate<PhotoIndex.Item> pred){long n=0;for(PhotoIndex.Item p:items)if(pred.test(p))n+=p.size;return n;}
    String size(long n){return android.text.format.Formatter.formatShortFileSize(this,n);}
    void openAlbum(String cat){screen="Library";filter=cat;query="";resetSemantic();page=0;build();}
    boolean current(PhotoIndex.Item p){return p.indexed&&selectedMode.equals(p.engine);}
    String number(int n){return java.text.NumberFormat.getIntegerInstance(Locale.US).format(n);}
    void home(){
        title=txt("Sorting your gallery",27,INK,true);title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));title.setLetterSpacing(-.045f);title.setSingleLine(true);title.setAutoSizeTextTypeUniformWithConfiguration(19,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);body.addView(title,new LinearLayout.LayoutParams(-1,dp(38)));
        body.addView(txt(items.isEmpty()?"Organize photos and videos privately.":number(items.size())+" media files  ·  Private AI scan",12,MUTED,false));gap(body,12);
        LinearLayout numbers=row();pad(numbers,3,1,3,1);numbers.setBackground(SilverUI.glass(this,18,false));
        indexedStat=miniStat(numbers,"Indexed","0",0xff646464);foldersStat=miniStat(numbers,"Folders","0",0xff646464);duplicateStat=miniStat(numbers,"Duplicates","0",0xff646464);storageStat=miniStat(numbers,"Save","0 MB",0xff646464);body.addView(numbers);gap(body,8);
        LinearLayout controls=row();pad(controls,10,8,7,8);controls.setBackground(SilverUI.glass(this,18,false));
        LinearLayout progressColumn=col();scanState=txt("Sorting with AI",13,INK,true);progressColumn.addView(scanState);
        status=txt("",10,MUTED,false);progressColumn.addView(status);gap(progressColumn,5);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(ColorStateList.valueOf(0xff686868));progress.setProgressBackgroundTintList(ColorStateList.valueOf(0xffb7b7b7));progressColumn.addView(progress,new LinearLayout.LayoutParams(-1,dp(5)));controls.addView(progressColumn,new LinearLayout.LayoutParams(0,-2,1));
        scanBtn=button("",true,()->{if(!access())permission();else if(scanning){paused=!paused;updateStatus();}else if(orbitLoading)return;else if(items.isEmpty())refresh();else scan();});scanBtn.setTextSize(12);pad(scanBtn,7,0,7,0);scanBtn.setMinHeight(0);scanBtn.setMaxWidth(dp(95));scanBtn.setSingleLine(true);scanBtn.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-2,dp(44));slp.leftMargin=dp(8);controls.addView(scanBtn,slp);
        LinearLayout refreshBtn=row();refreshBtn.setGravity(Gravity.CENTER);refreshBtn.setBackground(SilverUI.glass(this,15,false));refreshBtn.addView(new SilverUI.Icon(this,"Refresh",INK),new LinearLayout.LayoutParams(dp(22),dp(22)));refreshBtn.setContentDescription("Refresh gallery");refreshBtn.setOnClickListener(v->{if(!access())permission();else refresh();});LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(dp(44),dp(44));rlp.leftMargin=dp(5);controls.addView(refreshBtn,rlp);body.addView(controls);gap(body,9);
        orbit=new OrbitView(this);orbit.tap=this::detail;orbit.albumTap=this::openAlbum;
        int windowDp=getResources().getConfiguration().screenHeightDp;int stageHeight=getResources().getConfiguration().screenWidthDp>620?390:Math.max(345,Math.min(405,windowDp-300));
        body.addView(orbit,new LinearLayout.LayoutParams(-1,dp(stageHeight)));gap(body,2);
        TextView gesture=txt("Drag to rotate  ·  Pinch to zoom  ·  Tap a folder",10,MUTED,false);gesture.setGravity(Gravity.CENTER);body.addView(gesture);
        gap(body,16);heading(body,"Smart albums");albumList=col();body.addView(albumList);renderAlbums();
        orbitLoading=false;loadOrbit();updateStatus();
    }
    void renderAlbums(){if(albumList==null)return;albumList.removeAllViews();for(String cat:PhotoIndex.CATEGORIES){int n=count(p->p.indexed&&p.category.equals(cat));if(n>0)album(albumList,cat,n,()->openAlbum(cat));}if(count(p->p.indexed)==0)albumList.addView(txt("Your albums will appear as AI identifies what is in each photo.",13,MUTED,false));}
    TextView miniStat(LinearLayout group,String label,String value,int dot){
        LinearLayout b=col();pad(b,6,7,4,6);TextView lab=txt(label,10,MUTED,true);lab.setSingleLine(true);b.addView(lab);
        TextView val=txt(value,19,INK,true);val.setSingleLine(true);val.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));val.setAutoSizeTextTypeUniformWithConfiguration(12,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);b.addView(val,new LinearLayout.LayoutParams(-1,dp(27)));weighted(group,b,1);return val;
    }
    void stat(LinearLayout r,String label,String value){LinearLayout box=col();pad(box,12,12,12,12);box.setBackground(SilverUI.glass(this,18,false));box.addView(txt(value,22,INK,true));box.addView(txt(label,11,MUTED,false));weighted(r,box,1);}
    void album(LinearLayout l,String name,int n,Runnable action){LinearLayout r=row();pad(r,14,14,14,14);r.setBackground(SilverUI.glass(this,17,false));r.addView(txt(name,15,INK,true),new LinearLayout.LayoutParams(0,-2,1));r.addView(txt(n+"  ›",13,LIME,false));r.setOnClickListener(v->action.run());l.addView(r);gap(l,6);}
    Bitmap smallBitmap(PhotoIndex.Item p){try{return index.thumb(p,100);}catch(Exception e){return null;}}
    void loadOrbit(){
        if(items.isEmpty())return;final OrbitView target=orbit;orbitLoading=true;
        final ArrayList<PhotoIndex.Item> selected=new ArrayList<>();final int ncat=PhotoIndex.CATEGORIES.length;final int[] counts=new int[ncat];final Set<String> known=new HashSet<>();
        final List<List<PhotoIndex.Item>> representatives=new ArrayList<>();for(int i=0;i<ncat;i++)representatives.add(new ArrayList<>());
        for(PhotoIndex.Item item:items){if(current(item)){known.add(item.uri.toString());int k=target.category(item.category);counts[k]++;if(representatives.get(k).size()<3)representatives.get(k).add(item);}else if(selected.size()<OrbitView.MAX_TILES)selected.add(item);}
        boolean allIndexed=known.size()==items.size();if(allIndexed){for(PhotoIndex.Item item:items){if(selected.size()>=OrbitView.MAX_TILES)break;selected.add(item);}}
        thumbs.submit(()->{ArrayList<Bitmap> b=new ArrayList<>();for(PhotoIndex.Item item:selected)b.add(smallBitmap(item));List<List<Bitmap>> previews=new ArrayList<>();for(List<PhotoIndex.Item> group:representatives){List<Bitmap> images=new ArrayList<>();for(PhotoIndex.Item item:group){Bitmap image=smallBitmap(item);if(image!=null)images.add(image);}previews.add(images);}
            runOnUiThread(()->{if(target==orbit&&target.isAttachedToWindow()){target.setData(selected,b,counts,previews,known,allIndexed);if(scanning)target.begin(false);orbitLoading=false;updateStatus();}});
        });
    }
    Bitmap bitmap(PhotoIndex.Item p){String key=p.uri+":"+p.modified;Bitmap b=cache.get(key);if(b!=null)return b;try{b=index.thumb(p,220);cache.put(key,b);return b;}catch(Exception e){return null;}}
    void updateStatus(){
        if(!screen.equals("Orbit")||status==null||scanState==null)return;int n=0,dupes=0;long bytes=0;Set<String> folders=new HashSet<>();
        for(PhotoIndex.Item item:items){if(current(item)){n++;folders.add(item.category);}if(item.duplicate){dupes++;bytes+=item.size;}}
        if(indexedStat!=null){indexedStat.setText(number(n));foldersStat.setText(number(folders.size()));duplicateStat.setText(number(dupes));storageStat.setText(size(bytes));}
        if(loading){scanState.setText("Reading gallery");status.setText("Please wait");}
        else if(scanning){scanState.setText(paused?"AI sorting paused":"Sorting · "+ModelStore.title(scanMode));status.setText(number(processed)+" / "+number(items.size())+" · "+number(failures)+" skipped");}
        else if(orbitLoading){scanState.setText("Preparing globe");status.setText("Loading photo previews");}
        else {scanState.setText(!access()?"Photo access needed":n==items.size()&&n>0?"Gallery indexed":"Ready · "+ModelStore.title(models.active()));status.setText(number(n)+" / "+number(items.size())+" indexed"+(failures>0?" · "+number(failures)+" skipped":""));}
        progress.setMax(Math.max(1,items.size()));progress.setProgress(scanning?processed:n);
        scanBtn.setText(!access()?"Allow":loading||orbitLoading&&!scanning?"Loading…":scanning?(paused?"▶ Resume":"Ⅱ Pause"):items.isEmpty()?"Read":n==items.size()?"Rescan":"✦  Sort AI");
        scanBtn.setContentDescription(!access()?"Allow photo access":scanning?(paused?"Resume AI sorting":"Pause AI sorting"):n==items.size()?"Rescan gallery":"Start AI sorting");scanBtn.setEnabled(!loading&&(!orbitLoading||scanning));
    }
    void scan(){
        if(scanning||loading||orbitLoading||semanticSearching)return;scanning=true;paused=false;stop=false;processed=0;failures=0;scanMode=models.active();final String selected=scanMode;
        boolean rescan=count(this::current)==items.size();ArrayList<PhotoIndex.Item> pending=new ArrayList<>();for(PhotoIndex.Item item:items)if(rescan||!current(item))pending.add(item);int already=items.size()-pending.size();processed=already;
        if(orbit!=null)orbit.begin(rescan);updateStatus();
        work.submit(()->{try(PhotoIndex.Engine ai=index.new Engine(selected)){int errors=0;for(int i=0;i<pending.size();i++){PhotoIndex.Item item=pending.get(i);if(stop||Thread.currentThread().isInterrupted())break;while(paused&&!stop)Thread.sleep(250);if(stop)break;
                    boolean success=false;try{ai.analyze(item);success=item.indexed&&selected.equals(item.engine);}catch(Exception ex){errors++;android.util.Log.w("PhotoOrbit","Media could not be indexed",ex);}
                    final boolean ok=success;final Bitmap image=success?smallBitmap(item):null;
                    int upcoming=i+OrbitView.MAX_TILES;final PhotoIndex.Item next=upcoming<pending.size()?pending.get(upcoming):null;final Bitmap nextImage=next==null?null:smallBitmap(next);
                    final int done=already+i+1,err=errors;runOnUiThread(()->{processed=done;failures=err;updateStatus();if(screen.equals("Orbit")&&orbit!=null){if(ok)orbit.onSorted(item,image);if(next!=null)orbit.enqueue(next,nextImage);}});
                }PhotoIndex.groupDuplicates(new ArrayList<>(items));
            }catch(Exception|LinkageError e){android.util.Log.e("PhotoOrbit","AI engine could not start",e);runOnUiThread(()->new AlertDialog.Builder(this).setTitle("AI model could not run").setMessage("The selected model could not initialize or the scan was interrupted. Your photos and previous index are safe. Try Fast AI from AI Models if your device has limited memory.").setPositiveButton("OK",null).show());}
            finally{runOnUiThread(()->{scanning=false;if(!isFinishing()&&screen.equals("Orbit")){if(orbit!=null)orbit.finish(count(this::current)==items.size()&&failures==0);updateStatus();renderAlbums();}else if(!isFinishing())build();});}});
    }
    void chooseModel(String mode){if(scanning||semanticSearching){toast("Stop the current scan or search first.");return;}models.setActive(mode);resetSemantic();screen="Orbit";build();toast(ModelStore.title(mode)+" selected. Tap Sort AI to index using this model.");}
    void modelScreen(){
        heading(body,"AI models");body.addView(txt("All photo analysis stays on your device. Only optional model downloads use internet.",13,MUTED,false));gap(body,13);
        if(scanning){body.addView(button("Stop current scan · keep progress",false,()->{stop=true;paused=false;toast("Stopping after current photo…");}));gap(body,8);}
        modelCard(ModelStore.FAST,"MobileNet V1","4.3 MB · Built in","Fast object labels and OCR. Best for lower-memory phones.");
        modelCard(ModelStore.SMART,"TinyCLIP 39M","~90 MB · Built in","Recommended. Semantic albums, local natural-language image search.");
        LinearLayout ultra=col();pad(ultra,14,13,14,13);ultra.setBackground(SilverUI.glass(this,20,false));ultra.addView(txt("Ultra AI · SigLIP 2",18,INK,true));
        ultra.addView(txt("412 MB download · Advanced semantic matching",12,MUTED,true));gap(ultra,5);ultra.addView(txt("For powerful phones. More storage, RAM and processing time. Wi-Fi recommended.",13,MUTED,false));gap(ultra,8);
        downloadStatus=txt("",12,MUTED,false);ultra.addView(downloadStatus);downloadProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);downloadProgress.setMax(1000);downloadProgress.setProgressTintList(ColorStateList.valueOf(LIME));ultra.addView(downloadProgress,new LinearLayout.LayoutParams(-1,dp(6)));gap(ultra,8);
        downloadAction=button("",true,()->{if(ModelStore.downloading){models.cancel();return;}if(models.ready()){chooseModel(ModelStore.ULTRA);return;}
            new AlertDialog.Builder(this).setTitle("Download Ultra AI?").setMessage("Downloads approximately 412 MB of public model files to private app storage. Your photos are not uploaded. Wi-Fi is recommended; advanced processing may heat your phone or use more battery.").setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->{models.start();downloadWasRunning=true;updateDownload();}).show();});
        ultra.addView(downloadAction);if(models.ready()){gap(ultra,5);ultra.addView(button("Remove downloaded Ultra model",false,()->{if(scanning||semanticSearching){toast("Stop scan or search first");return;}new AlertDialog.Builder(this).setTitle("Remove Ultra AI files?").setMessage("Only downloaded model files are removed. Photos and indexes stay on device. Smart AI will be selected if needed.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{models.remove();build();}).show();}));}
        body.addView(ultra);gap(body,12);body.addView(button("Privacy & export options",false,this::showPrivacy));gap(body,7);body.addView(button("Model licenses",false,()->new AlertDialog.Builder(this).setTitle("Third-party model credits").setMessage("TinyCLIP (Microsoft / wkcn), MIT. Google SigLIP 2, Apache 2.0. ONNX Runtime, MIT. Full notices included with APK and source repository.").setPositiveButton("OK",null).show()));
        downloadWasRunning=ModelStore.downloading;updateDownload();modelHandler.postDelayed(modelTick,300);
    }
    final Runnable modelTick=new Runnable(){public void run(){if(isFinishing()||!screen.equals("Models"))return;if(downloadWasRunning&&!ModelStore.downloading){build();return;}updateDownload();modelHandler.postDelayed(this,400);}};
    void updateDownload(){if(!screen.equals("Models")||downloadStatus==null)return;boolean running=ModelStore.downloading,ready=models.ready();downloadProgress.setVisibility(running?View.VISIBLE:View.GONE);
        downloadProgress.setProgress((int)Math.min(1000,ModelStore.downloaded*1000/ModelStore.TOTAL));
        downloadStatus.setText(running?ModelStore.message+" · "+size(ModelStore.downloaded)+" / "+size(ModelStore.TOTAL):ready?"Downloaded and checksum verified"+(ModelStore.ULTRA.equals(models.active())?" · Active":""):ModelStore.message.isEmpty()?"Not installed":ModelStore.message);
        downloadAction.setText(running?"Cancel download":ready?(ModelStore.ULTRA.equals(models.active())?"Use Ultra AI (active)":"Use Ultra AI"):"Download Ultra AI");
    }
    void modelCard(String mode,String title,String subtitle,String description){
        LinearLayout card=col();pad(card,14,13,14,13);card.setBackground(SilverUI.glass(this,20,false));boolean active=mode.equals(models.active());
        card.addView(txt(title+(active?"  ·  Active":""),18,INK,true));card.addView(txt(subtitle,12,MUTED,true));gap(card,5);card.addView(txt(description,13,MUTED,false));gap(card,8);card.addView(button(active?"Selected · "+ModelStore.title(mode):"Use "+ModelStore.title(mode),active,()->chooseModel(mode)));body.addView(card);gap(body,8);
    }
    void resetSemantic(){semanticResults=null;semanticQuery="";searchGeneration++;}
    void semanticSearch(){
        final String q=query.trim(),mode=models.active();if(q.isEmpty()){toast("Type what you want to find");return;}if(ModelStore.FAST.equals(mode)){toast("Choose Smart AI or Ultra AI from AI Models");return;}
        if(scanning||loading||semanticSearching){toast("Finish or stop the active scan first");return;}
        final ArrayList<PhotoIndex.Item> data=new ArrayList<>();for(PhotoIndex.Item item:items)if(mode.equals(item.engine)&&item.embedding!=null)data.add(item);
        if(data.isEmpty()){toast("Run AI sorting with this model first");return;}final int generation=++searchGeneration;semanticSearching=true;semanticResults=null;renderLibrary();toast("Searching on-device…");
        work.submit(()->{try(SemanticEngine engine=new SemanticEngine(models,mode)){float[] vector=engine.query(q);HashMap<PhotoIndex.Item,Float> scores=new HashMap<>();for(PhotoIndex.Item item:data)scores.put(item,SemanticEngine.similarity(vector,item.embedding));data.sort((a,b)->Float.compare(scores.get(b),scores.get(a)));
            final ArrayList<PhotoIndex.Item> best=new ArrayList<>(data.subList(0,Math.min(150,data.size())));
            runOnUiThread(()->{semanticSearching=false;if(generation==searchGeneration&&screen.equals("Library")&&q.equals(query.trim())){semanticQuery=q;semanticResults=best;page=0;renderLibrary();}});
        }catch(Exception|LinkageError e){android.util.Log.e("PhotoOrbit","Semantic search failed",e);runOnUiThread(()->{semanticSearching=false;if(screen.equals("Library"))renderLibrary();toast("AI search unavailable on this device");});}});
    }
    void searchBar(LinearLayout parent,Runnable changed){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setHint("Describe a photo or search text");e.setBackground(shape(PANEL,15,BORDER));pad(e,14,12,14,12);e.setText(query);parent.addView(e,new LinearLayout.LayoutParams(-1,dp(52)));e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){query=s.toString();resetSemantic();changed.run();}public void afterTextChanged(Editable s){}});}
    boolean matches(PhotoIndex.Item p,String q){if(q.trim().isEmpty())return true;String hay=(p.name+" "+p.category+" "+p.tags+" "+p.ocr+" "+p.custom+" "+p.folder).toLowerCase(Locale.ROOT);for(String word:q.toLowerCase(Locale.ROOT).split("\\s+")){if(word.length()<3||Arrays.asList("the","with","where","photos","photo","of","and","show","me","are","from").contains(word))continue;if(!hay.contains(word))return false;}return true;}
    LinearLayout resultGrid;int page=0;
    void library(){
        heading(body,"Your library");body.addView(txt("Search text and filenames, or describe a scene with Smart AI.",13,MUTED,false));gap(body,9);searchBar(body,()->{page=0;renderLibrary();});gap(body,7);body.addView(button("✦  Search photos with "+ModelStore.title(models.active()),true,this::semanticSearch));gap(body,9);
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();Set<String> names=new LinkedHashSet<>();names.add("All");names.addAll(Arrays.asList(PhotoIndex.CATEGORIES));for(PhotoIndex.Item p:items)if(!p.custom.isEmpty())names.add(p.custom);
        for(String cat:names){if(!cat.equals("All")&&count(p->p.category.equals(cat)||p.custom.equals(cat))==0)continue;TextView chip=button(cat,cat.equals(filter),()->{filter=cat;page=0;build();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(0,0,dp(7),0);chips.addView(chip,lp);}hs.addView(chips);body.addView(hs);gap(body,12);
        resultGrid=col();body.addView(resultGrid);renderLibrary();
    }
    void renderLibrary(){if(resultGrid==null)return;resultGrid.removeAllViews();ArrayList<PhotoIndex.Item> results=new ArrayList<>();
        boolean ai=semanticResults!=null&&semanticQuery.equals(query.trim());List<PhotoIndex.Item> source=ai?semanticResults:items;
        for(PhotoIndex.Item p:source)if((filter.equals("All")||p.category.equals(filter)||p.custom.equals(filter))&&(ai||matches(p,query)))results.add(p);
        resultGrid.addView(txt(semanticSearching?"Searching locally…":ai?results.size()+" closest visual matches · Ranked by AI":results.size()+" media files",13,MUTED,false));gap(resultGrid,8);grid(resultGrid,results,page,()->{page++;renderLibrary();},()->{page--;renderLibrary();});}
    void grid(LinearLayout parent,List<PhotoIndex.Item> all,int page,Runnable next,Runnable prev){
        if(all.isEmpty()){parent.addView(txt(access()?"No matching media. Run AI sorting to generate labels.":"Allow gallery access from the Orbit tab.",15,MUTED,false));return;}
        int start=Math.max(0,Math.min(page*60,((all.size()-1)/60)*60)),end=Math.min(all.size(),start+60);
        for(int i=start;i<end;i+=3){LinearLayout r=row();r.setGravity(Gravity.TOP);for(int j=i;j<i+3;j++){if(j>=end){weighted(r,new View(this),1);continue;}PhotoIndex.Item p=all.get(j);LinearLayout cell=col();ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(0xffd1d1d1,12,0));image.setClipToOutline(true);cell.addView(image,new LinearLayout.LayoutParams(-1,dp(108)));image.setContentDescription(p.name);loadImage(image,p);
                TextView label=txt(p.video()?"▶ "+p.name:p.name,10,MUTED,false);label.setSingleLine(true);label.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.addView(label);cell.setOnClickListener(v->detail(p));weighted(r,cell,1);}parent.addView(r);gap(parent,9);}
        if(all.size()>60){LinearLayout r=row();if(start>0)weighted(r,button("Previous",false,prev),1);if(end<all.size())weighted(r,button("More",false,next),1);parent.addView(r);}
    }
    void loadImage(ImageView target,PhotoIndex.Item p){Bitmap existing=cache.get(p.uri+":"+p.modified);if(existing!=null){target.setImageBitmap(existing);return;}thumbs.submit(()->{Bitmap b=bitmap(p);runOnUiThread(()->{if(target.isAttachedToWindow()&&b!=null)target.setImageBitmap(b);});});}
    void clean(){
        heading(body,"Clean up");body.addView(txt("Review suggestions. Nothing is removed automatically.",14,MUTED,false));gap(body,16);
        LinearLayout stats=row();stat(stats,"Duplicates",String.valueOf(count(p->p.duplicate)));stat(stats,"Potential space",size(total(p->p.duplicate)));body.addView(stats);gap(body,12);
        String[] options={"Exact duplicates","Similar photos","Possible blur","Best candidates"};for(String option:options){Predicate<PhotoIndex.Item> pred=option.equals(options[0])?p->p.duplicate:option.equals(options[1])?p->p.similar&&!p.duplicate:option.equals(options[2])?p->p.indexed&&!p.video()&&!p.screenshot()&&p.blur<65: p->p.keep;
            album(body,option,count(pred),()->{review(option,pred);});}
        gap(body,10);if(count(p->p.indexed)==0)body.addView(txt("Run AI sorting first. Similarity and blur are estimates, not proof of interchangeable photos.",13,MUTED,false));
    }
    void review(String heading,Predicate<PhotoIndex.Item> pred){
        body.removeAllViews();body.addView(button("‹  Back to cleanup",false,()->build()));gap(body,12);heading(body,heading);ArrayList<PhotoIndex.Item> results=new ArrayList<>();for(PhotoIndex.Item p:items)if(pred.test(p))results.add(p);
        body.addView(txt(results.size()+" suggestions · tap to inspect",13,MUTED,false));gap(body,10);
        Set<PhotoIndex.Item> selected=new LinkedHashSet<>();if(results.isEmpty()){body.addView(txt("Nothing to review.",14,MUTED,false));return;}
        for(PhotoIndex.Item p:results.subList(0,Math.min(100,results.size()))){LinearLayout r=row();pad(r,4,4,4,4);ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.CENTER_CROP);r.addView(im,new LinearLayout.LayoutParams(dp(76),dp(76)));loadImage(im,p);LinearLayout info=col();pad(info,9,0,5,0);info.addView(txt(p.name,13,INK,true));info.addView(txt(size(p.size),12,MUTED,false));r.addView(info,new LinearLayout.LayoutParams(0,-2,1));info.setOnClickListener(v->detail(p));CheckBox cb=new CheckBox(this);cb.setButtonTintList(ColorStateList.valueOf(LIME));cb.setContentDescription("Select "+p.name);cb.setOnCheckedChangeListener((b,on)->{if(on)selected.add(p);else selected.remove(p);});r.addView(cb);body.addView(r);gap(body,5);}
        if(results.size()>100)body.addView(txt("First 100 results shown. Refresh after reviewing.",12,MUTED,false));if(!heading.equals("Best candidates"))body.addView(button("Move selected to trash",true,()->trash(selected)));
    }
    void detail(PhotoIndex.Item p){
        LinearLayout content=col();pad(content,16,8,16,16);ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.FIT_CENTER);content.addView(im,new LinearLayout.LayoutParams(-1,dp(280)));thumbs.submit(()->{try{Bitmap b=index.thumb(p,900);runOnUiThread(()->im.setImageBitmap(b));}catch(Exception ignored){}});
        content.addView(txt(p.name,15,INK,true));content.addView(txt(p.category+" · "+size(p.size)+(p.indexed?" · Indexed":" · Not indexed"),13,MUTED,false));gap(content,8);if(!p.tags.isEmpty())content.addView(txt("AI labels: "+p.tags,13,INK,false));if(!p.ocr.isEmpty())content.addView(txt("Text: "+p.ocr.substring(0,Math.min(500,p.ocr.length())),12,MUTED,false));gap(content,10);
        content.addView(button("Open original",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(p.uri,p.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){toast("No compatible viewer");}}));
        gap(content,5);content.addView(button("Assign to smart album",false,()->assign(p)));gap(content,5);content.addView(button("Make encrypted vault copy",false,()->new AlertDialog.Builder(this).setTitle("Encrypted copy").setMessage("A private encrypted copy will be made. The original remains in your gallery.").setNegativeButton("Cancel",null).setPositiveButton("Copy",(d,w)->work.submit(()->{try{vault.add(p);runOnUiThread(()->toast("Encrypted copy saved"));}catch(Exception e){runOnUiThread(()->toast("Could not create vault copy"));}})).show()));
        gap(content,5);content.addView(button("Review for trash",false,()->trash(Collections.singleton(p))));
        ScrollView sc=new ScrollView(this);sc.addView(content);new AlertDialog.Builder(this).setView(sc).setPositiveButton("Done",null).show();
    }
    void assign(PhotoIndex.Item p){EditText e=new EditText(this);e.setText(p.custom);e.setHint("Album name");new AlertDialog.Builder(this).setTitle("Custom album").setView(e).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{p.custom=e.getText().toString().trim();if(!p.indexed){toast("Scan this photo before saving an album.");return;}work.submit(()->index.save(p));toast("Album updated");if(screen.equals("Library"))build();}).show();}
    void trash(Collection<PhotoIndex.Item> selected){if(selected.isEmpty()){toast("Select photos to review");return;}if(Build.VERSION.SDK_INT<30){toast("Use the original gallery app to delete on this Android version");return;}ArrayList<Uri> uris=new ArrayList<>();for(PhotoIndex.Item p:selected)uris.add(p.uri);new AlertDialog.Builder(this).setTitle("Move "+uris.size()+" file(s) to trash?").setMessage("Android will ask for confirmation. You can recover them in the system trash, where supported.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{try{startIntentSenderForResult(MediaStore.createTrashRequest(getContentResolver(),uris,true).getIntentSender(),TRASH,null,0,0,0);}catch(Exception e){toast("Android doesn't allow trashing these files");}}).show();}
    void showVault(){
        heading(body,"Private vault");body.addView(txt("Local, AES-256-GCM encrypted copies. Originals are not moved.",14,MUTED,false));gap(body,16);
        if(!vaultUnlocked){body.addView(button("Unlock vault",true,()->{KeyguardManager km=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);if(km.isDeviceSecure()){Intent intent=km.createConfirmDeviceCredentialIntent("Unlock Photo Orbit","Verify your device PIN, pattern or password.");if(intent!=null)startActivityForResult(intent,VAULT_AUTH);}else{toast("Set a device screen lock before unlocking the vault.");}}));gap(body,12);body.addView(txt("To add a file, open it in Library and choose Make encrypted vault copy. Removing the app removes the vault.",13,MUTED,false));return;}
        body.addView(button("Lock vault",false,()->{vaultUnlocked=false;build();}));gap(body,12);File[] files=vault.list();body.addView(txt(files.length+" encrypted copies",13,MUTED,false));gap(body,10);for(File file:files){album(body,"Encrypted photo",0,()->vaultDetail(file));}
    }
    void vaultDetail(File file){work.submit(()->{try{String name=vault.name(file);runOnUiThread(()->new AlertDialog.Builder(this).setTitle(name).setMessage("Restore makes a decrypted copy in a folder you choose.").setNegativeButton("Close",null).setNeutralButton("Remove copy",(d,w)->new AlertDialog.Builder(this).setTitle("Permanently remove encrypted copy?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(a,b)->{file.delete();build();}).show()).setPositiveButton("Restore",(d,w)->{restoreFile=file;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,RESTORE);}).show());}catch(Exception e){runOnUiThread(()->toast("Cannot unlock this file"));}});}
    void showPrivacy(){new AlertDialog.Builder(this).setTitle("Privacy & on-device AI").setMessage("Photo Orbit uses local AI models, English OCR and face detection. Internet permission is used only for optional public model downloads. Photos, search queries and indexes are processed locally and are not uploaded. Face detection does not identify people. AI labels can be incorrect. Original files are not automatically changed.").setNeutralButton("Clear index",(d,w)->new AlertDialog.Builder(this).setTitle("Clear cached analysis?").setMessage("This removes local labels, extracted text, hashes and embeddings, but not photos or vault copies.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(a,b)->{if(scanning||semanticSearching){toast("Finish or close scanning/search first");return;}work.submit(()->{index.getWritableDatabase().delete("photos",null,null);runOnUiThread(()->refresh());});}).show()).setNegativeButton("Export sorted copies",(d,w)->{if(scanning){toast("Finish scanning first");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);startActivityForResult(i,EXPORT);}).setPositiveButton("OK",null).show();}
    void export(Uri tree){ArrayList<PhotoIndex.Item> data=new ArrayList<>(items);toast("Exporting copies…");work.submit(()->{int ok=0;Map<String,Uri> dirs=new HashMap<>();Uri base=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));for(PhotoIndex.Item p:data){try{String category=p.custom.isEmpty()?p.category:p.custom;Uri dir=dirs.get(category);if(dir==null){dir=DocumentsContract.createDocument(getContentResolver(),base,DocumentsContract.Document.MIME_TYPE_DIR,category.replaceAll("[/\\\\]","_"));if(dir==null)continue;dirs.put(category,dir);}Uri target=DocumentsContract.createDocument(getContentResolver(),dir,p.mime,p.name);if(target==null)continue;try(InputStream in=getContentResolver().openInputStream(p.uri);OutputStream out=getContentResolver().openOutputStream(target)){if(in==null||out==null)continue;byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}ok++;}catch(Exception e){android.util.Log.w("PhotoOrbit","Copy failed",e);}}final int result=ok;runOnUiThread(()->toast("Exported "+result+" of "+data.size()+" copies"));});}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r==TRASH&&result==RESULT_OK){refresh();}else if(r==VAULT_AUTH&&result==RESULT_OK){vaultUnlocked=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);build();}else if(r==EXPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null)export(data.getData());else if(r==RESTORE&&result==RESULT_OK&&data!=null&&restoreFile!=null){File f=restoreFile;Uri uri=data.getData();work.submit(()->{try(DataInputStream in=vault.open(f);OutputStream out=getContentResolver().openOutputStream(uri)){in.readUTF();in.readUTF();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);runOnUiThread(()->toast("Restored copy"));}catch(Exception e){runOnUiThread(()->toast("Restore failed"));}});}}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
