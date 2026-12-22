package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.StatFs;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.*;

/** Only fixed public model URLs are fetched. Gallery files and search queries never enter networking code. */
final class ModelStore {
    static final String FAST="fast", SMART="smart", ULTRA="ultra";
    static final String ULTRA_BASE="https://huggingface.co/onnx-community/siglip2-base-patch16-224-ONNX/resolve/dedd1e35000301332db9d8d769b3c0f9d5af72ad/";
    static final class Part {
        final String name,url,hash;final long size;
        Part(String name,String path,long size,String hash){this.name=name;this.url=ULTRA_BASE+path;this.size=size;this.hash=hash;}
    }
    static final Part[] PARTS={
        new Part("vision.onnx","onnx/vision_model_uint8.onnx",94553333L,"5f2b401c1a4fc095702a5d45348e17ad46c4f87064085365b43c6e8eaa5c0070"),
        new Part("text.onnx","onnx/text_model_int8.onnx",283438275L,"3a0603d3a00c05a80a6ded4743c16aaac7b1e62cdcc7e418659b96400"),
        new Part("tokenizer.json","tokenizer.json",34363039L,"cb9140fae3ac5122c972d37adf83e1248471a38147ad76f8215c8872c6fd8322")
    };
    static final long TOTAL=412354647L;
    static final long[] SMART_SIZES={40963132L,45016316L,3642073L};
    static final String[] SMART_FILES={"vision.onnx","text.onnx","tokenizer.json"};
    static volatile boolean downloading=false,cancel=false;
    static volatile long downloaded=0;
    static volatile String message="";
    static final ExecutorService downloads=Executors.newSingleThreadExecutor();
    final Context ctx;final File root;final SharedPreferences prefs;
    ModelStore(Context c){ctx=c.getApplicationContext();root=new File(ctx.getNoBackupFilesDir(),"photo_orbit_ai_v1");root.mkdirs();prefs=ctx.getSharedPreferences("photo_ai",0);}
    String active(){String mode=prefs.getString("mode",SMART);return ULTRA.equals(mode)&&!ready()?SMART:mode;}
    void setActive(String mode){if(FAST.equals(mode)||SMART.equals(mode)||ULTRA.equals(mode)&&ready())prefs.edit().putString("mode",mode).apply();}
    static String title(String mode){return FAST.equals(mode)?"Fast AI":ULTRA.equals(mode)?"Ultra AI":"Smart AI";}
    File dir(String mode){File d=new File(root,mode);d.mkdirs();return d;}
    File file(String mode,String name)throws IOException{
        File dir=dir(mode);File f=new File(dir,name);if(ULTRA.equals(mode)){if(!ready()||!f.isFile())throw new IOException("Ultra download required");return f;}
        int index=-1;for(int i=0;i<SMART_FILES.length;i++)if(SMART_FILES[i].equals(name))index=i;if(index<0)throw new IOException("Unknown model asset");
        if(f.isFile()&&f.length()==SMART_SIZES[index])return f;
        File tmp=new File(dir,name+".tmp");try(InputStream in=ctx.getAssets().open("ai/smart/"+name);FileOutputStream out=new FileOutputStream(tmp)){
            byte[] data=new byte[65536];int n;while((n=in.read(data))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();out.write(data,0,n);}out.getFD().sync();}
        if(tmp.length()!=SMART_SIZES[index]){tmp.delete();throw new IOException("Bundled model size mismatch");}if(!tmp.renameTo(f)){tmp.delete();throw new IOException("Could not initialize model");}return f;
    }
    boolean ready(){File d=dir(ULTRA);if(!new File(d,"verified-v1").isFile())return false;for(Part p:PARTS)if(new File(d,p.name).length()!=p.size)return false;return true;}
    static String hex(byte[] data){StringBuilder b=new StringBuilder(data.length*2);for(byte x:data)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}
    static boolean verify(File f,Part p)throws Exception{if(!f.isFile()||f.length()!=p.size)return false;MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(cancel)throw new InterruptedIOException();digest.update(buf,0,n);}}return p.hash.equals(hex(digest.digest()));}
    synchronized void start(){
        if(downloading||ready())return;downloading=true;cancel=false;downloaded=0;message="Connecting to model host…";
        downloads.submit(()->{File d=dir(ULTRA);File marker=new File(d,"verified-v1");marker.delete();try{
            long needed=0;for(Part part:PARTS){File old=new File(d,part.name);if(old.length()!=part.size)needed+=part.size;}
            if(new StatFs(d.getAbsolutePath()).getAvailableBytes()<needed+64L*1024*1024)throw new IOException("Not enough free storage");
            long completed=0;
            for(Part part:PARTS){if(cancel)throw new InterruptedIOException();File dest=new File(d,part.name);
                message="Verifying "+part.name;
                if(verify(dest,part)){completed+=part.size;downloaded=completed;continue;}
                dest.delete();File tmp=new File(d,part.name+".part");tmp.delete();
                HttpURLConnection conn=(HttpURLConnection)new URL(part.url).openConnection();conn.setConnectTimeout(20000);conn.setReadTimeout(25000);conn.setInstanceFollowRedirects(true);conn.setRequestProperty("Accept-Encoding","identity");
                MessageDigest hash=MessageDigest.getInstance("SHA-256");long bytes=0;message="Downloading "+part.name;
                try{if(conn.getResponseCode()!=200||!"https".equalsIgnoreCase(conn.getURL().getProtocol()))throw new IOException("Model server refused download");
                    try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(cancel)throw new InterruptedIOException();bytes+=n;if(bytes>part.size)throw new IOException("Unexpected download size");hash.update(buf,0,n);out.write(buf,0,n);downloaded=completed+bytes;}out.getFD().sync();}
                    if(bytes!=part.size||!part.hash.equals(hex(hash.digest())))throw new IOException("Model checksum failed");if(!tmp.renameTo(dest))throw new IOException("Could not save model file");completed+=bytes;downloaded=completed;
                }finally{conn.disconnect();tmp.delete();}
            }
            if(cancel)throw new InterruptedIOException();try(FileOutputStream out=new FileOutputStream(marker)){out.write(1);out.getFD().sync();}message="Ultra model ready. Select it to re-index.";
        }catch(InterruptedIOException e){message=cancel?"Download canceled; completed files kept.":"Download timed out. Retry to finish.";marker.delete();}
        catch(Exception e){message="Download failed. "+(e instanceof IOException?e.getMessage():"Please retry.");marker.delete();}
        finally{downloading=false;cancel=false;}});
    }
    void cancel(){cancel=true;}
    void remove(){if(downloading)return;File d=dir(ULTRA);File[] fs=d.listFiles();if(fs!=null)for(File f:fs)if(f.isFile())f.delete();if(ULTRA.equals(prefs.getString("mode",SMART)))setActive(SMART);downloaded=0;message="Ultra model removed.";}
}
