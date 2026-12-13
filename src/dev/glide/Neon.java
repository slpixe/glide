package dev.glide;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.SeekBar;
import java.util.Random;

/** Small resolution-independent artwork, drawn only while Settings is visible. */
final class Neon {
    static final int ICE=0xff30f5ff, PINK=0xffff50c8, VIOLET=0xff9570ff;
    static int alpha(int rgb,int opacity){return (rgb&0xffffff)|(opacity<<24);}
    static Path cut(float w,float h,float n){
        Path p=new Path();
        p.moveTo(0,n);p.lineTo(n,0);p.lineTo(w,0);p.lineTo(w,h-n);
        p.lineTo(w-n,h);p.lineTo(0,h);p.close();return p;
    }
    static final class Panel extends Drawable {
        final int base,edge;
        final float unit;
        final boolean lit;
        final Paint p=new Paint(1);
        final PathMeasure perimeter=new PathMeasure();
        final Path glint=new Path();
        float progress=-1;
        Path path;
        LinearGradient fill;
        protected void onBoundsChange(Rect r){
            float w=r.width()/unit-2,h=r.height()/unit-2;
            if(w<=0 || h<=0)return;
            path=cut(w,h,Math.min(h*.23f,12));
            fill=new LinearGradient(0,0,w,h,base,lit?0xff100e24:0xff100e23,Shader.TileMode.CLAMP);
            perimeter.setPath(path,true);
        }
        Panel(Pad a,int bg,int border,boolean bright){
            base=bg;edge=border;lit=bright;unit=a.getResources().getDisplayMetrics().density;
        }
        public void draw(Canvas c){
            Rect r=getBounds();float w=r.width()/unit-2,h=r.height()/unit-2;
            c.save();c.translate(r.left+unit,r.top+unit);c.scale(unit,unit);
            if(path==null){c.restore();return;}
            p.setStyle(Paint.Style.FILL);
            p.setShader(fill);
            c.drawPath(path,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);
            if(lit){
                p.setStrokeWidth(3);p.setColor(alpha(edge,50));c.drawPath(path,p);
            }
            p.setStrokeWidth(1);p.setColor(edge);c.drawPath(path,p);
            if(w>140){
                p.setColor(lit?edge:VIOLET);p.setStrokeWidth(2);
                c.drawLine(14,0,42,0,p);
                for(int i=0;i<3;i++)c.drawLine(w-22-6*i,h-1,w-19-6*i,h-5,p);
            }
            if(progress>=0){
                float len=perimeter.getLength();
                p.setStrokeCap(Paint.Cap.ROUND);
                for(int j=0;j<8;j++){
                    float end=(progress*len-j*4+len)%len;
                    glint.rewind();perimeter.getSegment(Math.max(0,end-4),end,glint,true);
                    p.setColor(alpha(edge,34-j*4));p.setStrokeWidth(5);c.drawPath(glint,p);
                    p.setColor(alpha(Color.WHITE,180-j*22));p.setStrokeWidth(1.5f);c.drawPath(glint,p);
                }
                p.setStrokeCap(Paint.Cap.BUTT);
            }
            c.restore();
        }
        public void setAlpha(int v){}
        public void setColorFilter(ColorFilter f){}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    /** Let Android handle switch gestures and accessibility, draw both layers here. */
    static final class Rail extends Drawable {
        final boolean thumb,on;
        final int hue;
        final float unit;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path outline=new Path();
        Rail(Pad a,boolean thumb,boolean on,int accent){
            this.thumb=thumb;this.on=on;hue=on?accent:0xff948db9;
            unit=a.getResources().getDisplayMetrics().density;
        }
        public int getIntrinsicWidth(){return Math.round(unit*(thumb?28:58));}
        public int getIntrinsicHeight(){return Math.round(unit*28);}
        protected void onBoundsChange(Rect r){
            float inset=thumb?4:1;
            outline.set(cut(Math.max(0,r.width()/unit-2*inset),Math.max(0,r.height()/unit-2*inset),thumb?4:7));
            outline.offset(inset,inset);
        }
        public void draw(Canvas c){
            Rect r=getBounds();
            c.save();c.translate(r.left,r.top);c.scale(unit,unit);
            float w=r.width()/unit,h=r.height()/unit;
            pen.setStyle(Paint.Style.FILL);
            if(thumb){
                pen.setColor(hue);c.drawPath(outline,pen);
                pen.setColor(0xff100e25);pen.setStrokeWidth(1.7f);
                for(int i=-1;i<=1;i++)c.drawLine(w/2+i*4-1.4f,h/2+4,w/2+i*4+1.4f,h/2-4,pen);
            }else{
                pen.setColor(0xff09091b);c.drawPath(outline,pen);
                pen.setColor(alpha(hue,on?34:13));c.drawPath(outline,pen);
                pen.setStyle(Paint.Style.STROKE);
                if(on){pen.setColor(alpha(hue,48));pen.setStrokeWidth(3);c.drawPath(outline,pen);}
                pen.setColor(on?hue:0xff6d6798);pen.setStrokeWidth(1.25f);c.drawPath(outline,pen);
                pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(1.9f);pen.setColor(hue);
                if(on)c.drawLine(16,h/2-4,16,h/2+4,pen);
                else c.drawCircle(w-16,h/2,3.5f,pen);
            }
            c.restore();
        }
        public void setAlpha(int v){}
        public void setColorFilter(ColorFilter f){}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static final class Glyph extends Drawable {
        final Path path=new Path();
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(String label,int hue,int size){
            setBounds(0,0,size,size);
            pen.setStyle(Paint.Style.STROKE);pen.setColor(hue);pen.setStrokeWidth(1.9f);
            pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
            switch(label){
                case "Colour":
                    path.moveTo(12,2);path.lineTo(18,10);
                    path.cubicTo(22,16,17,22,12,22);
                    path.cubicTo(7,22,2,16,6,10);path.close();
                    path.moveTo(8.5f,14);path.quadTo(8.5f,17,11.5f,18);break;
                case "Connect":
                    path.addArc(2,12,12,22,45,180);
                    path.addArc(12,2,22,12,225,180);
                    line(3.46f,13.46f,7,10);line(10.54f,20.54f,14,17);
                    line(13.46f,3.46f,10,7);line(20.54f,10.54f,17,14);
                    line(8,16,16,8);break;
                case "Disconnect":
                    path.addArc(3,3,21,21,-48,276);line(12,2,12,12);break;
                case "Remove":
                    line(4,6,20,6);line(9,3,15,3);
                    path.moveTo(6,9);path.lineTo(7,21);path.lineTo(17,21);path.lineTo(18,9);
                    line(10,10,10.5f,17);line(14,10,13.5f,17);break;
                case "Cancel":
                    line(5,5,19,19);line(5,19,19,5);break;
                case "Assign":
                    line(3,12,21,12);line(12,3,12,21);break;
                default:
                    line(3,7,21,7);line(16,2,21,7);line(16,12,21,7);
                    line(3,17,21,17);line(3,17,8,12);line(3,17,8,22);
            }
        }
        void line(float x,float y,float u,float v){path.moveTo(x,y);path.lineTo(u,v);}
        public void draw(Canvas c){
            c.save();c.translate(getBounds().left,getBounds().top);
            c.scale(getBounds().width()/24f,getBounds().height()/24f);c.drawPath(path,pen);c.restore();
        }
        public void setAlpha(int v){pen.setAlpha(v);}
        public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static final class Skyline extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path logo=new Path(),sun=new Path();
        final long birth=android.os.SystemClock.uptimeMillis();
        final float[] windows=new float[240];
        int count;
        Bitmap art;
        Panel tab;
        boolean enabled, forceLights;
        boolean canAnimate(){
            return enabled && (forceLights || android.animation.ValueAnimator.areAnimatorsEnabled());
        }
        float phase;
        final Runnable tick=new Runnable(){
            public void run(){
                if(!isAttachedToWindow() || !isShown() || !hasWindowFocus() || !canAnimate())return;
                phase=(android.os.SystemClock.uptimeMillis()-birth)%24000/1000f;
                if(tab!=null){tab.progress=phase%8/8;tab.invalidateSelf();}
                invalidate();
                postDelayed(this,40);
            }
        };
        Skyline(Pad a){
            super(a);setContentDescription("Glide");
            stroke(36,4,8,4,4,8,4,30,8,34,36,34,36,20,22,20);
            stroke(49,4,49,34,75,34);
            stroke(87,4,87,34);
            stroke(100,4,122,4,131,13,131,26,123,34,100,34,100,14);
            stroke(173,4,144,4,144,34,173,34);
            stroke(145,19,168,19);
            sun.addCircle(201,36,29,Path.Direction.CW);
        }
        void animateLights(boolean on,boolean override){
            forceLights=override;invalidate();
            enabled=on;removeCallbacks(tick);if(enabled)post(tick);
        }
        public void onWindowFocusChanged(boolean focus){
            super.onWindowFocusChanged(focus);removeCallbacks(tick);if(focus)post(tick);
        }
        protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
        void stroke(int... coords){
            logo.moveTo(coords[0],coords[1]);
            for(int i=2;i<coords.length;i+=2)logo.lineTo(coords[i],coords[i+1]);
        }
        protected void onSizeChanged(int w,int h,int ow,int oh){art=null;}
        void drawCity(Canvas c){
            count=0;p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);
            p.setShader(new RadialGradient(201,39,110,0xffbd227a,0xff09091b,Shader.TileMode.CLAMP));
            c.drawRect(0,0,348,82,p);p.setShader(null);
            Random rng=new Random(45);
            for(int i=0;i<67;i++){
                p.setColor(alpha(0xffd7caff,60+rng.nextInt(125)));
                c.drawCircle(65+rng.nextInt(280),rng.nextInt(43),.3f+rng.nextFloat()*.4f,p);
            }
            p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(0,0,0,15,0xff09091b,0x0009091b,Shader.TileMode.CLAMP));
            c.drawRect(0,0,348,15,p);
            p.setShader(new LinearGradient(0,7,0,56,0xffffcc65,0xffff178f,Shader.TileMode.CLAMP));
            c.save();c.clipPath(sun);c.drawRect(170,5,232,25,p);
            for(int y=26;y<60;y+=5)c.drawRect(170,y,232,y+4-(y-26)*.09f,p);
            c.restore();p.setShader(null);
            for(int layer=0;layer<2;layer++){
                for(int x=0;x<348;){
                    int width=4+rng.nextInt(8);
                    int height=5+rng.nextInt(12);
                    if(x>218 && x<270 || x>136 && x<181)height+=rng.nextInt(23);
                    if(x>180 && x<219)height/=2;
                    if(layer==1)height=height*2/3;
                    int y=56-height;
                    p.setColor(layer==0?0xff301641:0xff0d0c27);
                    c.drawRect(x,y,x+width,57,p);
                    if(height>22)c.drawRect(x+2,y-6,x+3,y,p);
                    p.setColor(layer==0?0xffa43291:0xff5a3d9a);
                    c.drawRect(x,y,x+width,y+.65f,p);
                    for(int j=y+3;j<54;j+=3){
                        if(rng.nextBoolean()){
                            p.setColor(layer==0?0xff9a46ad:0xff5242a1);
                            c.drawRect(x+1,j,x+3,j+.9f,p);
                            if(x>145 && count+2<=windows.length){windows[count++]=x+2;windows[count++]=j+.4f;}
                        }
                    }
                    x+=width;
                }
            }
            p.setShader(new LinearGradient(0,56,0,82,0xff3e135f,0xff09091b,Shader.TileMode.CLAMP));
            c.drawRect(0,56,348,82,p);
            p.setShader(new LinearGradient(0,56,0,82,0xffbe58fb,0x002d2160,Shader.TileMode.CLAMP));
            p.setStrokeWidth(.7f);
            for(float x=-900;x<1400;x+=27)c.drawLine(201+(x-201)*.095f,56,x,82,p);
            for(int y:new int[]{56,58,61,65,71,79})c.drawLine(0,y,348,y,p);
            p.setShader(new LinearGradient(0,0,348,0,new int[]{0xff09091b,0xe309091b,0x0009091b,0x1609091b,0xff09091b},
                new float[]{0,.24f,.5f,.8f,1},Shader.TileMode.CLAMP));
            c.drawRect(0,0,348,82,p);p.setShader(null);
            p.setShader(new LinearGradient(185,56,284,56,0x0030f5ff,0xcc30f5ff,Shader.TileMode.CLAMP));
            c.drawRect(185,55.5f,284,56.5f,p);p.setShader(null);
            c.save();c.translate(11,21);c.scale(.87f,.94f);c.skew(-.23f,0);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(8);p.setColor(0xff07091b);c.drawPath(logo,p);
            p.setStrokeWidth(5);p.setShader(new LinearGradient(0,9,0,35,0xffffffff,ICE,Shader.TileMode.CLAMP));
            c.drawPath(logo,p);p.setShader(null);c.restore();
            p.setStyle(Paint.Style.FILL);
        }
        protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            if(art==null){
                art=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
                Canvas base=new Canvas(art);base.scale(w/348,h/82);drawCity(base);
            }
            c.drawBitmap(art,0,0,null);
            if(!canAnimate())return;
            c.save();c.scale(w/348,h/82);
            for(int i=0;i<count;i+=2){
                float x=windows[i],y=windows[i+1];
                if(x<164 || x>262)continue;
                double light=Math.max(0,Math.sin(phase*Math.PI*(4+i%7)/12+i*35.4));
                int glow=(int)(light*light*light*192);
                int hue=i%6==0?ICE:0xffff99d2;
                p.setColor(alpha(hue,glow/7));c.drawCircle(x,y,2.25f,p);
                p.setColor(alpha(hue,glow));c.drawRect(x-1,y-.5f,x+1,y+.5f,p);
            }
            float f=(phase%8)/8;
            for(int i=0;i<38;i++){
                float x=110+192*f-i;
                float fade=Math.max(0,Math.min(1,Math.min((x-120)/35,(270-x)/24)));
                p.setColor(alpha(ICE,(int)(fade*(38-i)*5)));c.drawRect(x,55.5f,x+1,56.5f,p);
            }
            float sweep=(phase%12)*.7f;
            if(sweep<1){
                c.save();c.translate(11,21);c.scale(.87f,.94f);c.skew(-.23f,0);
                float x=sweep*240-30;
                p.setColor(Color.WHITE);p.setShader(new LinearGradient(x-28,0,x+28,0,new int[]{0x00ffffff,0xbfffffff,0x00ffffff},null,Shader.TileMode.CLAMP));
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);c.drawPath(logo,p);
                p.setShader(null);p.setStyle(Paint.Style.FILL);c.restore();
            }
            c.restore();
        }
    }
    static final class Meter extends SeekBar {
        final Paint p=new Paint(1);
        final int color;
        final float unit;
        Meter(Pad a,int tint){
            super(a);color=tint;unit=a.getResources().getDisplayMetrics().density;
            setBackground(null);setThumb(null);setProgressDrawable(null);
            setPadding(a.dp(12),0,a.dp(12),0);
        }
        protected synchronized void onDraw(Canvas c){
            c.save();c.translate(getPaddingLeft(),getHeight()/2f);c.scale(unit,unit);
            float w=(getWidth()-getPaddingLeft()-getPaddingRight())/unit;
            float x=w*getProgress()/getMax();
            p.setColor(alpha(color,40));c.drawRect(0,-8,x,8,p);
            for(int i=0;i<42;i++){
                float l=i*w/42;
                p.setColor(l<x?color:0xff363457);
                c.drawRoundRect(l,-5,l+w/42-1.7f,5,1,1,p);
            }
            p.setColor(alpha(color,58));c.drawRoundRect(x-12,-17,x+12,17,6,6,p);
            p.setColor(color);c.drawRoundRect(x-8,-14,x+8,14,4,4,p);
            p.setColor(0xff080a21);c.drawRoundRect(x-6,-12,x+6,12,3,3,p);
            p.setColor(0xffffffff);c.drawRoundRect(x-1,-7,x+1,7,1,1,p);
            c.restore();
        }
    }
}
