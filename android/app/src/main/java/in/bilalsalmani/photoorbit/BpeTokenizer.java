package in.bilalsalmani.photoorbit;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Native BPE tokenizer for the two pinned model tokenizers, without external calls. */
final class BpeTokenizer {
    final boolean clip;
    final Map<String,Integer> vocab=new HashMap<>();
    final PairTable pairs;
    final String[] bytes=new String[256];
    final Pattern clipPattern=Pattern.compile("'s|'t|'re|'ve|'m|'ll|'d|[\\p{L}]+|[\\p{N}]|[^\\s\\p{L}\\p{N}]+");
    static final class PairTable {
        final long[] keys;final int[] ranks,values;final int mask;
        PairTable(int size){keys=new long[size];ranks=new int[size];values=new int[size];mask=size-1;}
        static long key(int a,int b){return ((((long)a)<<32)|(b&0xffffffffL))+1;}
        int slot(long key){long x=key;x^=x>>>33;x*=0xff51afd7ed558ccdL;x^=x>>>33;int p=(int)x&mask;while(keys[p]!=0&&keys[p]!=key)p=(p+1)&mask;return p;}
        void put(int a,int b,int rank,int v){long k=key(a,b);int p=slot(k);keys[p]=k;ranks[p]=rank;values[p]=v;}
        int rank(int a,int b){long k=key(a,b);int p=slot(k);return keys[p]==k?ranks[p]:Integer.MAX_VALUE;}
        int result(int a,int b){return values[slot(key(a,b))];}
    }
    BpeTokenizer(File f,boolean clip)throws IOException{
        this.clip=clip;pairs=new PairTable(clip?131072:2097152);
        boolean[] used=new boolean[256];for(int b=33;b<=126;b++)used[b]=true;for(int b=161;b<=172;b++)used[b]=true;for(int b=174;b<=255;b++)used[b]=true;
        int offset=0;for(int b=0;b<256;b++)bytes[b]=new String(Character.toChars(used[b]?b:256+offset++));
        try(JsonReader r=new JsonReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
            r.beginObject();while(r.hasNext()){String field=r.nextName();if(!"model".equals(field)){r.skipValue();continue;}
                r.beginObject();while(r.hasNext()){String name=r.nextName();if("vocab".equals(name)){r.beginObject();while(r.hasNext())vocab.put(r.nextName(),r.nextInt());r.endObject();}
                    else if("merges".equals(name)){int rank=0;r.beginArray();while(r.hasNext()){
                        String a,b;if(r.peek()==JsonToken.BEGIN_ARRAY){r.beginArray();a=r.nextString();b=r.nextString();while(r.hasNext())r.skipValue();r.endArray();}
                        else{String pair=r.nextString();int split=pair.indexOf(' ');if(split<0){rank++;continue;}a=pair.substring(0,split);b=pair.substring(split+1);}
                        Integer aa=vocab.get(a),bb=vocab.get(b),v=vocab.get(a+b);if(aa!=null&&bb!=null&&v!=null)pairs.put(aa,bb,rank,v);rank++;
                    }r.endArray();}else r.skipValue();}r.endObject();}
            r.endObject();}
        if(vocab.size()<10000)throw new IOException("Invalid tokenizer vocabulary");
    }
    static final class Encoded {final long[] ids,mask;Encoded(int length){ids=new long[length];mask=new long[length];}}
    void merge(ArrayList<Integer> tokens){
        while(tokens.size()>1){int best=Integer.MAX_VALUE,pos=-1;
            for(int i=0;i+1<tokens.size();i++){int rank=pairs.rank(tokens.get(i),tokens.get(i+1));if(rank<best){best=rank;pos=i;}}
            if(pos<0)break;int a=tokens.get(pos),b=tokens.get(pos+1),v=pairs.result(a,b);
            for(int i=0;i+1<tokens.size();){if(tokens.get(i)==a&&tokens.get(i+1)==b){tokens.set(i,v);tokens.remove(i+1);i++;}else i++;}
        }
    }
    Encoded encode(String text){text=text==null?"":text.trim().toLowerCase(Locale.ROOT);if(text.length()>1000)text=text.substring(0,1000);
        int len=clip?77:64,pad=clip?49407:0,eos=clip?49407:1;ArrayList<Integer> all=new ArrayList<>();if(clip){
            all.add(49406);text=Normalizer.normalize(text,Normalizer.Form.NFC).replaceAll("\\s+"," ");Matcher m=clipPattern.matcher(text);
            while(m.find()&&all.size()<len-1){byte[] token=m.group().getBytes(StandardCharsets.UTF_8);ArrayList<Integer> ids=new ArrayList<>();
                for(int i=0;i<token.length;i++){String s=bytes[token[i]&255]+(i==token.length-1?"</w>":"");ids.add(vocab.getOrDefault(s,49407));}merge(ids);all.addAll(ids);}
        }else{
            String s=text.replace(' ','▁');ArrayList<Integer> ids=new ArrayList<>();
            for(int i=0;i<s.length();){int cp=s.codePointAt(i);i+=Character.charCount(cp);String ch=new String(Character.toChars(cp));Integer id=vocab.get(ch);
                if(id!=null)ids.add(id);else for(byte b:ch.getBytes(StandardCharsets.UTF_8))ids.add(vocab.getOrDefault(String.format(Locale.ROOT,"<0x%02X>",b&255),3));}
            merge(ids);all.addAll(ids);
        }
        Encoded e=new Encoded(len);Arrays.fill(e.ids,pad);int count=Math.min(len-1,all.size());for(int i=0;i<count;i++){e.ids[i]=all.get(i);e.mask[i]=1;}e.ids[count]=eos;e.mask[count]=1;return e;
    }
}
