package dev.glide;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.bluetooth.BluetoothProfile.*;
import static android.Manifest.permission.*;

public class Pad extends Activity implements Motion.Output {
    // Mouse application, five buttons, relative X/Y, wheel and Consumer AC Pan.
    static final byte[] DESCRIPTOR = descriptor(
        "05 01 09 02 A1 01 09 01 A1 00 05 09 19 01 29 05 15 00 25 01 "+
        "95 05 75 01 81 02 95 01 75 03 81 03 05 01 09 30 09 31 09 38 "+
        "15 81 25 7F 75 08 95 03 81 06 05 0C 0A 38 02 95 01 81 06 C0 C0");
    static byte[] descriptor(String hex) {
        String[] parts=hex.split(" ");
        byte[] data=new byte[parts.length];
        for(int i=0;i<data.length;i++) data[i]=(byte)Integer.parseInt(parts[i],16);
        return data;
    }
    final Motion motion=new Motion(this);
    final Handler main=new Handler(Looper.getMainLooper());
    final int[] colors={0xff56e5ca,0xffffb354,0xff9abfff,0xffef97bc,0xffbfabff,0xffcdf480};
    FrameLayout root;
    Controls controls;
    int count;
    boolean faded, fadeQueued;
    long lastActivity;
    final Runnable fade=new Runnable(){
        public void run(){
            fadeQueued=false;
            if(!connected() || controls!=null || !prefs.getBoolean("fade",false))return;
            long remaining=15000-(SystemClock.uptimeMillis()-lastActivity);
            if(remaining>0)fadeQueued=main.postDelayed(this,remaining);
            else {faded=true;touch.invalidate();}
        }
    };
    void wake(){
        if(faded){faded=false;touch.invalidate();}
        if(controls!=null)return;
        lastActivity=SystemClock.uptimeMillis();
        if(!fadeQueued && prefs.getBoolean("fade",false))fadeQueued=main.postDelayed(fade,15000);
    }
    int color(int i){return prefs.getInt("color"+i,colors[i%colors.length]);}
    void addSlot(){
        int next=colors[count%colors.length];
        for(int candidate:colors){
            boolean used=false;
            for(int i=0;i<count;i++)if(color(i)==candidate){used=true;break;}
            if(!used){next=candidate;break;}
        }
        prefs.edit().putInt("color"+count,next).putInt("count",count+1).apply();
        count++;
    }
    void copySlot(SharedPreferences.Editor e,int from,int to){
        e.putString("mac"+to,address(from)).putInt("color"+to,color(from))
         .putFloat("speed"+to,prefs.getFloat("speed"+from,1.6f))
         .putFloat("scroll"+to,prefs.getFloat("scroll"+from,prefs.getFloat("scroll",1)));
    }
    void moveSlot(int from,int to){
        if(from<0 || from>=count || to<0 || to>=count || from==to)return;
        // Both reads use the original preferences. Apply the swap as a single edit.
        SharedPreferences.Editor e=prefs.edit();
        copySlot(e,from,to);copySlot(e,to,from);
        slot=Slots.afterSwap(slot,from,to);
        e.putInt("slot",slot).apply();
        loadSpeed();touch.invalidate();
    }
    String name(int i){
        String mac=address(i);
        if(mac.isEmpty())return "Empty slot";
        if(adapter!=null && allowed()){
            BluetoothDevice device=adapter.getRemoteDevice(mac);
            String n=Build.VERSION.SDK_INT>=30?device.getAlias():device.getName();
            if(n!=null && !n.trim().isEmpty())return n;
        }
        return "Device "+Slots.letter(i);
    }
    boolean sync(){return prefs.getBoolean("sync",false);}
    void loadSpeed(){
        motion.speed=prefs.getFloat(sync()?"sharedPointer":"speed"+slot,1.6f);
        motion.scroll=prefs.getFloat(sync()?"sharedScroll":"scroll"+slot,prefs.getFloat("scroll",1));
    }
    void setSync(boolean on){
        SharedPreferences.Editor e=prefs.edit().putBoolean("sync",on);
        if(on)e.putFloat("sharedPointer",motion.speed).putFloat("sharedScroll",motion.scroll);
        e.apply();loadSpeed();
    }
    void removeSlot(int i){
        boolean current=i==slot;
        if(current)neutral();
        SharedPreferences.Editor e=prefs.edit();
        for(int j=i;j<count-1;j++)copySlot(e,j+1,j);
        int last=count-1;
        e.remove("color"+last).remove("mac"+last).remove("speed"+last).remove("scroll"+last);
        count=Math.max(1,last);
        slot=Math.min(count-1,slot-(i<slot?1:0));
        e.putInt("count",count).putInt("slot",slot).apply();
        loadSpeed();
        if(current){
            live=null;pairing=false;
            say("Slot removed");
            if(ready)for(BluetoothDevice d:hid.getConnectedDevices())hid.disconnect(d);
            if(ready && hid.getConnectedDevices().isEmpty())connect();
        }else if(controls!=null)controls.refresh();
        touch.invalidate();
    }
    SharedPreferences prefs;
    BluetoothAdapter adapter;
    BluetoothHidDevice hid;
    BluetoothDevice live;
    Touch touch;
    String message="Starting Bluetooth…";
    int slot,buttons;
    boolean paused;
    boolean active,ready,binding,registering,pairing,boot;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    String address(int i){return prefs.getString("mac"+i,"");}
    boolean matches(BluetoothDevice d){return d!=null && d.getAddress().equals(address(slot));}
    boolean connected(){return ready && matches(live);}
    void immerse(){
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus) immerse(); else motion.cancel();
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("glide",0);
        paused=prefs.getBoolean("paused",false);
        slot=prefs.getInt("slot",0);
        count=prefs.getInt("count",2);
        loadSpeed();
        motion.navigation=prefs.getBoolean("navigation",true);
        motion.reverse=prefs.getBoolean("reverse",false);
        motion.acceleration=prefs.getBoolean("acceleration",true);
        adapter=getSystemService(BluetoothManager.class).getAdapter();
        touch=new Touch();
        root=new FrameLayout(this);root.addView(touch);setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immerse();
        boot=true;
    }
    boolean allowed(){
        return Build.VERSION.SDK_INT<31 || (checkSelfPermission(BLUETOOTH_CONNECT)==0 &&
            checkSelfPermission(BLUETOOTH_ADVERTISE)==0);
    }
    protected void onStart(){
        super.onStart(); active=true;
        if(boot && !allowed()) requestPermissions(new String[]{BLUETOOTH_CONNECT,BLUETOOTH_ADVERTISE},1);
        boot=false;
        if(paused || address(slot).isEmpty()) settings();
    }
    protected void onResume(){super.onResume(); init();}
    public void onRequestPermissionsResult(int request,String[] p,int[] result){
        super.onRequestPermissionsResult(request,p,result); init();
    }
    void init(){
        if(!active)return;
        if(adapter==null){say("Bluetooth unavailable");return;}
        if(!allowed()){say("Allow Nearby devices, then retry");return;}
        if(!adapter.isEnabled()){say("Turn Bluetooth on, then retry");return;}
        if(hid==null && !binding){
            say("Starting Bluetooth mouse…");
            binding=adapter.getProfileProxy(this,service,HID_DEVICE);
            if(!binding) say("Bluetooth HID device profile unavailable");
            else main.postDelayed(()->{if(active && hid==null){binding=false;say("No HID service response. Check phone support and retry.");}},6000);
        } else if(hid!=null && !ready && !registering){
            registering=hid.registerApp(new BluetoothHidDeviceAppSdpSettings(
                "Glide","Wireless mouse","Glide",BluetoothHidDevice.SUBCLASS1_MOUSE,DESCRIPTOR),
                null,null,getMainExecutor(),callback);
            if(!registering)say("Mouse unavailable. Close other Bluetooth mouse apps and retry.");
            else main.postDelayed(()->{if(registering && !ready){registering=false;say("Mouse registration timed out. Retry.");}},5000);
        }
    }
    final BluetoothProfile.ServiceListener service=new BluetoothProfile.ServiceListener(){
        public void onServiceConnected(int profile,BluetoothProfile proxy){
            binding=false;
            if(!active || (hid!=null && hid!=proxy)){adapter.closeProfileProxy(profile,proxy);return;}
            hid=(BluetoothHidDevice)proxy; init();
        }
        public void onServiceDisconnected(int profile){
            binding=registering=ready=false; hid=null; live=null;
            motion.cancel(); say("Bluetooth stopped. Open Settings.");
        }
    };
    void neutral(){
        motion.cancel();
        if(connected())report(0,0,0,0,0);
        buttons=0;
    }
    protected void onStop(){
        active=false;
        main.removeCallbacksAndMessages(null);fadeQueued=false;
        if(hid!=null){
            if(allowed()){
                neutral();
                if(live!=null)hid.disconnect(live);
                if(ready || registering)hid.unregisterApp();
            }
            adapter.closeProfileProxy(HID_DEVICE,hid);
        }
        ready=registering=false; live=null; hid=null;
        super.onStop();
    }
    final BluetoothHidDevice.Callback callback=new BluetoothHidDevice.Callback(){
        public void onAppStatusChanged(BluetoothDevice d,boolean ok){
            if(hid==null || !active)return;
            registering=false; ready=ok;
            if(!ok){live=null;motion.cancel();say("Mouse registration ended. Open Settings.");return;}
            connect();
        }
        public void onConnectionStateChanged(BluetoothDevice d,int state){
            if(!active || !ready)return;
            if(paused && !pairing){
                if(state==STATE_CONNECTED)hid.disconnect(d);
                if(state==STATE_DISCONNECTED)say("Disconnected · choose Connect to resume");
                return;
            }
            if(state==STATE_CONNECTED){
                if(matches(d) && !pairing) confirm(d);
                else if(!pairing) hid.disconnect(d);
                else say("Paired? Tap a laptop’s Assign button.");
            } else if(state==STATE_DISCONNECTED){
                if(d.equals(live)){live=null; motion.cancel();buttons=0;}
                if(connected())return;
                if(pairing)say("Pair on the Mac, then assign a slot.");
                else if(!matches(d) && live==null)connect();
                else if(matches(d) && live==null)say("Disconnected · connect in Settings");
            }
        }
        public void onGetReport(BluetoothDevice d,byte type,byte id,int size){
            if(hid==null || !ready)return;
            if(type==BluetoothHidDevice.REPORT_TYPE_INPUT && id==0)
                hid.replyReport(d,type,id,new byte[]{(byte)(matches(d)?buttons:0),0,0,0,0});
            else hid.reportError(d,BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
        }
    };
    void confirm(BluetoothDevice d){
        boolean changed=!d.equals(live);
        live=d; say("Connected to "+name(slot));
        if(changed){
            motion.cancel();report(0,0,0,0,0);
            if(prefs.getBoolean("buzz",true)){
                Vibrator v=getSystemService(Vibrator.class);
                if(v!=null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(
                    pulses(slot+1),-1));
            }
        }
    }
    void disconnect(){
        if(!connected())return;
        BluetoothDevice target=live;
        neutral();
        paused=true;
        prefs.edit().putBoolean("paused",true).apply();
        live=null;
        say("Disconnecting…");
        hid.disconnect(target);
        main.postDelayed(()->{
            if(!paused || !ready || pairing || !matches(target))return;
            if(hid.getConnectionState(target)==STATE_DISCONNECTED){
                say("Disconnected · choose Connect to resume");
            }else{
                say("Input paused · Bluetooth is still disconnecting");
                hid.disconnect(target);
            }
        },2500);
    }
    void connect(){
        if(!ready){init();return;}
        if(!allowed() || !adapter.isEnabled()){init();return;}
        if(pairing){say("Pair on the Mac, then assign a slot.");return;}
        if(paused){
            for(BluetoothDevice d:hid.getConnectedDevices())hid.disconnect(d);
            say("Disconnected · choose Connect to resume");return;
        }
        for(BluetoothDevice d:hid.getConnectedDevices()){
            if(matches(d)){confirm(d);return;}
            say("Disconnecting previous device…");
            if(!hid.disconnect(d))say("Could not disconnect. Open Settings.");
            return;
        }
        if(address(slot).isEmpty()){say("Assign a paired Mac to start");return;}
        BluetoothDevice target=adapter.getRemoteDevice(address(slot));
        if(target.getBondState()!=BluetoothDevice.BOND_BONDED){say("Pair this Mac again and assign it");return;}
        say("Connecting to "+name(slot)+"…");
        if(hid.getConnectionState(target)==STATE_DISCONNECTED && !hid.connect(target))
            say("Connection failed · select a device to reconnect");
        main.postDelayed(()->{
            if(ready && !paused && !pairing && matches(target) && !connected()){
                if(hid.getConnectionState(target)==STATE_CONNECTED)confirm(target);
                else say("No connection yet. Try connecting from the Mac.");
            }
        },9000);
    }
    void choose(int i,String mac){
        neutral();live=null;pairing=false;
        slot=i;paused=false;
        prefs.edit().putBoolean("paused",false).putInt("slot",i).putString("mac"+i,mac).apply();
        loadSpeed();
        say("Selecting "+name(slot));connect();
    }
    static long[] pulses(int n){
        long[] a=new long[n*2];
        for(int i=1;i<a.length;i++)a[i]=i%2==1?65:105;
        return a;
    }
    public void swap(int direction){
        for(int k=1;k<count;k++){
            int i=(slot+count+direction*k)%count;
            if(!address(i).isEmpty()){choose(i,address(i));return;}
        }
        settings();
    }
    final byte[] packet=new byte[5];
    public void report(int b,int x,int y,int w,int p){
        if(!connected())return;
        buttons=b;
        // Main thread only. The Bluetooth service receives a parcelled copy.
        packet[0]=(byte)b;packet[1]=(byte)x;packet[2]=(byte)y;packet[3]=(byte)w;packet[4]=(byte)p;
        if(!hid.sendReport(live,0,packet)){
            live=null;buttons=0;say("Report failed · reconnect in Settings");
        }
    }
    void say(String s){
        message=s;wake();touch.invalidate();
        if(controls!=null)controls.refresh();
    }
    void recover(){
        if(!allowed())requestPermissions(new String[]{BLUETOOTH_CONNECT,BLUETOOTH_ADVERTISE},1);
        else if(adapter!=null && !adapter.isEnabled())startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
        else {pairing=false;connect();}
    }
    void pair(){
        if(!ready){init();return;}
        neutral();pairing=true;
        for(BluetoothDevice d:hid.getConnectedDevices())hid.disconnect(d);
        live=null;say("Find this phone on the Mac, pair, then assign a slot.");
        try{startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120));}
        catch(ActivityNotFoundException e){pairing=false;say("Use Android Bluetooth settings to pair.");}
    }
    public void settings(){
        if(controls!=null)return;
        motion.cancel();wake();
        controls=new Controls(this);
        root.addView(controls);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,back);
        touch.invalidate();
    }
    void closeSettings(){
        if(controls==null)return;
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        root.removeView(controls);controls=null;immerse();wake();touch.invalidate();
        if(pairing){pairing=false;connect();}
    }
    final android.window.OnBackInvokedCallback back=()->{if(controls!=null)controls.back();};
    final class Touch extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        int fingers;
        final Runnable hold=()->motion.hold(fingers);
        Touch(){super(Pad.this);setBackgroundColor(Color.BLACK);}
        protected void onDraw(Canvas canvas){
            if(faded || controls!=null)return;
            int w=getWidth(),h=getHeight();
            if(connected() && prefs.getBoolean("border",true)){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(color(slot));
                canvas.drawRoundRect(dp(2),dp(2),w-dp(2),h-dp(2),dp(24),dp(24),paint);
            }
            paint.setStyle(Paint.Style.FILL);paint.setColor(0xff9ca7ac);
            for(int i=-1;i<=1;i++)canvas.drawCircle(w-dp(36)+i*dp(8),h-dp(40),dp(2),paint);
            if(!connected()){
                paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(14));
                while(paint.measureText(message)>w-dp(32) && paint.getTextSize()>dp(9))paint.setTextSize(paint.getTextSize()-1);
                canvas.drawText(message,w/2,h/2,paint);
                canvas.drawText("Tap ••• for settings",w/2,h/2+dp(28),paint);
            }
        }
        boolean corner;
        public boolean onTouchEvent(MotionEvent e){
            wake();
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN)corner=e.getX()>getWidth()-dp(68) && e.getY()>getHeight()-dp(72);
            if(corner){
                if(action==MotionEvent.ACTION_UP && e.getX()>getWidth()-dp(68) && e.getY()>getHeight()-dp(72))settings();
                return true;
            }
            int skip=action==MotionEvent.ACTION_POINTER_UP?e.getActionIndex():-1;
            fingers=e.getPointerCount()-(skip<0?0:1);
            float x=0,y=0;
            for(int i=0;i<e.getPointerCount();i++)if(i!=skip){x+=e.getX(i);y+=e.getY(i);}
            x/=fingers*getResources().getDisplayMetrics().density;
            y/=fingers*getResources().getDisplayMetrics().density;
            if(action!=MotionEvent.ACTION_MOVE)removeCallbacks(hold);
            switch(action){
                case MotionEvent.ACTION_DOWN:motion.begin(x,y,e.getEventTime());break;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_POINTER_UP:
                    motion.rebase(fingers,x,y);if(fingers==3)postDelayed(hold,550);break;
                case MotionEvent.ACTION_MOVE:motion.move(fingers,x,y);break;
                case MotionEvent.ACTION_UP:motion.end(e.getEventTime());break;
                case MotionEvent.ACTION_CANCEL:motion.cancel();break;
            }
            return true;
        }
    }
}
