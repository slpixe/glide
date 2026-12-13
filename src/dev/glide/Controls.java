package dev.glide;

import android.bluetooth.*;
import static dev.glide.Neon.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.content.res.ColorStateList;
import android.text.TextUtils;

final class Controls extends FrameLayout {
    static final int WHITE=0xffeffaff, MUTED=0xffb6b5db, BG=0xff09091b, CARD=0xff171634, MID=0xff312655, RED=0xffff779e;
    final Pad a;
    final ScrollView scroll;
    final LinearLayout body, header;
    int accent, expanded=-1, picker=-1, deleting=-1;
    boolean guide,reordering;
    final TextView[] tabButtons=new TextView[2];
    int activeTab=-1;
    boolean hadLights,hadOverride;
    Controls(Pad pad){
        super(pad);a=pad;setClickable(true);
        scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout page=new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);addView(page);
        header=block(page,false,0,0,0);
        header.setPadding(d(18),d(24),d(18),d(8));
        body.setPadding(d(18),0,d(18),d(28));
        scroll.addView(body);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page.setPadding(0,0,0,d(16));
        refresh();

    }
    Skyline skyline;
    int d(int n){return a.dp(n);}
    GradientDrawable shape(int color,int radius,int stroke){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(d(radius));
        if(stroke!=0)g.setStroke(d(1),stroke);
        return g;
    }
    int tint(int c){return Color.rgb(15+Color.red(c)/10,18+Color.green(c)/10,22+Color.blue(c)/10);}
    void click(View v,Runnable task){
        v.setOnClickListener(b->task.run());
        v.setFocusable(true);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x32ffffff),null,shape(WHITE,14,0)));
    }
    LinearLayout block(LinearLayout parent,boolean horizontal,int top,int bg,int pad){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(d(pad),d(pad),d(pad),d(pad));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=d(top);parent.addView(l,lp);
        if(bg!=0)l.setBackground(new Panel(a,bg,0xff4a427c,false));
        return l;
    }
    TextView text(LinearLayout parent,String s,int size,int color,boolean strong){
        TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create(strong?"sans-serif-medium":"sans-serif",0));
        v.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(v,new LinearLayout.LayoutParams(-2,-2));return v;
    }
    void grow(View v){ LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)v.getLayoutParams();lp.width=0;lp.weight=1; }
    TextView action(LinearLayout l,String s,int color,int bg,Runnable task){
        TextView t=text(l,s,15,color,true);t.setGravity(Gravity.CENTER);
        t.setMinHeight(d(46));t.setPadding(d(13),d(6),d(13),d(6));
        if(bg!=0)t.setBackground(shape(bg,6,0));
        click(t,task);return t;
    }
    void wide(TextView t){t.getLayoutParams().width=-1;}
    void section(String s){
        LinearLayout l=block(body,true,11,0,0);
        TextView mark=text(l,"/// ",16,PINK,true);mark.setLetterSpacing(.05f);
        TextView t=text(l,s,13,WHITE,true);t.setLetterSpacing(.15f);
        View rule=new View(a);rule.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff7342a0,0xff291e51}));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,d(1),1);lp.leftMargin=d(10);l.addView(rule,lp);
    }
    void buildHeader(){
        FrameLayout top=new FrameLayout(a);
        header.addView(top,new LinearLayout.LayoutParams(-1,d(82)));
        skyline=new Skyline(a);
        top.addView(skyline);
        TextView done=new TextView(a);done.setText("DONE");done.setTextColor(ICE);
        done.setGravity(Gravity.CENTER);done.setTextSize(13);done.setLetterSpacing(.1f);
        done.setTypeface(Typeface.create("sans-serif-medium",0));
        done.setBackground(new Panel(a,0xdb092337,ICE,true));
        click(done,a::closeSettings);
        top.addView(done,new FrameLayout.LayoutParams(d(74),d(48),Gravity.END|Gravity.CENTER_VERTICAL));
        LinearLayout tabs=block(header,true,3,0,0);
        for(int i=0;i<2;i++){
            boolean gestures=i==1;
            TextView t=action(tabs,gestures?"GESTURES":"SETTINGS",MUTED,0,()->tab(gestures));
            t.setTextSize(13);t.setLetterSpacing(.14f);grow(t);
            if(i==1)((LinearLayout.LayoutParams)t.getLayoutParams()).leftMargin=d(6);
            tabButtons[i]=t;
        }
    }
    void updateHeader(boolean lights,boolean override){
        if(skyline==null)buildHeader();
        int target=guide?1:0;
        if(target==activeTab && lights==hadLights && override==hadOverride)return;
        activeTab=target;hadLights=lights;hadOverride=override;
        for(int i=0;i<2;i++){
            boolean active=i==target;
            int hue=i==1?PINK:ICE;
            tabButtons[i].setTextColor(active?hue:MUTED);
            Panel tile=new Panel(a,active?tint(hue):CARD,active?hue:0xff443872,active);
            tabButtons[i].setBackground(tile);
            if(active)skyline.tab=tile;
        }
        skyline.animateLights(lights,override);
    }
    void refresh(){
        accent=a.color(a.slot);
        frame=shape(BG,25,0);setBorder(accent);
        setBackground(frame);
        body.removeAllViews();
        boolean lights=a.prefs.getBoolean("lights",true);
        boolean override=a.prefs.getBoolean("forceLights",false);
        updateHeader(lights,override);
        if(guide){gestures();return;}
        if(editing>=0){new ColourEditor();return;}
        if(picker>=0){devices();return;}
        if(!a.connected()){
            TextView status=text(body,a.message,14,MUTED,false);
            status.setPadding(d(4),d(14),0,0);
            if(!a.ready)wide(action(body,"Check Bluetooth",accent,0,a::recover));
        }
        section(reordering?"ORDER & COLOUR":"DEVICES");
        for(int i=0;i<a.count;i++)slot(i);
        if(reordering){
            text(body,a.count>1?"Tap a device to change its colour. The arrows save the new order immediately.":"Tap the device to change its colour.",14,MUTED,false).setPadding(d(4),d(10),d(4),d(6));
            wide(action(body,"Back to devices",ICE,0,()->{reordering=false;refresh();}));
        }else{
            LinearLayout tools=block(body,true,1,0,0);
            grow(action(tools,"＋  Add slot",accent,0,()->{
                a.addSlot();expanded=a.count-1;deleting=-1;refresh();
            }));
            grow(action(tools,"Order & colour",ICE,0,()->{
                expanded=deleting=-1;reordering=true;refresh();
            }));
        }
        section("MOTION");
        LinearLayout card=block(body,false,6,CARD,16);
        text(card,a.sync()?"All devices":"Slot "+Slots.letter(a.slot)+"   ·   "+a.name(a.slot),16,accent,true);
        slider(card,true);slider(card,false);
        toggle(card,"Sync speeds across devices","sync",false);
        text(card,a.sync()?"Turn off to restore individual speeds.":"Starts with the selected slot’s speeds.",13,MUTED,false);
        section("PREFERENCES");
        LinearLayout opts=block(body,false,6,CARD,14);
        toggle(opts,"Pointer acceleration","acceleration",true);
        toggle(opts,"Two-finger navigation","navigation",true);
        text(opts,"Swipe left for Back or right for Forward. Turn off for horizontal scrolling.",13,MUTED,false);
        toggle(opts,"Reverse scrolling","reverse",false);
        toggle(opts,"Connection buzzes","buzz",true);
        toggle(opts,"Coloured border","border",true);
        toggle(opts,"Ambient lights in Settings","lights",true);
        if(lights && (override || !android.animation.ValueAnimator.areAnimatorsEnabled())){
            text(opts,override?"Only these lights can run with Android animations off.":"Android has paused the lights because animations are off.",13,MUTED,false);
            toggle(opts,"Allow lights with reduced motion","forceLights",false);
        }
        toggle(opts,"Fade after 15 seconds","fade",false);
        text(opts,"Hides the border and dots until you touch the pad. The screen stays awake.",13,MUTED,false);
    }
    int editing=-1, draft, previousY;
    GradientDrawable frame;
    void setBorder(int hue){
        frame.setStroke(a.connected() && a.prefs.getBoolean("border",true)?d(3):0,hue);
    }
    void editColour(int i){
        editing=i;draft=a.color(i);previousY=scroll.getScrollY();
        refresh();scroll.scrollTo(0,0);
    }
    void finishColour(boolean save){
        if(save){
            a.prefs.edit().putInt("color"+editing,draft).apply();
            a.touch.invalidate();
        }
        editing=-1;refresh();scroll.post(()->scroll.scrollTo(0,previousY));
    }
    static final int[] SWATCHES={
        0xff56e5ca,0xff30f5ff,0xff9abfff,0xffbfabff,0xffff50c8,0xffef97bc,
        0xffff737c,0xffffb354,0xffffe45b,0xffcdf480,0xff50ff91,0xfff4f7ff
    };
    static final String[] NAMES={"Teal","Cyan","Blue","Violet","Magenta","Rose",
        "Coral","Amber","Yellow","Lime","Green","Ice white"};
    final class ColourEditor {
        final float[] hsv=new float[3];
        final TextView[] chips=new TextView[SWATCHES.length];
        final LinearLayout preview;
        final TextView badge,hex,save;
        final Spectrum hue,saturation;
        ColourEditor(){
            Color.colorToHSV(draft,hsv);
            section("SLOT COLOUR");
            preview=block(body,true,6,0,15);
            badge=text(preview,Slots.letter(editing),18,WHITE,true);
            badge.setGravity(Gravity.CENTER);badge.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
            badge.setLayoutParams(new LinearLayout.LayoutParams(d(42),d(42)));
            TextView name=text(preview,a.name(editing),17,WHITE,true);grow(name);
            name.setPadding(d(12),0,d(4),0);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
            hex=text(preview,"",14,WHITE,true);hex.setTypeface(Typeface.MONOSPACE);
            section("PRESETS");
            LinearLayout row=null;
            for(int i=0;i<SWATCHES.length;i++){
                final int index=i;
                if(i%6==0)row=block(body,true,5,0,0);
                TextView chip=chips[i]=text(row,"",18,BG,true);
                chip.setContentDescription(NAMES[i]);chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,d(48),1);
                if(i%6!=0)lp.leftMargin=d(7);
                chip.setLayoutParams(lp);chip.setBackground(shape(SWATCHES[i],8,0));
                click(chip,()->{
                    draft=SWATCHES[index];Color.colorToHSV(draft,hsv);
                    hueSync();
                });
            }
            section("CUSTOM");
            LinearLayout box=block(body,false,6,CARD,14);
            hue=bar(box,"Hue",true);
            saturation=bar(box,"Saturation",false);
            LinearLayout buttons=block(body,true,14,0,0);
            TextView cancel=action(buttons,"Cancel",MUTED,0,()->finishColour(false));
            cancel.setBackground(new Panel(a,CARD,MUTED,false));grow(cancel);
            save=action(buttons,"Save colour",ICE,0,()->finishColour(true));grow(save);
            ((LinearLayout.LayoutParams)save.getLayoutParams()).leftMargin=d(10);
            hueSync();
        }
        void hueSync(){
            float[] limit=new float[3];
            Color.colorToHSV(bright(hsv[0],1),limit);
            hsv[1]=Math.min(1,hsv[1]/limit[1]);
            hue.setProgress(Math.round(hsv[0]));saturation.setProgress(Math.round(hsv[1]*100));paint();
        }
        Spectrum bar(LinearLayout box,String title,boolean rainbow){
            text(box,title,15,WHITE,false);
            Spectrum b=new Spectrum(rainbow);b.setContentDescription(title);
            box.addView(b,new LinearLayout.LayoutParams(-1,d(54)));
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
                public void onProgressChanged(SeekBar s,int value,boolean user){
                    if(!user)return;
                    if(rainbow)hsv[0]=value;else hsv[1]=value/100f;
                    draft=bright(hsv[0],hsv[1]);paint();
                }
            });
            return b;
        }
        // Keep text and switch outlines readable against the dark panels.
        int bright(float angle,float amount){
            float[] v={angle,1f,1f};
            int rgb=Color.HSVToColor(v);
            while(Color.luminance(rgb)<.34f && v[1]>.01f){
                v[1]-=.01f;rgb=Color.HSVToColor(v);
            }
            v[1]*=amount;
            return Color.HSVToColor(v);
        }
        void paint(){
            preview.setBackground(new Panel(a,tint(draft),draft,true));
            badge.setBackground(new Panel(a,BG,draft,true));badge.setTextColor(draft);
            hex.setText(String.format(java.util.Locale.ROOT,"#%06X",draft&0xffffff));hex.setTextColor(draft);
            for(int i=0;i<chips.length;i++){
                chips[i].setSelected(draft==SWATCHES[i]);chips[i].setText(draft==SWATCHES[i]?"✓":"");
            }
            save.setBackground(new Panel(a,tint(draft),draft,true));save.setTextColor(draft);
            hue.invalidate();saturation.invalidate();
            if(editing==a.slot)setBorder(draft);
        }
        final class Spectrum extends SeekBar {
            final boolean rainbow;
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            Spectrum(boolean full){
                super(a);rainbow=full;setMax(full?360:100);
                setPadding(d(12),0,d(12),0);setThumb(null);setBackground(null);setProgressDrawable(null);
            }
            protected synchronized void onDraw(Canvas c){
                float left=getPaddingLeft(), right=getWidth()-getPaddingRight(),y=getHeight()/2f;
                if(right<=left)return;
                int[] colours=rainbow?new int[]{bright(0,1),bright(60,1),bright(120,1),bright(180,1),bright(240,1),bright(300,1),bright(360,1)}:
                    new int[]{Color.WHITE,bright(hsv[0],1)};
                p.setShader(new LinearGradient(left,0,right,0,colours,null,Shader.TileMode.CLAMP));
                c.drawRoundRect(left-d(6),y-d(7),right+d(6),y+d(7),d(5),d(5),p);
                p.setShader(null);
                float x=left+(right-left)*getProgress()/getMax();
                p.setColor(WHITE);c.drawCircle(x,y,d(12),p);
                p.setColor(BG);c.drawCircle(x,y,d(10),p);
                p.setColor(draft);c.drawCircle(x,y,d(7),p);
            }
        }
    }
    void slotAction(LinearLayout row,String label,int hue,Runnable task){
        TextView button=text(row,label.toUpperCase(java.util.Locale.ROOT),12,hue,true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(d(60));
        button.setLetterSpacing(.055f);
        button.setPadding(d(3),d(8),d(3),d(7));
        button.setContentDescription(label);
        button.setBackground(new Panel(a,tint(hue),hue,true));
        button.setCompoundDrawables(null,new Glyph(label,hue,d(20)),null,null);
        button.setCompoundDrawablePadding(d(4));
        grow(button);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)button.getLayoutParams();
        if(row.getChildCount()>1)lp.leftMargin=d(6);
        if(label.equals("Disconnect"))lp.weight=1.16f;
        click(button,task);
        button.setForeground(new RippleDrawable(ColorStateList.valueOf(alpha(hue,64)),null,new Panel(a,WHITE,WHITE,false)));
    }
    void arrow(LinearLayout row,int i,int step){
        int to=i+step;
        boolean available=to>=0 && to<a.count;
        int hue=available?ICE:0xff615e7e;
        TextView b=action(row,step<0?"↑":"↓",hue,0,()->{
            a.moveSlot(i,to);refresh();
            body.announceForAccessibility("Moved to slot "+Slots.letter(to));
        });
        b.setEnabled(available);b.setTextSize(23);b.setPadding(0,0,0,0);
        b.setContentDescription("Move "+a.name(i)+(step<0?" up":" down"));
        b.setBackground(new Panel(a,BG,hue,false));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d(48),d(48));lp.leftMargin=d(6);b.setLayoutParams(lp);
    }
    void slot(int i){
        int c=a.color(i);
        boolean selected=i==a.slot, empty=a.address(i).isEmpty();
        LinearLayout box=block(body,false,7,selected?tint(c):CARD,4);
        box.setBackground(new Panel(a,tint(c),selected?c:alpha(c,112),selected));
        LinearLayout row=block(box,true,0,0,10);row.setMinimumHeight(d(62));
        TextView badge=text(row,Slots.letter(i),16,c,true);badge.setGravity(Gravity.CENTER);
        badge.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);badge.setBackground(new Panel(a,BG,c,true));badge.setLayoutParams(new LinearLayout.LayoutParams(d(36),d(36)));
        TextView title=text(row,a.name(i),17,WHITE,true);grow(title);
        title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);title.setPadding(d(12),0,d(6),0);
        if(reordering){
            click(row,()->editColour(i));
            row.setContentDescription("Change colour for slot "+Slots.letter(i)+", "+a.name(i));
            TextView colour=text(row,"COLOUR",11,c,true);
            colour.setGravity(Gravity.CENTER);
            colour.setLetterSpacing(.07f);
            colour.setBackground(new Panel(a,BG,c,true));
            colour.setCompoundDrawables(null,new Glyph("Colour",c,d(18)),null,null);
            colour.setCompoundDrawablePadding(d(2));
            colour.setMinWidth(d(72));colour.setMinHeight(d(48));
            colour.setPadding(d(8),d(5),d(8),d(5));
            if(a.count>1){arrow(row,i,-1);arrow(row,i,1);}
            return;
        }
        text(row,empty?"Assign":selected?(a.connected()?"●  Connected":"Selected"):"Saved",13,selected?c:MUTED,true);
        text(row,expanded==i?"  −":"  ›",22,MUTED,false);
        click(row,()->{expanded=expanded==i?-1:i;deleting=-1;refresh();});
        if(expanded!=i)return;
        if(deleting==i){
            text(box,"Remove this slot? Bluetooth pairing stays saved. Later slots move up.",14,WHITE,false).setPadding(d(12),d(8),d(12),d(8));
            LinearLayout actions=block(box,true,0,0,3);
            slotAction(actions,"Cancel",ICE,()->{deleting=-1;refresh();});
            slotAction(actions,"Remove",RED,()->{expanded=deleting=-1;a.removeSlot(i);refresh();});
            return;
        }
        LinearLayout actions=block(box,true,0,0,5);
        if(selected && a.connected())slotAction(actions,"Disconnect",c,a::disconnect);
        else if(!empty)slotAction(actions,"Connect",c,()->{expanded=-1;a.choose(i,a.address(i));});
        slotAction(actions,empty?"Assign":"Reassign",0xffc0a0ff,()->{
            picker=i;refresh();scroll.scrollTo(0,0);
        });
        slotAction(actions,"Remove",0xffff7198,()->{deleting=i;refresh();});
    }
    void devices(){
        wide(action(body,"‹  Back to devices",accent,0,this::back));
        section("ASSIGN SLOT "+Slots.letter(picker));
        if(!a.ready || !a.allowed()){
            text(body,a.message,15,MUTED,false);wide(action(body,"Check Bluetooth",accent,CARD,a::recover));return;
        }
        wide(action(body,"Pair a new device",BG,accent,a::pair));
        if(a.pairing){
            text(body,a.message,15,WHITE,false);
            wide(action(body,"Refresh paired devices",accent,CARD,this::refresh));
        }
        for(BluetoothDevice b:a.adapter.getBondedDevices()){
            String mac=b.getAddress();
            int owner=-1;
            for(int i=0;i<a.count;i++)if(mac.equals(a.address(i)))owner=i;
            String name=b.getName();
            LinearLayout r=block(body,false,8,CARD,15);
            text(r,name==null?"Bluetooth device":name,17,WHITE,true);
            text(r,(owner<0?"Paired":"Slot "+Slots.letter(owner))+"   ·   "+mac.substring(12),13,MUTED,false);
            if(owner<0 || owner==picker)click(r,()->{
                int target=picker;picker=expanded=-1;a.choose(target,mac);scroll.scrollTo(0,0);
            });
        }
    }
    void back(){
        if(editing>=0 && !guide){finishColour(false);return;}
        if(picker>=0){picker=-1;if(a.pairing){a.pairing=false;a.connect();}refresh();}
        else if(guide)tab(false);
        else if(reordering){reordering=false;refresh();}
        else if(expanded>=0){expanded=deleting=-1;refresh();}
        else a.closeSettings();
    }
    void tab(boolean g){
        guide=g;refresh();scroll.scrollTo(0,0);
        body.setAlpha(.5f);body.setTranslationX(d(g?12:-12));
        body.animate().alpha(1).translationX(0).setDuration(170).start();
    }
    void slider(LinearLayout box,boolean pointer){
        LinearLayout labels=block(box,true,14,0,0);
        String title=pointer?"Pointer speed":"Scroll speed";
        grow(text(labels,title,16,WHITE,false));
        int hue=pointer?ICE:PINK;
        TextView value=text(labels,"",17,hue,true);value.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        SeekBar bar=new Meter(a,hue);
        bar.setContentDescription(title);bar.setMax(pointer?48:28);
        box.addView(bar,new LinearLayout.LayoutParams(-1,d(50)));
        bar.setProgress(Math.round(10*(pointer?a.motion.speed:a.motion.scroll))-2);
        SeekBar.OnSeekBarChangeListener cb=new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                bar.invalidate();float f=(n+2)/10f;value.setText(f+"×");
                if(!user)return;
                if(pointer)a.motion.speed=f;else a.motion.scroll=f;
                String key=a.sync()?(pointer?"sharedPointer":"sharedScroll"):(pointer?"speed":"scroll")+a.slot;
                a.prefs.edit().putFloat(key,f).apply();
            }
        };
        bar.setOnSeekBarChangeListener(cb);cb.onProgressChanged(bar,bar.getProgress(),false);
    }
    void toggle(LinearLayout box,String title,String key,boolean def){
        boolean enabled=a.prefs.getBoolean(key,def);
        LinearLayout row=block(box,true,0,0,0);row.setMinimumHeight(d(52));
        TextView label=text(row,title,15,WHITE,false);grow(label);
        label.setPadding(0,d(6),d(8),d(6));
        Switch s=new Switch(a);s.setChecked(enabled);s.setContentDescription(title);
        s.setShowText(false);s.setSplitTrack(false);s.setSwitchMinWidth(d(58));
        s.setThumbTintList(null);s.setTrackTintList(null);
        s.setTrackDrawable(new Rail(a,false,enabled,accent));
        s.setThumbDrawable(new Rail(a,true,enabled,accent));
        s.setPadding(0,0,0,0);s.setMinHeight(d(48));
        row.addView(s);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        s.setOnCheckedChangeListener((v,on)->{
            if(key.equals("sync"))a.setSync(on);
            else a.prefs.edit().putBoolean(key,on).apply();
            if(key.equals("navigation"))a.motion.navigation=on;
            if(key.equals("reverse"))a.motion.reverse=on;
            if(key.equals("acceleration"))a.motion.acceleration=on;
            if(!key.equals("sync") && !key.equals("lights") && !key.equals("forceLights")){
                if(key.equals("border"))setBorder(accent);
                s.setTrackDrawable(new Rail(a,false,on,accent));
                s.setThumbDrawable(new Rail(a,true,on,accent));
                return;
            }
            refresh();
        });
        click(row,()->s.performClick());
        row.setFocusable(false);
    }
    void gestures(){
        group("ONE FINGER",new String[][]{
            {"Slide","Move pointer"},{"Tap","Left click"},{"Double tap","Double click"},
            {"Tap, then press and slide","Drag until lifted"}});
        group("TWO FINGERS",new String[][]{
            {"Slide up or down","Scroll"},{"Slide sideways",a.motion.navigation?"Left back · Right forward":"Scroll horizontally"},{"Tap","Right click"}});
        group("THREE FINGERS",new String[][]{
            {"Tap","Middle click"},{"Swipe right","Next device"},{"Swipe left","Previous device"},
            {"Hold","Open settings"}});
        section("SHORTCUT");
        text(body,"Tap the dots in the bottom-right corner to open Settings. Choose Order & colour to customise devices. Slot A buzzes once, B twice, C three times and so on.",15,MUTED,false);
    }
    void group(String title,String[][] items){
        section(title);
        LinearLayout box=block(body,false,6,CARD,12);
        for(String[] item:items){
            LinearLayout row=block(box,true,0,0,2);row.setMinimumHeight(d(44));
            TextView t=text(row,item[0],15,WHITE,true);grow(t);
            TextView u=text(row,item[1],15,title.startsWith("TWO")?PINK:ICE,false);grow(u);u.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        }
    }
}
