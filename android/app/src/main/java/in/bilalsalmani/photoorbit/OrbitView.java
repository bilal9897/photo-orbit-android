package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

/** Real thumbnails mapped to a rotating spherical surface, with live album destinations. */
final class OrbitView extends View {
    static final int MAX_TILES=168;
    static final String[] LABELS={"People","Food","Animals","Nature","City","Documents","Screenshots","Objects","Videos","Other"};
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final ArrayList<Tile> tiles=new ArrayList<>();
    final ArrayList<Node> mesh=new ArrayList<>();
    final ArrayList<Node> visible=new ArrayList<>();
    final ArrayList<Flight> flights=new ArrayList<>();
    final Bin[] bins=new Bin[PhotoIndex.CATEGORIES.length];
    final Set<String> indexed=new HashSet<>();
    final Matrix projection=new Matrix();
    final Path patch=new Path(),trajectory=new Path(),sphereClip=new Path();
    final float[] src=new float[8];
    final RectF scratch=new RectF();
    float rotation=.45f,tilt=.13f,zoom=1,lastX,lastY,downX,downY,lastDistance;
    float cx,cy,r,density,lastW,lastH; boolean dragging,moving,scanning,complete,hasData; long lastFrame;
    interface Tap{void open(PhotoIndex.Item item);} Tap tap;
    interface AlbumTap{void open(String category);} AlbumTap albumTap;
    static final class Tile {PhotoIndex.Item item; Bitmap bitmap;Tile(PhotoIndex.Item i,Bitmap b){item=i;bitmap=b;}}
    static final class Node {int index;float z,x,y,s;final float[] world=new float[15],quad=new float[8];}
    static final class Bin{int count;int displayed=-1;String countText="0";final ArrayList<Bitmap> previews=new ArrayList<>();final RectF rect=new RectF();Shader glass,edge;}
    static final class Flight {Bitmap bitmap;int bin;float x,y,size;long time;Flight(Bitmap b,int k,float x,float y,float s){bitmap=b;bin=k;this.x=x;this.y=y;size=s;time=SystemClock.uptimeMillis();}}
    OrbitView(Context c){super(c);density=getResources().getDisplayMetrics().density;setClickable(true);
        for(int i=0;i<bins.length;i++)bins[i]=new Bin();
        setContentDescription("Interactive photo globe. Drag to rotate, pinch to zoom; tap photo or album.");
    }
    float dp(float n){return n*density;}
    int category(String cat){for(int i=0;i<PhotoIndex.CATEGORIES.length;i++)if(PhotoIndex.CATEGORIES[i].equals(cat))return i;return bins.length-1;}
    void setData(List<PhotoIndex.Item> photos,List<Bitmap> images,int[] counts,List<List<Bitmap>> previews,Set<String> known,boolean allIndexed){
        if(scanning)return;tiles.clear();for(int i=0;i<photos.size();i++)if(images.get(i)!=null)tiles.add(new Tile(photos.get(i),images.get(i)));
        hasData=!photos.isEmpty();complete=allIndexed;indexed.clear();indexed.addAll(known);
        for(int i=0;i<bins.length;i++){bins[i].count=counts[i];bins[i].previews.clear();bins[i].previews.addAll(previews.get(i));}invalidate();
    }
    void begin(boolean rescan){scanning=true;complete=false;hasData=true;flights.clear();if(rescan){indexed.clear();for(Bin bin:bins){bin.count=0;bin.previews.clear();}}invalidate();}
    void finish(boolean allIndexed){scanning=false;complete=allIndexed;if(complete)tiles.clear();invalidate();}
    void onSorted(PhotoIndex.Item item,Bitmap bitmap){
        if(!scanning)return;int k=category(item.category);String key=item.uri.toString();if(indexed.add(key))bins[k].count++;
        if(bitmap!=null){ArrayList<Bitmap> list=bins[k].previews;list.add(0,bitmap);while(list.size()>2)list.remove(list.size()-1);}
        float x=cx,y=cy,s=dp(20);
        for(Node node:visible){Tile tile=node.index<tiles.size()?tiles.get(node.index):null;if(tile!=null&&tile.item.uri.equals(item.uri)){x=node.x;y=node.y;s=Math.max(node.s,dp(18));break;}}
        if(bitmap!=null&&flights.size()<16)flights.add(new Flight(bitmap,k,x,y,s));
        // Preserve every other tile's place during a scan; replenish the released slot.
        for(int i=0;i<tiles.size();i++){Tile tile=tiles.get(i);if(tile!=null&&tile.item.uri.equals(item.uri)){tiles.set(i,null);break;}}invalidate();
    }
    void enqueue(PhotoIndex.Item item,Bitmap b){if(!scanning||b==null)return;int free=-1;for(int i=0;i<tiles.size();i++){Tile t=tiles.get(i);if(t==null){if(free<0)free=i;}else if(t.item.uri.equals(item.uri))return;}if(free>=0)tiles.set(free,new Tile(item,b));else if(tiles.size()<MAX_TILES)tiles.add(new Tile(item,b));invalidate();}
    void box(Canvas c,RectF rect,float radius,int color){p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawRoundRect(rect,radius,radius,p);}
    void border(Canvas c,RectF rect,float radius,int color,float width){p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawRoundRect(rect,radius,radius,p);p.setStyle(Paint.Style.FILL);}
    void text(Canvas c,String s,float x,float y,float size,int color,boolean bold,Paint.Align align){p.setShader(null);p.setColor(color);p.setTextSize(dp(size));p.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));p.setTextAlign(align);c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);}
    void picture(Canvas c,Bitmap image,RectF rect,float radius,int alpha,int placeholder){
        box(c,rect,radius,placeholder);if(image==null||image.isRecycled())return;
        int iw=image.getWidth(),ih=image.getHeight(),side=Math.min(iw,ih);if(side<1)return;Rect source=new Rect((iw-side)/2,(ih-side)/2,(iw+side)/2,(ih+side)/2);
        patch.reset();patch.addRoundRect(rect,radius,radius,Path.Direction.CW);c.save();c.clipPath(patch);p.setColor(Color.WHITE);p.setAlpha(alpha);c.drawBitmap(image,source,rect,p);p.setAlpha(255);c.restore();
    }
    void layoutBins(float w,float h){
        float m=dp(3),g=dp(5);boolean wide=w>dp(570);cx=w/2;cy=h/2;
        if(wide){float bw=Math.min(dp(165),(w-dp(300))/2),bh=(h-dp(24))/5;
            for(int i=0;i<bins.length;i++){int col=i/5,row=i%5;float left=col==0?m:w-bw-m;float top=dp(4)+row*bh;bins[i].rect.set(left,top,left+bw,top+bh-g);}
            r=Math.min((w-2*bw-dp(28))/2,(h-dp(28))/2);
        }else{
            float bw=(w-m*2-g*3)/4,bh=dp(70);
            for(int i=0;i<8;i++){int col=i%4,row=i/4;float left=m+col*(bw+g),top=row==0?dp(3):h-bh-dp(3);bins[i].rect.set(left,top,left+bw,top+bh);}
            float side=Math.min(dp(61),w*.176f);bins[8].rect.set(m,cy-dp(36),m+side,cy+dp(36));bins[9].rect.set(w-side-m,cy-dp(36),w-m,cy+dp(36));
            r=Math.min((w-side*2-dp(16))/2,(h-bh*2-dp(27))/2);
        }
        // At maximum zoom preserve a gap between the sphere and every album card.
        r=Math.max(dp(32),r)*Math.min(1,zoom*.92f);
        if(w!=lastW||h!=lastH){lastW=w;lastH=h;for(Bin bin:bins){RectF b=bin.rect;bin.glass=new LinearGradient(b.left,b.top,b.right,b.bottom,new int[]{0xe8ffffff,0x72e8e8e8,0xcfffffff},null,Shader.TileMode.CLAMP);bin.edge=new LinearGradient(b.left,b.top,b.right,b.bottom,new int[]{0xffffffff,0xffaeaeae,0xfff5f5f5},null,Shader.TileMode.CLAMP);}}
    }
    void renderBin(Canvas c,int k){
        Bin bin=bins[k];RectF b=bin.rect;float rr=dp(14);
        scratch.set(b);scratch.offset(0,dp(2));box(c,scratch,rr,0x17000000);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShader(bin.glass);c.drawRoundRect(b,rr,rr,p);p.setColor(Color.WHITE);p.setShader(bin.edge);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.1f));scratch.set(b);scratch.inset(dp(.6f),dp(.6f));c.drawRoundRect(scratch,rr,rr,p);p.setShader(null);p.setStyle(Paint.Style.FILL);
        float x=b.left+dp(6),y=b.top+dp(15),icon=dp(10),fs=b.width()<dp(65)?8.8f:9.4f;
        SilverUI.drawIcon(c,p,LABELS[k],x,y-icon,icon,SilverUI.INK);
        String label=LABELS[k];if(k==6&&b.width()<dp(83))label="Shots";
        p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextSize(dp(fs));float space=b.width()-dp(23);while(p.measureText(label)>space&&fs>7){fs-=.3f;p.setTextSize(dp(fs));}
        text(c,label,x+icon+dp(3),y,fs,SilverUI.INK,true,Paint.Align.LEFT);
        float sz=Math.min(dp(27),(b.width()-dp(16))/2),ty=y+dp(7);
        for(int i=0;i<2;i++){float tx=x+i*(sz+dp(3));scratch.set(tx,ty,tx+sz,ty+sz);picture(c,i<bin.previews.size()?bin.previews.get(i):null,scratch,dp(5),255,0xffcccccc);border(c,scratch,dp(5),0xaaffffff,dp(.7f));}
        if(bin.displayed!=bin.count){bin.displayed=bin.count;bin.countText=java.text.NumberFormat.getIntegerInstance(Locale.US).format(bin.count);}text(c,bin.countText,x,b.bottom-dp(7),12,SilverUI.INK,true,Paint.Align.LEFT);
    }
    void vertex(float[] array,int offset,double lat,double lon){double cos=Math.cos(lat);array[offset]=(float)(cos*Math.sin(lon));array[offset+1]=(float)-Math.sin(lat);array[offset+2]=(float)(cos*Math.cos(lon));}
    void rebuildMesh(int total){
        mesh.clear();if(total<=0)return;int bands=Math.max(1,Math.min(total,(int)Math.round(Math.sqrt(total*.69))));double latStep=Math.PI/bands,weight=0;double[] weights=new double[bands];int[] columns=new int[bands];int assigned=0;
        for(int j=0;j<bands;j++){weights[j]=Math.cos(-Math.PI/2+(j+.5)*latStep);weight+=weights[j];}
        for(int j=0;j<bands;j++){columns[j]=Math.max(1,(int)Math.floor(total*weights[j]/weight));assigned+=columns[j];}
        while(assigned<total){int best=0;double gap=-1e9;for(int j=0;j<bands;j++){double g=total*weights[j]/weight-columns[j];if(g>gap){gap=g;best=j;}}columns[best]++;assigned++;}
        while(assigned>total){int best=-1;double excess=-1e9;for(int j=0;j<bands;j++)if(columns[j]>1){double g=columns[j]-total*weights[j]/weight;if(g>excess){excess=g;best=j;}}if(best<0)break;columns[best]--;assigned--;}
        int slot=0;for(int j=0;j<bands;j++){double low=-Math.PI/2+j*latStep,high=low+latStep,mid=(low+high)/2;
            double lonStep=2*Math.PI/columns[j],offset=(j%2)*lonStep*.5,ygap=latStep*.028;
            for(int k=0;k<columns[j];k++){double a=offset+k*lonStep,b=a+lonStep,xgap=lonStep*.028;Node node=new Node();node.index=slot++;
                vertex(node.world,0,high-ygap,a+xgap);vertex(node.world,3,high-ygap,b-xgap);vertex(node.world,6,low+ygap,b-xgap);vertex(node.world,9,low+ygap,a+xgap);vertex(node.world,12,mid,(a+b)/2);mesh.add(node);}
        }
    }
    // Orthographic projection of the actual tile corners on the sphere. No billboard overlap.
    void project(Node node,float sr,float cr,float st,float ct,float radius){
        for(int i=0;i<5;i++){int o=i*3;float wx=node.world[o],wy=node.world[o+1],wz=node.world[o+2];float x=wx*cr+wz*sr,zz=wz*cr-wx*sr,y=wy*ct-zz*st,z=wy*st+zz*ct;
            if(i==4){node.z=z;node.x=cx+x*radius;node.y=cy+y*radius;}
            else{if(z<0){float len=(float)Math.hypot(x,y);if(len>0){x/=len;y/=len;}}node.quad[i*2]=cx+x*radius;node.quad[i*2+1]=cy+y*radius;}}
        node.s=(float)Math.max(Math.hypot(node.quad[2]-node.quad[0],node.quad[3]-node.quad[1]),Math.hypot(node.quad[6]-node.quad[0],node.quad[7]-node.quad[1]));
    }
    void drawTile(Canvas c,Node n,Bitmap image,boolean placeholder){
        float[] a=n.quad;patch.reset();patch.moveTo(a[0],a[1]);for(int i=2;i<8;i+=2)patch.lineTo(a[i],a[i+1]);patch.close();
        p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(placeholder?new int[]{0xffe6e6e6,0xffbababa,0xffd4d4d4,0xff9f9f9f}[n.index%4]:0xffc4c4c4);c.drawPath(patch,p);
        if(image!=null&&!image.isRecycled()){float w=image.getWidth(),h=image.getHeight(),side=Math.min(w,h),left=(w-side)/2,top=(h-side)/2;src[0]=left;src[1]=top;src[2]=left+side;src[3]=top;src[4]=left+side;src[5]=top+side;src[6]=left;src[7]=top+side;
            projection.reset();if(projection.setPolyToPoly(src,0,a,0,4)){c.save();c.clipPath(patch);p.setColor(Color.WHITE);c.drawBitmap(image,projection,p);c.restore();}}
        // Darken gently toward the rim for convincing spherical depth.
        int shade=(int)(58*Math.max(0,1-n.z));p.setColor(shade<<24);c.drawPath(patch,p);
        p.setColor(0xcfffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(.7f));c.drawPath(patch,p);p.setStyle(Paint.Style.FILL);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight();if(w<2||h<2)return;layoutBins(w,h);
        long now=SystemClock.uptimeMillis();if(lastFrame>0&&!dragging)rotation+=Math.min(60,now-lastFrame)*.00019f;lastFrame=now;
        for(int i=0;i<bins.length;i++)renderBin(c,i);
        int active=0;for(Tile tile:tiles)if(tile!=null)active++;
        boolean placeholder=active==0&&!hasData&&!complete&&!scanning;
        int total=placeholder?MAX_TILES:tiles.size();visible.clear();
        if(total>0&&(active>0||placeholder)){
            float radius=r;if(!scanning&&active>0&&active<12)radius=r*(.56f+.44f*(float)Math.sqrt(active/12f));
            if(mesh.size()!=total)rebuildMesh(total);
            // A soft neutral contact shadow gives the object weight without a fake colored halo.
            c.save();c.translate(cx,cy+radius+dp(5));c.scale(1,.18f);p.setColor(Color.WHITE);p.setShader(new RadialGradient(0,0,radius*.96f,new int[]{0x68000000,0x21000000,0x00000000},null,Shader.TileMode.CLAMP));c.drawCircle(0,0,radius*.96f,p);p.setShader(null);c.restore();
            p.setColor(Color.WHITE);p.setShader(new RadialGradient(cx-radius*.28f,cy-radius*.37f,radius*1.55f,new int[]{0xffeeeeee,0xffbdbdbd,0xff686868},null,Shader.TileMode.CLAMP));c.drawCircle(cx,cy,radius,p);p.setShader(null);
            sphereClip.reset();sphereClip.addCircle(cx,cy,radius,Path.Direction.CW);c.save();c.clipPath(sphereClip);
            float sr=(float)Math.sin(rotation),cr=(float)Math.cos(rotation),st=(float)Math.sin(tilt),ct=(float)Math.cos(tilt);
            for(Node node:mesh){project(node,sr,cr,st,ct,radius);if(node.z>.025f)visible.add(node);}
            visible.sort(Comparator.comparingDouble(a->a.z));for(Node n:visible){Tile tile=placeholder?null:tiles.get(n.index);if(tile!=null||placeholder)drawTile(c,n,tile==null?null:tile.bitmap,placeholder);}
            c.restore();p.setColor(Color.WHITE);p.setShader(new LinearGradient(cx-radius,cy-radius,cx+radius,cy+radius,new int[]{0xdfffffff,0x22ffffff,0x88777777},null,Shader.TileMode.CLAMP));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.2f));c.drawCircle(cx,cy,radius-dp(.5f),p);p.setStyle(Paint.Style.FILL);p.setShader(null);
        }else{p.setColor(0xffa0a0a0);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawCircle(cx,cy,dp(38),p);p.setStyle(Paint.Style.FILL);text(c,complete?"✓":"·",cx,cy+dp(12),32,SilverUI.ACCENT,true,Paint.Align.CENTER);text(c,complete?"All organized":scanning?"Analyzing photos…":"No photos yet",cx,cy+dp(64),12,SilverUI.MUTED,true,Paint.Align.CENTER);}
        for(Iterator<Flight> it=flights.iterator();it.hasNext();){Flight f=it.next();float t=(now-f.time)/920f;if(t>=1){it.remove();continue;}RectF dest=bins[f.bin].rect;float ex=dest.centerX(),ey=dest.top+dp(31),mx=(f.x+ex)/2,my=Math.min(f.y,ey)-dp(38);
            float ease=t*t*(3-2*t),q=1-ease,x=q*q*f.x+2*q*ease*mx+ease*ease*ex,y=q*q*f.y+2*q*ease*my+ease*ease*ey;float tail=Math.max(0,ease-.3f),u=1-tail,tx=u*u*f.x+2*u*tail*mx+tail*tail*ex,ty=u*u*f.y+2*u*tail*my+tail*tail*ey;
            trajectory.reset();trajectory.moveTo(tx,ty);trajectory.quadTo((tx+x)/2,(ty+y)/2-dp(6),x,y);p.setShader(null);p.setColor(0x704b4b4b);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(2.7f));c.drawPath(trajectory,p);p.setColor(0xeaffffff);p.setStrokeWidth(dp(1.4f));c.drawPath(trajectory,p);p.setStyle(Paint.Style.FILL);p.setStrokeCap(Paint.Cap.BUTT);
            float s=f.size+(dp(19)-f.size)*ease;scratch.set(x-s/2,y-s/2,x+s/2,y+s/2);picture(c,f.bitmap,scratch,dp(5),255,0xffbcbcbc);border(c,scratch,dp(5),Color.WHITE,dp(1.6f));}
        if(isShown()&&(active>0||placeholder||!flights.isEmpty()))postInvalidateDelayed(dragging?16:32);
    }
    @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX(),y=e.getY();switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN:downX=lastX=x;downY=lastY=y;moving=false;lastDistance=0;dragging=Math.hypot(x-cx,y-cy)<r*1.1;if(dragging)getParent().requestDisallowInterceptTouchEvent(true);return true;
        case MotionEvent.ACTION_POINTER_DOWN:if(dragging)lastDistance=distance(e);moving=true;return true;
        case MotionEvent.ACTION_MOVE:if(Math.hypot(x-downX,y-downY)>dp(8))moving=true;if(dragging){if(e.getPointerCount()>1){float d=distance(e);if(lastDistance>0)zoom=Math.max(.74f,Math.min(1.09f,zoom*d/lastDistance));lastDistance=d;}else{rotation+=(x-lastX)*.008f;tilt=Math.max(-1.2f,Math.min(1.2f,tilt+(y-lastY)*.006f));}lastX=x;lastY=y;invalidate();}return true;
        case MotionEvent.ACTION_POINTER_UP:lastDistance=0;return true;
        case MotionEvent.ACTION_UP:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);if(!moving){
            for(int i=0;i<bins.length;i++)if(bins[i].rect.contains(x,y)){if(albumTap!=null)albumTap.open(PhotoIndex.CATEGORIES[i]);performClick();return true;}
            for(int i=visible.size()-1;i>=0;i--){Node n=visible.get(i);Tile tile=n.index<tiles.size()?tiles.get(n.index):null;if(tile!=null&&inside(n.quad,x,y)){if(tap!=null)tap.open(tile.item);break;}}performClick();}return true;
        case MotionEvent.ACTION_CANCEL:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);return true;}
        return true;}
    boolean inside(float[] q,float x,float y){boolean inside=false;for(int i=0,j=6;i<8;j=i,i+=2){if((q[i+1]>y)!=(q[j+1]>y)&&x<(q[j]-q[i])*(y-q[i+1])/(q[j+1]-q[i+1])+q[i])inside=!inside;}return inside;}
    @Override public boolean performClick(){return super.performClick();}
    private float distance(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
}
