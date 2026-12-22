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
    static final int BG=0xff111113,PANEL=0xff1b1d1e,BORDER=0xff303433,INK=0xfff2f4f0,MUTED=0xffa0a8a4,LIME=0xffd5fbaa,DARK=0xff141d16;
    static final int PERM=51,TRASH=52,VAULT_AUTH=53,EXPORT=54,IMPORT=55,RESTORE=56;
    final ExecutorService work=Executors.newSingleThreadExecutor(), thumbs=Executors.newFixedThreadPool(2);
    final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(12*1024){protected int sizeOf(String k,Bitmap v){return v.getByteCount()/1024+1;}};
    final ArrayList<PhotoIndex.Item> items=new ArrayList<>();
    private PhotoIndex index;Vault vault;LinearLayout root,body,nav;TextView title,sub,status,scanBtn,libraryStats;ProgressBar progress;OrbitView orbit;String screen="Orbit",filter="All",query="";boolean loading=false,scanning=false,paused=false,stop=false,vaultUnlocked=false;int processed=0,failures=0;
    File restoreFile;
    @Override public void onCreate(Bundle b){super.onCreate(b);index=new PhotoIndex(this);vault=new Vault(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);build();if(access())refresh();}
    @Override protected void onStop(){super.onStop();paused=true;if(scanning)updateStatus();vaultUnlocked=false;}
    @Override protected void onDestroy(){stop=true;work.shutdownNow();thumbs.shutdownNow();super.onDestroy();}
    @Override public void onBackPressed(){if(!screen.equals("Orbit")){screen="Orbit";build();}else super.onBackPressed();}
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    GradientDrawable shape(int fill,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView txt(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    TextView button(String s,boolean primary,Runnable action){TextView t=txt(s,14,primary?DARK:INK,true);t.setGravity(Gravity.CENTER);pad(t,12,13,12,13);t.setMinHeight(dp(46));t.setBackground(shape(primary?LIME:PANEL,15,primary?0:BORDER));t.setOnClickListener(v->action.run());return t;}
    void weighted(LinearLayout parent,View child,float weight){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,weight);lp.setMargins(dp(3),0,dp(3),0);parent.addView(child,lp);}
    void heading(LinearLayout l,String s){TextView t=txt(s,20,INK,true);l.addView(t);gap(l,10);}
    void build(){
        if(!screen.equals("Vault")||!vaultUnlocked)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); root=col();root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((v,in)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}else v.setPadding(0,in.getSystemWindowInsetTop(),0,in.getSystemWindowInsetBottom());return in;});setContentView(root);
        LinearLayout top=row();pad(top,20,12,20,10);
        LinearLayout brand=col();TextView word=txt("photo orbit",29,INK,true);word.setLetterSpacing(-.04f);brand.addView(word);TextView by=txt("BY BILAL SALMANI",10,MUTED,true);by.setLetterSpacing(.13f);brand.addView(by);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));TextView privacy=button("◉  Local",false,()->showPrivacy());top.addView(privacy,new LinearLayout.LayoutParams(dp(87),dp(42)));root.addView(top);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);body=col();pad(body,18,8,18,22);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();pad(nav,8,8,8,9);nav.setBackground(shape(0xff17191a,0,BORDER));
        for(String s:new String[]{"Orbit","Library","Clean","Vault"}){TextView tab=txt((s.equals("Orbit")?"◉":s.equals("Library")?"▦":s.equals("Clean")?"◇":"▣")+"\n"+s,13,screen.equals(s)?LIME:MUTED,true);tab.setGravity(Gravity.CENTER);tab.setLineSpacing(dp(4),1);pad(tab,0,6,0,6);if(screen.equals(s))tab.setBackground(shape(0xff28332a,13,0));tab.setOnClickListener(v->{screen=s;filter="All";query="";build();});weighted(nav,tab,1);}
        root.addView(nav);if(screen.equals("Orbit"))home();else if(screen.equals("Library"))library();else if(screen.equals("Clean"))clean();else showVault();
    }
    boolean access(){if(Build.VERSION.SDK_INT>=33)return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)==PackageManager.PERMISSION_GRANTED||(Build.VERSION.SDK_INT>=34&&checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED);return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    void permission(){if(Build.VERSION.SDK_INT>=34)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED},PERM);else if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO},PERM);else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},PERM);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==PERM){if(access()){refresh();}else toast("Choose photo access to organize your media.");}}
    void refresh(){
        if(loading||scanning)return;loading=true;updateStatus();
        work.submit(()->{List<PhotoIndex.Item> data=index.load();runOnUiThread(()->{if(isFinishing())return;items.clear();items.addAll(data);loading=false;build();});});
    }
    int count(Predicate<PhotoIndex.Item> pred){int n=0;for(PhotoIndex.Item p:items)if(pred.test(p))n++;return n;}
    long total(Predicate<PhotoIndex.Item> pred){long n=0;for(PhotoIndex.Item p:items)if(pred.test(p))n+=p.size;return n;}
    String size(long n){return android.text.format.Formatter.formatShortFileSize(this,n);}
    void home(){
        title=txt("Your gallery,\nin orbit.",35,INK,true);title.setLetterSpacing(-.045f);body.addView(title);gap(body,7);body.addView(txt("Find the stories hidden in your camera roll.",14,MUTED,false));gap(body,18);
        LinearLayout hero=col();pad(hero,8,10,8,13);hero.setBackground(shape(0xff161a19,25,BORDER));LinearLayout bar=row();pad(bar,10,4,10,0);TextView lab=txt("●  PHOTO SPHERE",11,LIME,true);lab.setLetterSpacing(.09f);bar.addView(lab,new LinearLayout.LayoutParams(0,-2,1));TextView mode=txt(items.isEmpty()?"DEMO":"3D VIEW",11,MUTED,true);bar.addView(mode);hero.addView(bar);
        orbit=new OrbitView(this);orbit.tap=this::detail;hero.addView(orbit,new LinearLayout.LayoutParams(-1,dp(290)));TextView gesture=txt("Drag to rotate  ·  Pinch to zoom  ·  Tap a photo",11,MUTED,false);gesture.setGravity(Gravity.CENTER);hero.addView(gesture);body.addView(hero);loadOrbit();
        gap(body,13);LinearLayout stats=row();stat(stats,"Photos",String.valueOf(count(p->!p.video())));stat(stats,"Videos",String.valueOf(count(p->p.video())));stat(stats,"Indexed",String.valueOf(count(p->p.indexed)));body.addView(stats);
        gap(body,14);status=txt("",13,MUTED,false);body.addView(status);gap(body,6);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(ColorStateList.valueOf(LIME));progress.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));body.addView(progress,new LinearLayout.LayoutParams(-1,dp(7)));gap(body,12);
        scanBtn=button("",true,()->{if(!access())permission();else if(scanning){paused=!paused;updateStatus();}else if(items.isEmpty())refresh();else scan();});body.addView(scanBtn);gap(body,8);body.addView(button("Refresh gallery",false,()->{if(!access())permission();else refresh();}));gap(body,20);
        heading(body,"Smart albums");for(String cat:PhotoIndex.CATEGORIES){int n=count(p->p.category.equals(cat));if(n==0)continue;album(body,cat,n,()->{screen="Library";filter=cat;query="";build();});}if(items.isEmpty())body.addView(txt("Grant gallery access to see your own photos in the sphere.",13,MUTED,false));updateStatus();
    }
    void stat(LinearLayout r,String label,String value){LinearLayout box=col();pad(box,12,12,12,12);box.setBackground(shape(PANEL,16,BORDER));box.addView(txt(value,22,INK,true));box.addView(txt(label,11,MUTED,false));weighted(r,box,1);}
    void album(LinearLayout l,String name,int n,Runnable action){LinearLayout r=row();pad(r,14,14,14,14);r.setBackground(shape(PANEL,14,BORDER));r.addView(txt(name,15,INK,true),new LinearLayout.LayoutParams(0,-2,1));r.addView(txt(n+"  ›",13,LIME,false));r.setOnClickListener(v->action.run());l.addView(r);gap(l,6);}
    void loadOrbit(){
        if(items.isEmpty())return;final OrbitView target=orbit;ArrayList<PhotoIndex.Item> selected=new ArrayList<>();
        // Interleave categories to visually represent analyzed clusters.
        Map<String,ArrayDeque<PhotoIndex.Item>> groups=new LinkedHashMap<>();for(PhotoIndex.Item p:items)groups.computeIfAbsent(p.category,k->new ArrayDeque<>()).add(p);
        while(selected.size()<48){int before=selected.size();for(ArrayDeque<PhotoIndex.Item> g:groups.values()){if(!g.isEmpty()&&selected.size()<48)selected.add(g.remove());}if(before==selected.size())break;}
        thumbs.submit(()->{ArrayList<Bitmap> b=new ArrayList<>();for(PhotoIndex.Item p:selected)b.add(bitmap(p));runOnUiThread(()->{if(target==orbit&&target.isAttachedToWindow())target.setPhotos(selected,b);});});
    }
    Bitmap bitmap(PhotoIndex.Item p){String key=p.uri+":"+p.modified;Bitmap b=cache.get(key);if(b!=null)return b;try{b=index.thumb(p,220);cache.put(key,b);return b;}catch(Exception e){return null;}}
    void updateStatus(){if(!screen.equals("Orbit")||status==null)return;int n=count(p->p.indexed);if(loading)status.setText("Reading your gallery…");else if(scanning)status.setText((paused?"Paused":"Analyzing locally")+"  ·  "+processed+"/"+items.size()+"  ·  "+failures+" skipped");else status.setText(n+" of "+items.size()+" files indexed"+(failures>0?" · "+failures+" skipped":"")+"  ·  On-device AI");progress.setMax(Math.max(1,items.size()));progress.setProgress(scanning?processed:n);scanBtn.setText(!access()?"Allow photo access":loading?"Loading…":scanning?(paused?"Resume AI scan":"Pause AI scan"):items.isEmpty()?"Read gallery":n==items.size()?"Rescan gallery":"Start AI sorting");}
    void scan(){
        if(scanning||loading)return;scanning=true;paused=false;stop=false;processed=0;failures=0;ArrayList<PhotoIndex.Item> list=new ArrayList<>(items);boolean rescan=count(p->p.indexed)==items.size();updateStatus();
        work.submit(()->{try(PhotoIndex.Engine ai=index.new Engine()){int i=0,errors=0;for(PhotoIndex.Item p:list){if(stop||Thread.currentThread().isInterrupted())break;while(paused&&!stop){Thread.sleep(250);}if(stop)break;
                    try{if(rescan||!p.indexed)ai.analyze(p);}catch(Exception ex){errors++;android.util.Log.w("PhotoOrbit","Media could not be indexed",ex);}
                    final int done=++i,err=errors;runOnUiThread(()->{processed=done;failures=err;updateStatus();if(screen.equals("Orbit")){if(orbit!=null&&p.indexed)orbit.onSorted(p.category,cache.get(p.uri+":"+p.modified));if(done%12==0)loadOrbit();}});
                }PhotoIndex.groupDuplicates(list);
            }catch(Exception e){runOnUiThread(()->{toast("AI scan interrupted");});}finally{runOnUiThread(()->{scanning=false;if(!isFinishing())build();});}});
    }
    void searchBar(LinearLayout parent,Runnable changed){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setHint("Search AI labels, text or filenames");e.setBackground(shape(PANEL,15,BORDER));pad(e,14,12,14,12);e.setText(query);parent.addView(e,new LinearLayout.LayoutParams(-1,dp(52)));e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){query=s.toString();changed.run();}public void afterTextChanged(Editable s){}});}
    boolean matches(PhotoIndex.Item p,String q){if(q.trim().isEmpty())return true;String hay=(p.name+" "+p.category+" "+p.tags+" "+p.ocr+" "+p.custom+" "+p.folder).toLowerCase(Locale.ROOT);for(String word:q.toLowerCase(Locale.ROOT).split("\\s+")){if(word.length()<3||Arrays.asList("the","with","where","photos","photo","of","and","show","me","are","from").contains(word))continue;if(!hay.contains(word))return false;}return true;}
    LinearLayout resultGrid;int page=0;
    void library(){
        heading(body,"Your library");body.addView(txt("Search AI labels, English text and filenames.",13,MUTED,false));gap(body,12);searchBar(body,()->{page=0;renderLibrary();});gap(body,10);
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();Set<String> names=new LinkedHashSet<>();names.add("All");names.addAll(Arrays.asList(PhotoIndex.CATEGORIES));for(PhotoIndex.Item p:items)if(!p.custom.isEmpty())names.add(p.custom);
        for(String cat:names){if(!cat.equals("All")&&count(p->p.category.equals(cat)||p.custom.equals(cat))==0)continue;TextView chip=button(cat,cat.equals(filter),()->{filter=cat;page=0;build();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(0,0,dp(7),0);chips.addView(chip,lp);}hs.addView(chips);body.addView(hs);gap(body,12);
        resultGrid=col();body.addView(resultGrid);renderLibrary();
    }
    void renderLibrary(){if(resultGrid==null)return;resultGrid.removeAllViews();ArrayList<PhotoIndex.Item> results=new ArrayList<>();for(PhotoIndex.Item p:items)if((filter.equals("All")||p.category.equals(filter)||p.custom.equals(filter))&&matches(p,query))results.add(p);resultGrid.addView(txt(results.size()+" media files",13,MUTED,false));gap(resultGrid,8);grid(resultGrid,results,page,()->{page++;renderLibrary();},()->{page--;renderLibrary();});}
    void grid(LinearLayout parent,List<PhotoIndex.Item> all,int page,Runnable next,Runnable prev){
        if(all.isEmpty()){parent.addView(txt(access()?"No matching media. Run AI sorting to generate labels.":"Allow gallery access from the Orbit tab.",15,MUTED,false));return;}
        int start=Math.max(0,Math.min(page*60,((all.size()-1)/60)*60)),end=Math.min(all.size(),start+60);
        for(int i=start;i<end;i+=3){LinearLayout r=row();r.setGravity(Gravity.TOP);for(int j=i;j<i+3;j++){if(j>=end){weighted(r,new View(this),1);continue;}PhotoIndex.Item p=all.get(j);LinearLayout cell=col();ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(0xff26322d,12,0));image.setClipToOutline(true);cell.addView(image,new LinearLayout.LayoutParams(-1,dp(108)));image.setContentDescription(p.name);loadImage(image,p);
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
    void showPrivacy(){new AlertDialog.Builder(this).setTitle("Privacy & on-device AI").setMessage("Photo Orbit uses a bundled MobileNet image classifier, English OCR and Android face detection. No Internet permission is used. Media indexes are stored locally. Face detection counts faces; it does not identify a person. AI labels can be incorrect. Original files are never automatically changed.").setNeutralButton("Clear index",(d,w)->new AlertDialog.Builder(this).setTitle("Clear cached analysis?").setMessage("This removes labels, extracted text and hashes, but not photos or vault copies.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(a,b)->{if(scanning){toast("Finish or close scanning first");return;}work.submit(()->{index.getWritableDatabase().delete("photos",null,null);runOnUiThread(()->refresh());});}).show()).setNegativeButton("Export sorted copies",(d,w)->{if(scanning){toast("Finish scanning first");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);startActivityForResult(i,EXPORT);}).setPositiveButton("OK",null).show();}
    void export(Uri tree){ArrayList<PhotoIndex.Item> data=new ArrayList<>(items);toast("Exporting copies…");work.submit(()->{int ok=0;Map<String,Uri> dirs=new HashMap<>();Uri base=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));for(PhotoIndex.Item p:data){try{String category=p.custom.isEmpty()?p.category:p.custom;Uri dir=dirs.get(category);if(dir==null){dir=DocumentsContract.createDocument(getContentResolver(),base,DocumentsContract.Document.MIME_TYPE_DIR,category.replaceAll("[/\\\\]","_"));if(dir==null)continue;dirs.put(category,dir);}Uri target=DocumentsContract.createDocument(getContentResolver(),dir,p.mime,p.name);if(target==null)continue;try(InputStream in=getContentResolver().openInputStream(p.uri);OutputStream out=getContentResolver().openOutputStream(target)){if(in==null||out==null)continue;byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}ok++;}catch(Exception e){android.util.Log.w("PhotoOrbit","Copy failed",e);}}final int result=ok;runOnUiThread(()->toast("Exported "+result+" of "+data.size()+" copies"));});}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r==TRASH&&result==RESULT_OK){refresh();}else if(r==VAULT_AUTH&&result==RESULT_OK){vaultUnlocked=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);build();}else if(r==EXPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null)export(data.getData());else if(r==RESTORE&&result==RESULT_OK&&data!=null&&restoreFile!=null){File f=restoreFile;Uri uri=data.getData();work.submit(()->{try(DataInputStream in=vault.open(f);OutputStream out=getContentResolver().openOutputStream(uri)){in.readUTF();in.readUTF();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);runOnUiThread(()->toast("Restored copy"));}catch(Exception e){runOnUiThread(()->toast("Restore failed"));}});}}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
