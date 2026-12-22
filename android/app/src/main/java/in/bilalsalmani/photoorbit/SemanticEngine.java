package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** ONNX image/text inference with precomputed category prompt embeddings to keep scanning lightweight. */
final class SemanticEngine implements AutoCloseable {
    final ModelStore store;final String mode;final boolean smart;
    final OrtEnvironment env=OrtEnvironment.getEnvironment();
    OrtSession vision,text;
    BpeTokenizer tokenizer;
    final ArrayList<String> categories=new ArrayList<>(),prompts=new ArrayList<>();
    float[][] prototypes;
    SemanticEngine(ModelStore store,String mode){this.store=store;this.mode=mode;this.smart=ModelStore.SMART.equals(mode);}
    OrtSession open(String file)throws Exception{File model=store.file(mode,file);try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
        opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
        opts.setCPUArenaAllocator(false);return env.createSession(model.getAbsolutePath(),opts);}}
    void prepareVision()throws Exception{
        if(vision!=null)return;vision=open("vision.onnx");
        try(BufferedReader r=new BufferedReader(new InputStreamReader(store.ctx.getAssets().open("ai/prompts.tsv"),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null){String[] a=line.split("\t",2);if(a.length==2){categories.add(a[0]);prompts.add(a[1]);}}}
        try(DataInputStream in=new DataInputStream(store.ctx.getAssets().open("ai/"+mode+"/prototypes.bin"))){int rows=in.readInt(),dims=in.readInt();if(rows!=categories.size()||dims!=(smart?512:768))throw new IOException("Wrong model prototypes");prototypes=new float[rows][dims];for(int i=0;i<rows;i++)for(int j=0;j<dims;j++)prototypes[i][j]=in.readFloat();}
    }
    static void normalize(float[] x){double n=0;for(float f:x)n+=f*f;if(!Double.isFinite(n)||n<=0)throw new IllegalStateException("Invalid embedding");float inv=(float)(1/Math.sqrt(n));for(int i=0;i<x.length;i++)x[i]*=inv;}
    static float similarity(float[] a,float[] b){if(a.length!=b.length)return -1;float s=0;for(int i=0;i<a.length;i++)s+=a[i]*b[i];return s;}
    static float similarity(float[] a,byte[] b){if(b==null||a.length!=b.length)return -1;double s=0,n=0;for(int i=0;i<b.length;i++){s+=a[i]*b[i];n+=(double)b[i]*b[i];}return n<=0?-1:(float)(s/Math.sqrt(n));}
    // Per-vector symmetric quantization gives approximately 1 byte per embedding dimension.
    static byte[] encode(float[] x){float max=0;for(float f:x)max=Math.max(max,Math.abs(f));byte[] b=new byte[x.length];if(max>0)for(int i=0;i<x.length;i++)b[i]=(byte)Math.max(-127,Math.min(127,Math.round(x[i]*127/max)));return b;}
    float[] image(Bitmap src)throws Exception{
        prepareVision();Bitmap input=src;boolean cropOwned=false;
        if(smart){int w=src.getWidth(),h=src.getHeight(),side=Math.min(w,h);input=Bitmap.createBitmap(src,(w-side)/2,(h-side)/2,side,side);cropOwned=input!=src;}
        Bitmap resized=Bitmap.createScaledBitmap(input,224,224,true);Bitmap cpu=resized.getConfig()==Bitmap.Config.HARDWARE?resized.copy(Bitmap.Config.ARGB_8888,false):resized;
        int[] pixels=new int[224*224];cpu.getPixels(pixels,0,224,0,0,224,224);
        if(cpu!=resized)cpu.recycle();if(resized!=input)resized.recycle();if(cropOwned)input.recycle();
        int n=pixels.length;float[] data=new float[n*3];float[] mean=smart?new float[]{.48145466f,.4578275f,.40821073f}:new float[]{.5f,.5f,.5f};float[] sd=smart?new float[]{.26862954f,.26130258f,.27577711f}:new float[]{.5f,.5f,.5f};
        for(int i=0;i<n;i++){int c=pixels[i];data[i]=(Color.red(c)/255f-mean[0])/sd[0];data[n+i]=(Color.green(c)/255f-mean[1])/sd[1];data[2*n+i]=(Color.blue(c)/255f-mean[2])/sd[2];}
        String output=smart?"image_embeds":"pooler_output";try(OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),new long[]{1,3,224,224});OrtSession.Result result=vision.run(Collections.singletonMap("pixel_values",tensor),Collections.singleton(output))){
            float[] vector=((float[][])result.get(output).get().getValue())[0].clone();normalize(vector);return vector;}
    }
    static final class Match {String category,tags;float score;byte[] embedding;}
    Match classify(Bitmap b)throws Exception{
        float[] v=image(b);Integer[] order=new Integer[prototypes.length];float[] scores=new float[prototypes.length];for(int i=0;i<scores.length;i++){order[i]=i;scores[i]=similarity(v,prototypes[i]);}
        Arrays.sort(order,(a,c)->Float.compare(scores[c],scores[a]));Match result=new Match();result.category=categories.get(order[0]);result.score=scores[order[0]];result.embedding=encode(v);
        StringBuilder tags=new StringBuilder();for(int i=0;i<Math.min(3,order.length);i++){if(i>0)tags.append(", ");tags.append(prompts.get(order[i]).replaceFirst("^a (photo of |scan or photo of |candid photograph of |travel photograph of |screenshot of )",""));}result.tags=tags.toString();return result;
    }
    float[] query(String q)throws Exception{
        if(text==null)text=open("text.onnx");if(tokenizer==null)tokenizer=new BpeTokenizer(store.file(mode,"tokenizer.json"),smart);
        BpeTokenizer.Encoded input=tokenizer.encode(q);String output=smart?"text_embeds":"pooler_output";
        try(OnnxTensor ids=OnnxTensor.createTensor(env,LongBuffer.wrap(input.ids),new long[]{1,input.ids.length});OnnxTensor mask=OnnxTensor.createTensor(env,LongBuffer.wrap(input.mask),new long[]{1,input.mask.length})){
            Map<String,OnnxTensor> map=new HashMap<>();map.put("input_ids",ids);if(text.getInputNames().contains("attention_mask"))map.put("attention_mask",mask);
            try(OrtSession.Result result=text.run(map,Collections.singleton(output))){float[] vector=((float[][])result.get(output).get().getValue())[0].clone();normalize(vector);return vector;}
        }
    }
    public void close(){if(vision!=null)try{vision.close();}catch(Exception ignored){}if(text!=null)try{text.close();}catch(Exception ignored){}}
}
