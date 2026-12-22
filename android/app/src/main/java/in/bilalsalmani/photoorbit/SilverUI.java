package in.bilalsalmani.photoorbit;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Neutral, achromatic steel and glass surfaces. No blue or warm color bias. */
final class SilverUI {
    static final int INK=0xff212121, MUTED=0xff5b5b5b, ACCENT=0xff5c5c5c;
    static final int[] METAL={0xffe5e5e5,0xfff7f7f7,0xffcfcfcf,0xffe8e8e8,0xffd7d7d7};
    static final int[] GLASS={0xcfffffff,0x80eeeeee,0xafffffff};
    static final int[] ACTIVE={0xff777777,0xff4b4b4b,0xff646464};
    static final class Surface extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float radius,scale;final boolean background,active;
        final RectF bounds=new RectF();Shader fill,edge;
        Surface(float density,float radius,boolean background,boolean active){this.scale=density;this.radius=radius*density;this.background=background;this.active=active;}
        @Override protected void onBoundsChange(Rect rect){super.onBoundsChange(rect);bounds.set(rect);
            if(rect.width()==0||rect.height()==0)return;
            if(background)fill=new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,METAL,new float[]{0,.25f,.49f,.73f,1},Shader.TileMode.CLAMP);
            else{fill=new LinearGradient(rect.left,rect.top,rect.left,rect.bottom,active?ACTIVE:GLASS,null,Shader.TileMode.CLAMP);
                edge=new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,active?new int[]{0xffeeeeee,0xff888888,0xffd9d9d9}:new int[]{0xfffdfdfd,0xffb4b4b4,0xfff6f6f6},null,Shader.TileMode.CLAMP);}
        }
        @Override public void draw(Canvas c){if(bounds.isEmpty())return;p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShader(fill);c.drawRoundRect(bounds,radius,radius,p);p.setShader(null);
            if(background){
                // Fine horizontal brushing is deliberately low contrast; the app stays readable.
                p.setStrokeWidth(Math.max(.5f,scale*.34f));float step=Math.max(3,scale*2.2f);int n=0;
                for(float y=bounds.top;y<bounds.bottom;y+=step){p.setColor((n++%3==0)?0x0dffffff:0x08000000);c.drawLine(bounds.left,y,bounds.right,y,p);}
            }else{
                RectF rim=new RectF(bounds);rim.inset(scale*.65f,scale*.65f);p.setStrokeWidth(Math.max(1,scale*1.15f));p.setStyle(Paint.Style.STROKE);p.setColor(Color.WHITE);p.setShader(edge);c.drawRoundRect(rim,Math.max(0,radius-scale*.65f),Math.max(0,radius-scale*.65f),p);p.setShader(null);
                rim.inset(scale*1.2f,scale*1.2f);p.setStrokeWidth(scale*.55f);p.setColor(active?0x55ffffff:0x88ffffff);c.drawRoundRect(rim,Math.max(0,radius-scale*1.9f),Math.max(0,radius-scale*1.9f),p);p.setStyle(Paint.Style.FILL);
            }}
        @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static Drawable background(Context c){return new Surface(c.getResources().getDisplayMetrics().density,0,true,false);}
    static Drawable glass(Context c,float radius,boolean active){return new Surface(c.getResources().getDisplayMetrics().density,radius,false,active);}
    static final class Icon extends View{
        final String name;int color;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,String name,int color){super(c);this.name=name;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float s=Math.min(getWidth()-getPaddingLeft()-getPaddingRight(),getHeight()-getPaddingTop()-getPaddingBottom());if(s<=0)return;drawIcon(canvas,p,name,(getWidth()-s)/2,(getHeight()-s)/2,s,color);}
    }
    static void drawIcon(Canvas c,Paint p,String name,float x,float y,float size,int color){
        c.save();c.translate(x,y);c.scale(size/24,size/24);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(color);
        Path path=new Path();
        switch(name){
            case "Orbit":
                c.drawCircle(12,12,8,p);c.save();c.rotate(-38,12,12);c.drawOval(1.8f,8.5f,22.2f,15.5f,p);c.restore();break;
            case "Library":
                c.drawRoundRect(3,4,21,20,3,3,p);c.drawCircle(15.5f,9,1.5f,p);path.moveTo(4,16);path.lineTo(9,11);path.lineTo(15,17);path.lineTo(18,14);path.lineTo(21,17);c.drawPath(path,p);break;
            case "Clean":
                path.moveTo(12,2);path.cubicTo(13.2f,8.8f,15.2f,10.8f,22,12);path.cubicTo(15.2f,13.2f,13.2f,15.2f,12,22);path.cubicTo(10.8f,15.2f,8.8f,13.2f,2,12);path.cubicTo(8.8f,10.8f,10.8f,8.8f,12,2);c.drawPath(path,p);break;
            case "Vault":
                c.drawRoundRect(5,10,19,21,2.5f,2.5f,p);c.drawArc(8,3,16,14,180,180,false,p);c.drawLine(8,8,8,10,p);c.drawLine(16,8,16,10,p);c.drawCircle(12,15,1,p);c.drawLine(12,16,12,18,p);break;
            case "Shield":
                path.moveTo(12,2);path.lineTo(20,5);path.lineTo(20,11);path.quadTo(20,17,12,22);path.quadTo(4,17,4,11);path.lineTo(4,5);path.close();c.drawPath(path,p);path.reset();path.moveTo(8.5f,12);path.lineTo(11,14.5f);path.lineTo(16,9);c.drawPath(path,p);break;
            case "Refresh":
                c.drawArc(4,4,20,20,35,300,false,p);path.moveTo(20,3);path.lineTo(20,9);path.lineTo(14,9);c.drawPath(path,p);break;
            case "People":
                c.drawCircle(12,7,3.2f,p);c.drawArc(5,12,19,24,180,180,false,p);break;
            case "Food":
                for(int i=0;i<3;i++)c.drawLine(5+i*2.5f,3,5+i*2.5f,9,p);c.drawArc(5,7,10,13,0,180,false,p);c.drawLine(7.5f,12,7.5f,21,p);path.moveTo(17,3);path.quadTo(13,8,14.5f,13);path.lineTo(17,13);path.lineTo(17,21);c.drawPath(path,p);break;
            case "Animals":
                c.drawOval(7,10,17,19,p);for(int i=0;i<4;i++){float xx=4+i*5;float yy=(i==0||i==3)?8:4;c.drawOval(xx-1.9f,yy-1.5f,xx+1.9f,yy+2.6f,p);}break;
            case "Nature":
                path.moveTo(4,20);path.lineTo(17,7);c.drawPath(path,p);path.reset();path.moveTo(4,15);path.quadTo(3,3,21,3);path.quadTo(21,21,8,19);path.close();c.drawPath(path,p);break;
            case "City":
                c.drawRect(3,9,9,21,p);c.drawRect(9,3,16,21,p);c.drawRect(16,12,21,21,p);c.drawLine(12,7,12,10,p);c.drawLine(12,13,12,16,p);break;
            case "Documents":
                path.moveTo(5,3);path.lineTo(14,3);path.lineTo(19,8);path.lineTo(19,21);path.lineTo(5,21);path.close();c.drawPath(path,p);c.drawLine(14,3,14,8,p);c.drawLine(14,8,19,8,p);c.drawLine(8,12,16,12,p);c.drawLine(8,16,16,16,p);break;
            case "Videos":
                c.drawRoundRect(2,5,15,19,2,2,p);path.moveTo(15,9);path.lineTo(22,5);path.lineTo(22,19);path.lineTo(15,15);c.drawPath(path,p);break;
            case "Screenshots":
                c.drawRoundRect(3,5,21,19,2,2,p);c.drawCircle(15,9,1.4f,p);path.moveTo(3,16);path.lineTo(9,10);path.lineTo(16,17);c.drawPath(path,p);break;
            default:
                path.moveTo(12,2);path.lineTo(21,7);path.lineTo(21,17);path.lineTo(12,22);path.lineTo(3,17);path.lineTo(3,7);path.close();path.moveTo(3,7);path.lineTo(12,12);path.lineTo(21,7);path.moveTo(12,12);path.lineTo(12,22);c.drawPath(path,p);
        }
        p.setStyle(Paint.Style.FILL);p.setStrokeCap(Paint.Cap.BUTT);c.restore();
    }
}
