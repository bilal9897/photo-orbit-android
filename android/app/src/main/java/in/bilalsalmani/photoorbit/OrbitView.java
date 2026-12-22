package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

final class OrbitView extends View {
    final Paint p=new Paint(3);final List<Bitmap> thumbs=new ArrayList<>();final List<PhotoIndex.Item> photos=new ArrayList<>();
    final List<Node> nodes=new ArrayList<>();float rotation=0,tilt=.12f,zoom=1,lastX,lastY,downX,downY;boolean dragging=false;float lastDistance=0; long sortedAt=0; String sortedCategory=""; Bitmap sortedBitmap;
    interface Tap{void open(PhotoIndex.Item item);}Tap tap;
    static final class Node{int i;float x,y,z,size;}
    OrbitView(Context c){super(c);setLayerType(View.LAYER_TYPE_HARDWARE,null);setContentDescription("Interactive 3D photo orbit. Drag to rotate, pinch to zoom, tap a photo.");}
    void setPhotos(List<PhotoIndex.Item> items,List<Bitmap> b){photos.clear();photos.addAll(items);thumbs.clear();thumbs.addAll(b);invalidate();}
    void onSorted(String category,Bitmap bitmap){sortedCategory=category;sortedBitmap=bitmap;sortedAt=android.os.SystemClock.uptimeMillis();invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2,r=Math.min(w,h)*.34f*zoom;
        p.setStyle(Paint.Style.FILL);p.setColor(0xff15191a);c.drawCircle(cx,cy,r+25,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x3359A779);
        for(int i=1;i<=4;i++)c.drawCircle(cx,cy,r*i/4,p);c.drawOval(cx-r-23,cy-r*.30f,cx+r+23,cy+r*.30f,p);c.drawOval(cx-r*.30f,cy-r-23,cx+r*.30f,cy+r+23,p);p.setStyle(Paint.Style.FILL);
        int n=thumbs.isEmpty()?40:thumbs.size();nodes.clear();
        double golden=Math.PI*(3-Math.sqrt(5));
        for(int i=0;i<n;i++){double y0=1-2*(i+.5)/n,rad=Math.sqrt(1-y0*y0),a=i*golden+rotation;
            double xx=Math.cos(a)*rad,zz=Math.sin(a)*rad,yy=y0*Math.cos(tilt)-zz*Math.sin(tilt),z=y0*Math.sin(tilt)+zz*Math.cos(tilt);
            Node node=new Node();node.i=i;node.x=cx+(float)xx*r;node.y=cy+(float)yy*r;node.z=(float)z;node.size=(Math.min(w,h)*.145f)*(0.70f+.30f*(node.z+1))*zoom;nodes.add(node);
        }
        nodes.sort(Comparator.comparingDouble(a->a.z));
        for(Node v:nodes){
            float s=v.size;RectF rect=new RectF(v.x-s/2,v.y-s/2,v.x+s/2,v.y+s/2);
            p.setColor(0xff273832);p.setAlpha((int)(105+150*(v.z+1)/2));c.drawRoundRect(rect,10,10,p);
            if(!thumbs.isEmpty()&&thumbs.get(v.i)!=null){
                Bitmap b=thumbs.get(v.i);int side=Math.min(b.getWidth(),b.getHeight());Rect src=new Rect((b.getWidth()-side)/2,(b.getHeight()-side)/2,(b.getWidth()+side)/2,(b.getHeight()+side)/2);
                Path clip=new Path();clip.addRoundRect(rect,10,10,Path.Direction.CW);c.save();c.clipPath(clip);c.drawBitmap(b,src,rect,p);c.restore();
            }else{p.setColor(new int[]{0xff405b4f,0xff334f56,0xff665d47,0xff485364,0xff633e49}[v.i%5]);p.setAlpha((int)(65+110*(v.z+1)/2));c.drawRoundRect(rect,10,10,p);p.setColor(0xff92a89a);p.setAlpha(150);c.drawCircle(v.x,v.y,Math.max(1,s*.10f),p);}
            p.setAlpha(255);p.setColor(v.z>.65?0xffd5fbaa:0x665d7465);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(v.z>.65?1.7f:1);c.drawRoundRect(rect,10,10,p);p.setStyle(Paint.Style.FILL);
        }
        float elapsed=(android.os.SystemClock.uptimeMillis()-sortedAt)/1100f;
        if(elapsed<1&&!sortedCategory.isEmpty()){
            float t=Math.min(1,Math.max(0,elapsed));float ease=t*t*(3-2*t);
            float x=cx+(w-cx-55)*ease,y=cy+(h-cy-28)*ease;float sz=Math.min(w,h)*.17f*(1-.34f*t);
            RectF fly=new RectF(x-sz/2,y-sz/2,x+sz/2,y+sz/2);
            p.setColor(0xffD5FBAA);c.drawRoundRect(fly,8,8,p);if(sortedBitmap!=null){Path path=new Path();path.addRoundRect(fly,8,8,Path.Direction.CW);c.save();c.clipPath(path);c.drawBitmap(sortedBitmap,null,fly,p);c.restore();}
            p.setColor(0xffd5fbaa);p.setTextSize(Math.max(11,w*.035f));p.setTextAlign(Paint.Align.CENTER);c.drawText(sortedCategory,cx,h-10,p);p.setTextAlign(Paint.Align.LEFT);
        }
        if(!dragging){rotation+=.0048f;}if(isShown())postInvalidateDelayed(32);
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent e){int action=e.getActionMasked();switch(action){
        case MotionEvent.ACTION_DOWN:dragging=true;lastX=downX=e.getX();lastY=downY=e.getY();lastDistance=0;getParent().requestDisallowInterceptTouchEvent(true);return true;
        case MotionEvent.ACTION_POINTER_DOWN:lastDistance=distance(e);return true;
        case MotionEvent.ACTION_MOVE:if(e.getPointerCount()>1){float d=distance(e);if(lastDistance>0)zoom=Math.max(.72f,Math.min(1.38f,zoom*d/lastDistance));lastDistance=d;}else{rotation+=(e.getX()-lastX)*.008f;tilt=Math.max(-1.1f,Math.min(1.1f,tilt+(e.getY()-lastY)*.006f));lastX=e.getX();lastY=e.getY();}invalidate();return true;
        case MotionEvent.ACTION_POINTER_UP:lastDistance=0;lastX=e.getX();lastY=e.getY();return true;
        case MotionEvent.ACTION_UP:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);if(Math.hypot(e.getX()-downX,e.getY()-downY)<12&&!photos.isEmpty()){for(int i=nodes.size()-1;i>=0;i--){Node v=nodes.get(i);if(Math.abs(e.getX()-v.x)<v.size/2&&Math.abs(e.getY()-v.y)<v.size/2){if(tap!=null)tap.open(photos.get(v.i));break;}}}performClick();return true;
        case MotionEvent.ACTION_CANCEL:dragging=false;getParent().requestDisallowInterceptTouchEvent(false);return true;
    }return true;}
    @Override public boolean performClick(){return super.performClick();}
    private float distance(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
}
