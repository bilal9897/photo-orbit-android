package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

/** Local photo mosaic. All thumbnails and categories come from MediaStore and the local index. */
final class OrbitView extends View {
    static final int MAX_TILES=168;
    static final int[] COLORS={0xffd88871,0xffd6a36a,0xff9eaf8d,0xff87a8a1,0xffa1a5bc,0xffd6b782,0xffb7a1bf,0xffbcab96,0xff8fabc4,0xffb7afa1};
    static final String[] LABELS={"People","Food","Animals","Nature","City","Documents","Screenshots","Objects","Videos","Other"};
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final ArrayList<Tile> tiles=new ArrayList<>();
    final ArrayList<Node> nodes=new ArrayList<>();
    final ArrayList<Flight> flights=new ArrayList<>();
    final Bin[] bins=new Bin[PhotoIndex.CATEGORIES.length];
    final Set<String> indexed=new HashSet<>();
    float rotation=.45f,tilt=.13f,zoom=1,lastX,lastY,downX,downY,lastDistance;
    float cx,cy,r,density; boolean dragging,moving,scanning,complete,hasData; long lastFrame;
    interface Tap{void open(PhotoIndex.Item item);} Tap tap;
    interface AlbumTap{void open(String category);} AlbumTap albumTap;
    static final class Tile {PhotoIndex.Item item; Bitmap bitmap; Tile(PhotoIndex.Item i,Bitmap b){item=i;bitmap=b;}}
    static final class Node{Tile tile;float x,y,z,s;int index;}
    static final class Bin{int count;final ArrayList<Bitmap> previews=new ArrayList<>();final RectF rect=new RectF();}
    static final class Flight {Bitmap bitmap;int bin;float x,y,size;long time;Flight(Bitmap b,int k,float x,float y,float s){bitmap=b;bin=k;this.x=x;this.y=y;size=s;time=SystemClock.uptimeMillis();}}
    OrbitView(Context c){
        super(c); density=getResources().getDisplayMetrics().density;setClickable(true);
        for(int i=0;i<bins.length;i++)bins[i]=new Bin();
        setContentDescription("Photo globe and smart albums. Drag the globe to rotate, pinch to zoom, tap a photo or folder.");
    }
    float dp(float n){return n*density;}
    int category(String cat){for(int i=0;i<PhotoIndex.CATEGORIES.length;i++)if(PhotoIndex.CATEGORIES[i].equals(cat))return i;return bins.length-1;}
    void setData(List<PhotoIndex.Item> photos,List<Bitmap> images, int[] counts,List<List<Bitmap>> previews,Set<String> known,boolean allIndexed){
        // A late thumbnail load must not overwrite active animation and live folder counts.
        if(scanning)return;
        tiles.clear();for(int i=0;i<photos.size();i++)if(images.get(i)!=null)tiles.add(new Tile(photos.get(i),images.get(i)));
        hasData=!photos.isEmpty();complete=allIndexed;indexed.clear();indexed.addAll(known);
        for(int i=0;i<bins.length;i++){bins[i].count=counts[i];bins[i].previews.clear();bins[i].previews.addAll(previews.get(i));}
        invalidate();
    }
    void begin(boolean rescan){
        scanning=true;complete=false;hasData=true;flights.clear();
        if(rescan){indexed.clear();for(Bin bin:bins){bin.count=0;bin.previews.clear();}}
        invalidate();
    }
    void finish(){scanning=false;complete=true;invalidate();}
    void onSorted(PhotoIndex.Item item,Bitmap bitmap){
        if(!scanning)return;int k=category(item.category);String key=item.uri.toString();
        if(indexed.add(key))bins[k].count++;
        if(bitmap!=null){ArrayList<Bitmap> list=bins[k].previews;list.add(0,bitmap);while(list.size()>3)list.remove(list.size()-1);}
        float x=cx,y=cy,s=dp(24);
        for(Node node:nodes)if(node.tile!=null&&node.tile.item!=null&&node.tile.item.uri.equals(item.uri)){x=node.x;y=node.y;s=node.s;break;}
        if(bitmap!=null&&flights.size()<28)flights.add(new Flight(bitmap,k,x,y,Math.max(s,dp(19))));
        for(int i=tiles.size()-1;i>=0;i--)if(tiles.get(i).item.uri.equals(item.uri)){tiles.remove(i);break;}
        invalidate();
    }
    // Refill the representative surface from upcoming media during scans of very large galleries.
    void enqueue(PhotoIndex.Item item,Bitmap b){if(!scanning||b==null||tiles.size()>=MAX_TILES)return;for(Tile t:tiles)if(t.item.uri.equals(item.uri))return;tiles.add(new Tile(item,b));}
    void box(Canvas c,RectF rect,float radius,int color){p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawRoundRect(rect,radius,radius,p);}
    void border(Canvas c,RectF rect,float radius,int color,float width){p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawRoundRect(rect,radius,radius,p);p.setStyle(Paint.Style.FILL);}
    void text(Canvas c,String s,float x,float y,float size,int color,boolean bold,Paint.Align align){
        p.setColor(color);p.setTextSize(dp(size));p.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));p.setTextAlign(align);c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);
    }
    void picture(Canvas c,Bitmap image,RectF rect,float radius,int alpha,int placeholder){
        box(c,rect,radius,placeholder);if(image==null)return;
        int iw=image.getWidth(),ih=image.getHeight();if(iw<=0||ih<=0||image.isRecycled())return;
        int side=Math.min(iw,ih);Rect src=new Rect((iw-side)/2,(ih-side)/2,(iw+side)/2,(ih+side)/2);
        Path clip=new Path();clip.addRoundRect(rect,radius,radius,Path.Direction.CW);c.save();c.clipPath(clip);p.setColor(Color.WHITE);p.setAlpha(alpha);c.drawBitmap(image,src,rect,p);p.setAlpha(255);c.restore();
    }
    void layoutBins(float w,float h){
        float m=dp(3),g=dp(5);boolean wide=w>dp(570);
        cx=w/2;cy=h/2;
        if(wide){float bw=Math.min(dp(170),(w-dp(300))/2),bh=(h-dp(24))/5;
            for(int i=0;i<bins.length;i++){int col=i/5,row=i%5;float left=col==0?m:w-bw-m;float top=dp(4)+row*bh;bins[i].rect.set(left,top,left+bw,top+bh-g);}
            r=Math.min((w-2*bw-dp(28))/2,(h-dp(28))/2)*zoom;
        }else{
            float bw=(w-m*2-g*3)/4;float bh=dp(61);
            for(int i=0;i<8;i++){int col=i%4,row=i/4;float left=m+col*(bw+g),top=row==0?dp(3):h-bh-dp(3);bins[i].rect.set(left,top,left+bw,top+bh);}
            float side=Math.min(dp(57),w*.17f);
            bins[8].rect.set(m,cy-dp(33),m+side,cy+dp(33));bins[9].rect.set(w-side-m,cy-dp(33),w-m,cy+dp(33));
            r=Math.min((w-side*2-dp(20))/2,(h-bh*2-dp(22))/2)*zoom;
        }
        r=Math.max(dp(34),r);
    }
    void renderBin(Canvas c,int k){
        Bin bin=bins[k];RectF b=bin.rect;float rr=dp(10);
        box(c,b,rr,0xfffcfaf7);border(c,b,rr,0xffe8dfd5,dp(.8f));
        float x=b.left+dp(6),y=b.top+dp(13);
        p.setColor(COLORS[k]);c.drawCircle(x+dp(2.5f),y-dp(3),dp(2.5f),p);
        float fs=b.width()<dp(65)?8.5f:9.5f;
        String label=LABELS[k];p.setTextSize(dp(fs));p.setTypeface(Typeface.create("sans-serif-medium",0));
        float allowed=b.width()-dp(18);while(label.length()>1&&p.measureText(label)>allowed)label=label.substring(0,label.length()-1);
        if(!label.equals(LABELS[k])){if(k==6)label="Shots";else label=label+"…";}
        text(c,label,x+dp(8),y,fs,0xff61574d,true,Paint.Align.LEFT);
        float sz=Math.min(dp(19),(b.width()-dp(13))/3),ty=y+dp(7);
        for(int i=0;i<3;i++){float tx=x+i*(sz+dp(1));if(tx+sz>b.right-dp(3))break;
            picture(c,i<bin.previews.size()?bin.previews.get(i):null,new RectF(tx,ty,tx+sz,ty+sz),dp(3),255,0xffeee8e0);}
        text(c,Integer.toString(bin.count),x,b.bottom-dp(6),10,0xff54493e,true,Paint.Align.LEFT);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight();if(w<2||h<2)return;layoutBins(w,h);
        long now=SystemClock.uptimeMillis();if(lastFrame>0&&!dragging)rotation+=Math.min(60,now-lastFrame)*.00015f;lastFrame=now;
        for(int i=0;i<bins.length;i++)renderBin(c,i);
        int count=tiles.size();boolean placeholder=count==0&&!hasData&&!complete&&!scanning;
        int n=placeholder?150:count;nodes.clear();
        if(n>0){
            double golden=Math.PI*(3-Math.sqrt(5));float effectiveR=r;
            if(n<28&&!placeholder)effectiveR=r*(.44f+.56f*(float)Math.sqrt(n/28f));
            float tileSize=Math.min(dp(42),Math.max(dp(14),effectiveR*3.25f/(float)Math.sqrt(Math.max(n,8))));
            for(int i=0;i<n;i++){
                double y0=1-2*(i+.5)/n,rad=Math.sqrt(1-y0*y0),a=i*golden+rotation;
                double xx=Math.cos(a)*rad,zz=Math.sin(a)*rad,yy=y0*Math.cos(tilt)-zz*Math.sin(tilt),z=y0*Math.sin(tilt)+zz*Math.cos(tilt);
                float perspective=1f/(1f-.15f*(float)z);
                Node node=new Node();node.index=i;node.tile=placeholder?null:tiles.get(i);node.x=cx+(float)xx*effectiveR*perspective;node.y=cy+(float)yy*effectiveR*perspective;node.z=(float)z;node.s=tileSize*(.77f+.29f*(node.z+1));nodes.add(node);
            }
            nodes.sort(Comparator.comparingDouble(a->a.z));
            for(Node v:nodes){
                float s=v.s;RectF rect=new RectF(v.x-s/2,v.y-s/2,v.x+s/2,v.y+s/2);
                int bg=placeholder?new int[]{0xffe2d6c9,0xffcbd4ca,0xffd8bfae,0xffd1c5dc,0xffd7d9cd,0xffc0cfcd}[v.index%6]:0xffe9e0d6;
                picture(c,v.tile==null?null:v.tile.bitmap,rect,dp(3),v.z<0?155:255,bg);
                border(c,rect,dp(3),0xfffdfbf7,dp(1.3f));
            }
        }else{
            p.setColor(0xffe8dfd5);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawCircle(cx,cy,dp(38),p);p.setStyle(Paint.Style.FILL);
            text(c,complete?"✓":"·",cx,cy+dp(12),32,0xffb56b4f,true,Paint.Align.CENTER);
            text(c,complete?"All organized":scanning?"Analyzing photos…":"No photos yet",cx,cy+dp(64),12,0xff75685e,true,Paint.Align.CENTER);
        }
        for(Iterator<Flight> it=flights.iterator();it.hasNext();){Flight f=it.next();float t=(now-f.time)/820f;if(t>=1){it.remove();continue;}
            RectF dest=bins[f.bin].rect;float ease=t*t*(3-2*t);float endX=dest.centerX(),endY=dest.top+dp(29);
            float x=f.x+(endX-f.x)*ease,y=f.y+(endY-f.y)*ease-dp(23)*(float)Math.sin(Math.PI*t);float s=f.size+(dp(16)-f.size)*ease;
            RectF rect=new RectF(x-s/2,y-s/2,x+s/2,y+s/2);picture(c,f.bitmap,rect,dp(4),255,0xffe8dcd2);border(c,rect,dp(4),Color.WHITE,dp(2));
        }
        if(isShown()&&(n>0||!flights.isEmpty()))postInvalidateOnAnimation();
    }
    @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX(),y=e.getY();switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN:downX=lastX=x;downY=lastY=y;moving=false;lastDistance=0;dragging=Math.hypot(x-cx,y-cy)<r*1.2; if(dragging)getParent().requestDisallowInterceptTouchEvent(true);return true;
        case MotionEvent.ACTION_POINTER_DOWN:if(dragging)lastDistance=distance(e);moving=true;return true;
        case MotionEvent.ACTION_MOVE:
            if(Math.hypot(x-downX,y-downY)>dp(8))moving=true;
            if(dragging){if(e.getPointerCount()>1){float d=distance(e);if(lastDistance>0)zoom=Math.max(.78f,Math.min(1.12f,zoom*d/lastDistance));lastDistance=d;}
                else{rotation+=(x-lastX)*.008f;tilt=Math.max(-1.1f,Math.min(1.1f,tilt+(y-lastY)*.006f));}lastX=x;lastY=y;invalidate();}return true;
        case MotionEvent.ACTION_POINTER_UP:lastDistance=0;return true;
        case MotionEvent.ACTION_UP:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);if(!moving){
            for(int i=0;i<bins.length;i++)if(bins[i].rect.contains(x,y)){if(albumTap!=null)albumTap.open(PhotoIndex.CATEGORIES[i]);performClick();return true;}
            for(int i=nodes.size()-1;i>=0;i--){Node v=nodes.get(i);if(v.tile!=null&&Math.abs(x-v.x)<v.s/2&&Math.abs(y-v.y)<v.s/2){if(tap!=null)tap.open(v.tile.item);break;}}performClick();}return true;
        case MotionEvent.ACTION_CANCEL:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);return true;
    }return true;}
    @Override public boolean performClick(){return super.performClick();}
    private float distance(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
}
