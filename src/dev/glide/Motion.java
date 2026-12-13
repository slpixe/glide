package dev.glide;

// All coordinates are in density-independent pixels. Rebase at every finger change.
final class Motion {
    interface Output {
        void report(int buttons,int x,int y,int wheel,int pan);
        void swap(int direction);
        void settings();
    }
    final Output out;
    Motion(Output output) { out=output; }
    float speed=1.6f, scroll=1;
    boolean reverse, acceleration=true, navigation=true;
    private int axis, pendingButton;
    private static final int HORIZONTAL=1, VERTICAL=2, BACK=8, FORWARD=16;
    private float x,y,startX,startY,rx,ry,distance,lastX,lastY;
    private long start,lastTap=-1000;
    private int peak;
    private boolean held,done,second;

    void begin(float a,float b,long now) {
        second=now-lastTap<320 && Math.hypot(a-lastX,b-lastY)<40;
        lastTap=-1000;
        axis=pendingButton=0; peak=1; start=now; done=false; distance=0;
        rebase(1,a,b);
    }
    void rebase(int count,float a,float b) {
        if(count>1 && held) { release(); done=true; }
        if(count>peak) { axis=pendingButton=0;peak=count; distance=0; }
        startX=x=a; startY=y=b; rx=ry=0;
    }
    void hold(int count) {
        if(!done && count==3 && peak==3 && distance<12) {
            done=true; out.settings();
        }
    }
    void move(int count,float a,float b) {
        if(done || count!=peak) return;
        float dx=a-x,dy=b-y;
        distance=Math.max(distance,(float)Math.hypot(a-startX,b-startY));
        if(count==3 && Math.abs(a-startX)>75 && Math.abs(a-startX)>1.6*Math.abs(b-startY)) {
            done=true; out.swap(a>startX?1:-1); return;
        }
        if(count>2 || distance< (count==1?4:7)) return;
        if(count==2 && navigation){
            float sx=a-startX,sy=b-startY;
            if(axis==0){
                if(distance<12)return;
                axis=Math.abs(sx)>1.8f*Math.abs(sy)?HORIZONTAL:VERTICAL;
            }
            if(axis==HORIZONTAL){
                // Commit on lift so a late third finger can still switch devices.
                if(pendingButton==0 && Math.abs(sx)>=72 && Math.abs(sx)>1.8f*Math.abs(sy))
                    pendingButton=sx<0?BACK:FORWARD;
                return;
            }
            dx=0;
        }
        x=a; y=b;
        if(count==1 && second && !held) {
            held=true; out.report(1,0,0,0,0);
        }
        double gain=count==1 ? speed*(acceleration?Math.min(2.25,0.74+Math.hypot(dx,dy)/25):1)
                              : scroll*(reverse?-1:1)/16;
        rx+=dx*gain; ry+=dy*gain;
        int ix=(int)rx,iy=(int)ry;
        rx-=ix; ry-=iy;
        while(ix!=0 || iy!=0) {
            int u=limit(ix),v=limit(iy);
            if(count==1) out.report(held?1:0,u,v,0,0);
            else out.report(0,0,0,-v,u);
            ix-=u; iy-=v;
        }
    }
    static int limit(int n) { return Math.max(-127,Math.min(127,n)); }
    void end(long now) {
        if(!done && peak==2 && pendingButton!=0){
            out.report(pendingButton,0,0,0,0);
            out.report(0,0,0,0,0);
        }else if(!done && !held && peak<=3 && distance<(peak==1?4:7) && now-start<300) {
            out.report(1<<(peak-1),0,0,0,0);
            out.report(0,0,0,0,0);
            if(peak==1 && !second) {lastTap=now; lastX=x; lastY=y;}
        }
        release(); done=true;
    }
    private void release() { if(held) out.report(0,0,0,0,0); held=false; }
    void cancel() { release(); lastTap=-1000; done=true; }
}
