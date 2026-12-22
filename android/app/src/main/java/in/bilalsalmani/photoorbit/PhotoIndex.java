package in.bilalsalmani.photoorbit;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Size;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;
import java.nio.*;
import android.media.FaceDetector;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class PhotoIndex extends SQLiteOpenHelper {
    static final String[] CATEGORIES={"People","Food & drinks","Pets & animals","Travel & nature","City & vehicles","Documents","Screenshots","Home & objects","Videos","Unsorted"};
    final Context ctx;
    PhotoIndex(Context c){super(c,"photo_index_v1.db",null,2);ctx=c.getApplicationContext();}
    static final class Item {
        Uri uri; String name="",mime="",folder="",category="Unsorted",tags="",ocr="",sha="",custom="";
        String engine="";byte[] embedding;long size,modified,hash; double blur; int width,height,faces,color; boolean indexed,similar,duplicate,keep;
        boolean video(){return mime.startsWith("video/");}
        boolean screenshot(){return (name+" "+folder).toLowerCase(Locale.ROOT).contains("screenshot");}
    }
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE photos(uri TEXT PRIMARY KEY, modified INTEGER, category TEXT, tags TEXT, ocr TEXT, sha TEXT, hash INTEGER, blur REAL, faces INTEGER, color INTEGER, custom TEXT, engine TEXT NOT NULL DEFAULT 'fast', embedding BLOB)");}
    public void onUpgrade(SQLiteDatabase db,int a,int b){if(a<2){db.execSQL("ALTER TABLE photos ADD COLUMN engine TEXT NOT NULL DEFAULT 'fast'");db.execSQL("ALTER TABLE photos ADD COLUMN embedding BLOB");}}
    List<Item> load() {
        ArrayList<Item> items=new ArrayList<>();
        loadCollection(items,MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/");
        loadCollection(items,MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"video/");
        items.sort((a,b)->Long.compare(b.modified,a.modified));
        try(Cursor c=getReadableDatabase().query("photos",null,null,null,null,null,null)){
            Map<String,Item> map=new HashMap<>();for(Item p:items)map.put(p.uri.toString(),p);
            while(c.moveToNext()){Item p=map.get(c.getString(0));if(p==null||p.modified!=c.getLong(1))continue;
                p.category=c.getString(2);p.tags=c.getString(3);p.ocr=c.getString(4);p.sha=c.getString(5);p.hash=c.getLong(6);p.blur=c.getDouble(7);p.faces=c.getInt(8);p.color=c.getInt(9);p.custom=c.getString(10);p.engine=c.getString(11);p.embedding=c.isNull(12)?null:c.getBlob(12);p.indexed=true;}
        }
        groupDuplicates(items);return items;
    }
    void loadCollection(List<Item> out, Uri base,String defaultMime){
        String folder=Build.VERSION.SDK_INT>=29?MediaStore.MediaColumns.RELATIVE_PATH:MediaStore.MediaColumns.DATA;
        String[] fields={"_id","_display_name","mime_type","_size","date_modified","width","height",folder};
        try(Cursor c=ctx.getContentResolver().query(base,fields,null,null,"date_modified DESC")){
            if(c==null)return;while(c.moveToNext()){
                Item p=new Item();p.uri=ContentUris.withAppendedId(base,c.getLong(0));p.name=c.getString(1)==null?"Photo":c.getString(1);p.mime=c.getString(2)==null?defaultMime:c.getString(2);p.size=c.getLong(3);p.modified=c.getLong(4);p.width=c.getInt(5);p.height=c.getInt(6);p.folder=c.getString(7)==null?"":c.getString(7);if(p.video())p.category="Videos";else if(p.screenshot())p.category="Screenshots";out.add(p);
            }
        }catch(SecurityException ignored){}
    }
    Bitmap thumb(Item p,int size)throws IOException{
        if(Build.VERSION.SDK_INT>=29)return ctx.getContentResolver().loadThumbnail(p.uri,new Size(size,size),null);
        if(p.video()){
            MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(ctx,p.uri);Bitmap b=m.getFrameAtTime();if(b==null)throw new IOException("Video thumbnail unavailable");return scaled(b,size);}finally{m.release();}
        }
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=ctx.getContentResolver().openInputStream(p.uri)){BitmapFactory.decodeStream(in,null,o);}
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>size*2)o.inSampleSize*=2;
        try(InputStream in=ctx.getContentResolver().openInputStream(p.uri)){Bitmap b=BitmapFactory.decodeStream(in,null,o);if(b==null)throw new IOException("Unreadable image");return scaled(b,size);}
    }
    static Bitmap scaled(Bitmap b,int max){float s=Math.min(1f,max/(float)Math.max(b.getWidth(),b.getHeight()));return Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*s)),Math.max(1,Math.round(b.getHeight()*s)),true);}
    void save(Item p){ContentValues v=new ContentValues();v.put("uri",p.uri.toString());v.put("modified",p.modified);v.put("category",p.category);v.put("tags",p.tags);v.put("ocr",p.ocr);v.put("sha",p.sha);v.put("hash",p.hash);v.put("blur",p.blur);v.put("faces",p.faces);v.put("color",p.color);v.put("custom",p.custom);v.put("engine",p.engine);if(p.embedding!=null)v.put("embedding",p.embedding);else v.putNull("embedding");getWritableDatabase().insertWithOnConflict("photos",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
    String digest(Item p)throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];
        try(InputStream in=ctx.getContentResolver().openInputStream(p.uri)){if(in==null)throw new IOException();int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedException();d.update(b,0,n);}}
        StringBuilder sb=new StringBuilder(64);for(byte x:d.digest())sb.append(String.format(Locale.ROOT,"%02x",x&255));return sb.toString();
    }
    static int gray(int c){return (Color.red(c)*299+Color.green(c)*587+Color.blue(c)*114)/1000;}
    static long dhash(Bitmap src){Bitmap b=Bitmap.createScaledBitmap(src,9,8,true);long h=0;for(int y=0;y<8;y++)for(int x=0;x<8;x++){h<<=1;if(gray(b.getPixel(x,y))>gray(b.getPixel(x+1,y)))h|=1;}return h;}
    static int meanColor(Bitmap src){Bitmap b=Bitmap.createScaledBitmap(src,1,1,true);return b.getPixel(0,0);}
    static double sharpness(Bitmap src){Bitmap b=Bitmap.createScaledBitmap(src,96,96,true);double sum=0,squares=0;int n=0;for(int y=1;y<95;y++)for(int x=1;x<95;x++){int l=4*gray(b.getPixel(x,y))-gray(b.getPixel(x-1,y))-gray(b.getPixel(x+1,y))-gray(b.getPixel(x,y-1))-gray(b.getPixel(x,y+1));sum+=l;squares+=l*l;n++;}return squares/n-(sum/n)*(sum/n);}
    static boolean colorClose(int a,int b){return Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))+Math.abs(Color.blue(a)-Color.blue(b))<45;}
    static boolean in(String text,String... terms){for(String t:terms)if(text.contains(t))return true;return false;}
    static String category(Item p){
        String t=p.tags.toLowerCase(Locale.ROOT);
        if(p.video())return "Videos";
        if(p.screenshot())return "Screenshots";
        if(p.faces>0||in(t,"person","selfie","portrait","face","human","people","group"))return "People";
        if(in(t,"food","dish","meal","drink","fruit","vegetable","dessert","cake","pizza","coffee","cuisine","restaurant","burger","bagel","bread","ice cream","pretzel","sandwich","banana","orange","pineapple","apple","strawberry","hotdog","pasta","burrito"))return "Food & drinks";
        if(in(t,"dog","cat","pet","animal","bird","wildlife","mammal","fish","reptile","insect","horse","terrier","retriever","shepherd","hound","poodle","spaniel","tabby","kitten","labrador","tiger","lion","monkey","parrot","finch","chihuahua","husky"))return "Pets & animals";
        if(in(t,"document","receipt","paper","handwriting","book","notebook")||p.ocr.length()>90)return "Documents";
        if(in(t,"mountain","beach","nature","landscape","forest","waterfall","sunset","sky","ocean","sea","tree","flower","lake","travel"))return "Travel & nature";
        if(in(t,"car","vehicle","truck","building","street","city","road","architecture","motorcycle","bicycle","transport"))return "City & vehicles";
        if(!t.trim().isEmpty())return "Home & objects";return "Unsorted";
    }
    static void groupDuplicates(List<Item> items){
        for(Item p:items){p.duplicate=false;p.similar=false;p.keep=false;}
        Map<String,List<Item>> exact=new HashMap<>();
        for(Item p:items)if(p.indexed&&!p.sha.isEmpty())exact.computeIfAbsent(p.sha,k->new ArrayList<>()).add(p);
        for(List<Item> group:exact.values())if(group.size()>1){group.sort((a,b)->Long.compare(b.size,a.size));group.get(0).keep=true;for(int i=1;i<group.size();i++)group.get(i).duplicate=true;}
        // Banding limits candidate comparisons; similar results are only suggestions.
        Map<String,ArrayList<Item>> buckets=new HashMap<>();
        for(Item p:items){
            if(!p.indexed||p.video()||p.screenshot()||p.duplicate||p.hash==0||p.hash==-1)continue;
            boolean matched=false;Set<Item> seen=new HashSet<>();
            for(int band=0;band<8;band++){String key=band+":"+((p.hash>>>(8*band))&255);ArrayList<Item> candidates=buckets.computeIfAbsent(key,k->new ArrayList<>());
                for(Item q:candidates){if(!seen.add(q))continue;
                    if(Long.bitCount(p.hash^q.hash)>4||!colorClose(p.color,q.color)||p.width<=0||p.height<=0||q.width<=0||q.height<=0||Math.abs((double)p.width/p.height-(double)q.width/q.height)>.12)continue;
                    matched=true;if(!q.duplicate){if(p.size>q.size&&!q.keep){q.similar=true;p.keep=true;}else{p.similar=true;q.keep=true;}}break;
                }if(candidates.size()<160)candidates.add(p);
            }
        }
    }
    final class Engine implements AutoCloseable {
        Interpreter interpreter;SemanticEngine semantic;final String mode;
        TessBaseAPI ocrEngine;
        final ArrayList<String> labels=new ArrayList<>();
        Engine(String selected) throws Exception{
            mode=selected;if(!ModelStore.FAST.equals(mode)){semantic=new SemanticEngine(new ModelStore(ctx),mode);try{semantic.prepareVision();}catch(Exception|LinkageError e){semantic.close();throw e;}}
            if(ModelStore.FAST.equals(mode))try(InputStream in=ctx.getAssets().open("mobilenet_v1_1.0_224_quant.tflite")){
                ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)output.write(b,0,n);
                byte[] model=output.toByteArray();ByteBuffer bb=ByteBuffer.allocateDirect(model.length).order(ByteOrder.nativeOrder());bb.put(model);bb.rewind();interpreter=new Interpreter(bb,new Interpreter.Options().setNumThreads(2));
            }
            try{
                File dataDir=new File(ctx.getFilesDir(),"tesseract"),tessdata=new File(dataDir,"tessdata");
                tessdata.mkdirs();File language=new File(tessdata,"eng.traineddata");
                if(!language.exists()){File tmp=new File(tessdata,"eng.tmp");try(InputStream in=ctx.getAssets().open("eng.traineddata");OutputStream out=new FileOutputStream(tmp)){byte[] data=new byte[65536];int n;while((n=in.read(data))!=-1)out.write(data,0,n);}if(!tmp.renameTo(language))throw new IOException("OCR data copy failed");}
                ocrEngine=new TessBaseAPI();if(!ocrEngine.init(dataDir.getAbsolutePath(),"eng",TessBaseAPI.OEM_LSTM_ONLY)){ocrEngine.recycle();ocrEngine=null;}else ocrEngine.setPageSegMode(11);
            }catch(Exception|LinkageError e){android.util.Log.w("PhotoOrbit","OCR unavailable",e);ocrEngine=null;}
            if(ModelStore.FAST.equals(mode))try(BufferedReader reader=new BufferedReader(new InputStreamReader(ctx.getAssets().open("labels_mobilenet_quant_v1_224.txt")))){String line;while((line=reader.readLine())!=null)labels.add(line);}
        }
        void analyze(Item p)throws Exception {
            Bitmap raw=thumb(p,640);Bitmap b=raw.getConfig()==Bitmap.Config.HARDWARE?raw.copy(Bitmap.Config.ARGB_8888,false):raw;
            if(b==null)throw new IOException("Could not decode photo");
            try {
                String tags;String semanticCategory=null;byte[] embedding=null;
                if(semantic!=null){SemanticEngine.Match match=semantic.classify(b);tags=match.tags;semanticCategory=match.category;embedding=match.embedding;}
                else{
                    Bitmap sample=Bitmap.createScaledBitmap(b,224,224,true);
                    ByteBuffer input=ByteBuffer.allocateDirect(224*224*3).order(ByteOrder.nativeOrder());int[] px=new int[224*224];sample.getPixels(px,0,224,0,0,224,224);if(sample!=b)sample.recycle();
                    for(int color:px){input.put((byte)Color.red(color));input.put((byte)Color.green(color));input.put((byte)Color.blue(color));}input.rewind();
                    int classes=interpreter.getOutputTensor(0).shape()[1];byte[][] result=new byte[1][classes];interpreter.run(input,result);
                    Integer[] order=new Integer[classes];for(int i=0;i<classes;i++)order[i]=i;Arrays.sort(order,(x,y)->Integer.compare(result[0][y]&255,result[0][x]&255));
                    StringBuilder found=new StringBuilder();int used=0;for(int i:order){int score=result[0][i]&255;if(i==0||i>=labels.size()||score<20)continue;if(found.length()>0)found.append(", ");found.append(labels.get(i));if(++used>=5)break;}tags=found.toString();
                }
                // Reuse metadata and OCR/digests already computed for unchanged originals.
                if(!p.indexed&&!p.video()){
                    Bitmap scaled=Bitmap.createScaledBitmap(b,320,320,true),fb=scaled.copy(Bitmap.Config.RGB_565,false);
                    try{FaceDetector.Face[] faces=new FaceDetector.Face[8];p.faces=new FaceDetector(320,320,8).findFaces(fb,faces);}catch(RuntimeException ignored){p.faces=0;}finally{if(fb!=null&&fb!=scaled)fb.recycle();if(scaled!=b)scaled.recycle();}
                    p.hash=dhash(b);p.blur=sharpness(b);p.color=meanColor(b);
                    if(ocrEngine!=null)try{Bitmap ocrBitmap=indexOcrBitmap(p,b);try{ocrEngine.setImage(ocrBitmap);String extracted=ocrEngine.getUTF8Text();if(extracted!=null&&ocrEngine.meanConfidence()>=35)p.ocr=extracted.trim().substring(0,Math.min(4000,extracted.trim().length()));ocrEngine.clear();}finally{if(ocrBitmap!=b)ocrBitmap.recycle();}}catch(Exception e){android.util.Log.w("PhotoOrbit","OCR skipped",e);}
                }
                if(p.sha.isEmpty())p.sha=digest(p);
                p.tags=tags;p.embedding=embedding;p.engine=mode;
                p.category=p.video()?"Videos":p.screenshot()?"Screenshots":semanticCategory==null?category(p):semanticCategory;
                p.indexed=true;save(p);
            }finally{if(b!=raw)b.recycle();raw.recycle();}
        }
        Bitmap indexOcrBitmap(Item p,Bitmap fallback){try{return thumb(p,1050).copy(Bitmap.Config.ARGB_8888,false);}catch(Exception e){return fallback.copy(Bitmap.Config.ARGB_8888,false);}}
        public void close(){if(interpreter!=null)interpreter.close();if(semantic!=null)semantic.close();if(ocrEngine!=null)ocrEngine.recycle();}
    }
}
