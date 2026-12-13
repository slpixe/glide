package dev.glide;
class Check implements Motion.Output {
    int buttons,x,y,w,p,taps,swap,settings;
    public void report(int b,int u,int v,int a,int h) {
        assert Math.abs(u)<=127 && Math.abs(v)<=127;
        if (b!=0 && b!=buttons) taps+=b;
        buttons=b; x+=u; y+=v; w+=a; p+=h;
    }
    public void swap(int direction){swap+=direction;}
    public void settings(){settings++;}
    public static void main(String[] args) {
        assert Slots.letter(0).equals("A") && Slots.letter(1).equals("B");
        assert Slots.letter(25).equals("Z") && Slots.letter(26).equals("AA") && Slots.letter(52).equals("BA");
        assert Slots.afterSwap(0,0,1)==1 && Slots.afterSwap(1,0,1)==0 && Slots.afterSwap(2,0,1)==2;
        Check c=new Check(); Motion m=new Motion(c);
        m.acceleration=false; m.speed=1;
        m.begin(0,0,1); m.move(1,-500,305); m.end(60);
        assert c.x==-500 && c.y==305 && c.taps==0;
        m.begin(0,0,100); m.end(130);
        m.begin(1,0,180); m.move(1,15,0); assert c.buttons==1;
        m.cancel(); assert c.buttons==0 && c.taps==2;
        for(int i=2;i<=3;i++){m.begin(0,0,400);m.rebase(i,80,40);m.end(490);}
        assert c.taps==8;
        m.begin(0,0,500);m.rebase(2,50,50);m.move(2,82,2);m.move(1,95,2);m.end(600);
        assert c.w==3 && c.p==2 && c.x==-486 && c.taps==8;
        m.begin(0,0,650);m.rebase(3,0,0);m.move(3,100,4);m.hold(3);m.end(770);
        assert c.swap==1 && c.settings==0;
        m.begin(0,0,800);m.rebase(3,100,0);m.move(3,0,0);m.end(890);assert c.swap==0;
        m.begin(0,0,900);m.rebase(3,0,0);m.hold(3);m.end(1600);
        assert c.settings==1 && c.taps==8;
        System.out.println("Gesture checks passed");
    }
}
