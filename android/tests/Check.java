package com.slpixe.glide;
import static android.content.pm.ActivityInfo.*;

class Check implements Motion.Output {
    int buttons,x,y,w,p,taps,swap,settings,releases;
    public void report(int b,int u,int v,int a,int h) {
        assert Math.abs(u)<=127 && Math.abs(v)<=127;
        if (b!=0 && b!=buttons) taps+=b;
        if (buttons == 1 && b == 0) releases++;
        buttons=b; x+=u; y+=v; w+=a; p+=h;
    }
    public void swap(int direction){swap+=direction;}
    public void settings(){settings++;}
    private static void wifiChecks() {
        for (String ip : new String[]{"192.168.1.44","10.20.33.140","172.16.1.9","172.31.1.8",
                                     "100.64.0.1","100.127.255.254"}) {
            var address = WifiLink.Companion.address(ip);
            assert address != null;
            assert WifiLink.Companion.tunnel(address) == ip.startsWith("100.");
        }
        for (String ip : new String[]{"localhost","127.0.0.1","::1","10.0.0.256","10.0.1", "10.08.0.1",
                                     "172.15.255.255","172.32.0.1","8.8.8.8","0.0.0.0","100.63.255.255",
                                     "100.128.0.1","100.100.100.100","100.100.0.1","100.115.92.1","100.115.93.1"}) {
            assert WifiLink.Companion.address(ip) == null;
        }
        byte[] phone = new byte[32], mac = new byte[32], pin = new byte[32];
        for (int i=0;i<32;i++) {
            phone[i]=(byte)i; mac[i]=(byte)(i+32); pin[i]=(byte)(i+64);
        }
        assert WifiLink.Companion.code(phone,mac,pin).equals("5828 4275");
        byte[] commitment = WifiLink.Companion.commitment(phone,pin);
        assert java.util.HexFormat.of().formatHex(commitment)
            .equals("9f1f0f1e347608d46b92092abeb385c0f61e6b0438758043ea44c8a7422ade11");
        pin[1]++;
        assert !java.util.Arrays.equals(commitment, WifiLink.Companion.commitment(phone,pin));
    }

    public static void main(String[] args) {
        wifiChecks();
        var rotation = PadOrientation.INSTANCE;
        // Android ActivityInfo constants are inlined in Kotlin. JVM tests run without Android.
        assert rotation.request(PadOrientation.SYSTEM)==SCREEN_ORIENTATION_UNSPECIFIED;
        assert rotation.request(0)==SCREEN_ORIENTATION_PORTRAIT;
        assert rotation.request(90)==SCREEN_ORIENTATION_LANDSCAPE;
        assert rotation.request(180)==SCREEN_ORIENTATION_REVERSE_PORTRAIT;
        assert rotation.request(270)==SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
        assert rotation.request(42)==SCREEN_ORIENTATION_UNSPECIFIED;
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
        m.navigation=false;
        m.begin(0,0,500);m.rebase(2,50,50);m.move(2,82,2);m.move(1,95,2);m.end(600);
        assert c.w==3 && c.p==2 && c.x==-486 && c.taps==8;
        m.begin(0,0,650);m.rebase(3,0,0);m.move(3,100,4);m.hold(3);m.end(770);
        assert c.swap==1 && c.settings==0;
        m.begin(0,0,800);m.rebase(3,100,0);m.move(3,0,0);m.end(890);assert c.swap==0;
        m.begin(0,0,900);m.rebase(3,0,0);m.hold(3);m.end(1600);
        assert c.settings==1 && c.taps==8;
        Check nav=new Check();Motion n=new Motion(nav);
        assert n.navigation;
        for(int dir:new int[]{-1,1}){
            n.begin(0,0,2000);n.rebase(2,0,0);n.move(2,dir*95,5);n.move(2,dir*290,6);
            assert nav.buttons==0;
            n.rebase(1,0,0);n.end(2200);
            assert nav.buttons==0 && nav.taps==(dir<0?8:24) && nav.w==0 && nav.p==0;
        }
        n.begin(0,0,2300);n.rebase(2,0,0);n.move(2,60,1);n.end(2450);
        n.begin(0,0,2500);n.rebase(2,0,0);n.move(2,8,32);n.move(2,160,48);n.end(2700);
        assert nav.taps==24 && nav.w==-3 && nav.p==0;
        n.begin(0,0,2800);n.rebase(2,0,0);n.move(2,-99,3);n.cancel();n.end(2900);
        n.begin(0,0,3000);n.rebase(2,0,0);n.move(2,90,4);n.rebase(3,0,0);n.move(3,95,1);n.end(3250);
        assert nav.swap==1 && nav.taps==24;
        Check drag = new Check();
        Motion d = new Motion(drag);
        d.acceleration = false;
        d.speed = 1;
        d.begin(10,10,4000); d.end(4050);
        d.begin(10,10,4100); d.move(1,310,610);
        for (int i = 1; i <= 8; i++) {
            assert d.getDragging() && drag.buttons == 1 && drag.releases == 1;
            d.rebase(2,160,310);
            d.move(2,10,10);
            d.rebase(1,10,10);
            assert drag.x == 300*i && drag.y == 600*i;
            d.move(1,11,11);
            assert drag.x == 300*i+1 && drag.y == 600*i+1;
            d.move(1,310,610);
        }
        d.end(9000);
        assert drag.x == 2700 && drag.y == 5400 && drag.buttons == 0;
        assert drag.releases == 2 && drag.taps == 2 && drag.w == 0 && drag.p == 0;
        d.begin(10,10,10000); d.end(10050);
        d.begin(10,10,10100); d.move(1,90,90); d.rebase(2,45,45);
        d.cancel(); d.end(10300);
        assert !d.getDragging() && drag.buttons == 0 && drag.releases == 4;
        Trial trial = new Trial(0, 3000000);
        for (int i=0; i<100; i++) {
            trial.move(i*10);
            trial.submitted(i*10+(i<94 ? 2 : 7));
        }
        trial.submitted(999);
        trial.move(1200); trial.submitted(1201);
        String result = trial.result(600000, 2987500);
        assert result.contains("102 movement reports") && result.contains("peak 101/s");
        assert result.contains("median 2 ms") && result.contains("p95 7 ms");
        assert result.contains("12.5 mAh");
        assert new Trial(0,-1).result(600000,100).contains("unavailable");
        assert new Trial(0,100).result(20,99).contains("No movement samples");
        System.out.println("Gesture, diagnostics, pairing and network address checks passed");
    }
}
