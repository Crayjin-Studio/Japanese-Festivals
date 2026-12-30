package net.japanesefestivals;

import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import net.japanesefestivals.FanStand.*;

/** Settings of a fan stand, with a moving preview of what they do. */
final class StandScreen extends Screen {
    private static final int WIDE=304,TALL=226,VIEW=82;
    private final BlockPos pos;
    private int[] dials;
    private boolean dirty;
    private int age,left,top;
    private final List<Runnable> refresh=new ArrayList<>();

    static void open(BlockPos pos) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(mc.level!=null && mc.level.getBlockEntity(pos) instanceof Stand stand) mc.setScreen(new StandScreen(pos,stand.dials.clone()));
    }
    private StandScreen(BlockPos pos,int[] dials) {
        super(Component.translatable("block.japanese_festivals.fan_stand"));
        this.pos=pos;this.dials=dials;
    }
    private Stand stand() { return minecraft.level!=null && minecraft.level.getBlockEntity(pos) instanceof Stand s?s:null; }

    @Override protected void init() {
        left=(width-WIDE)/2;top=Math.max(2,(height-TALL)/2);
        refresh.clear();
        var column=new Dial[][]{{Dial.BEARING,Dial.TILT,Dial.ROLL,Dial.WIDTH,Dial.TUBES},{Dial.TURN,Dial.PACE,Dial.GAP,Dial.HEIGHT,Dial.SPEED}};
        for(int c=0;c<2;c++) for(int r=0;r<5;r++) {
            int x=left+c*154,y=top+14+VIEW+r*20;
            var dial=column[c][r];
            AbstractWidget widget;
            if(dial==Dial.TURN) {
                var button=Button.builder(label(dial),b->{ set(dial,(Dial.TURN.of(dials)+(hasShiftDown()?Turn.values().length-1:1))%Turn.values().length); }).bounds(x,y,150,18).build();
                refresh.add(()->button.setMessage(label(dial)));
                widget=button;
            } else {
                var knob=new Knob(x,y,dial);
                refresh.add(knob::refresh);
                widget=knob;
            }
            widget.setTooltip(Tooltip.create(Component.translatable("dial.japanese_festivals."+dial.ordinal()+".tip")));
            addRenderableWidget(widget);
        }
        int y=top+14+VIEW+106;
        String[] names={"face","unload","fire"};
        for(int i=0;i<3;i++) {
            int k=i;
            addRenderableWidget(Button.builder(Component.translatable("stand.japanese_festivals."+names[i]),b->press(k)).bounds(left+i*77,y,73,18).build());
        }
        addRenderableWidget(Button.builder(net.minecraft.network.chat.CommonComponents.GUI_DONE,b->onClose()).bounds(left+231,y,73,18).build());
    }
    private void press(int k) {
        if(k==0) set(Dial.BEARING,FanStand.bearing(minecraft.player));
        else {
            send(k==1?Tune.Action.UNLOAD:Tune.Action.FIRE);
            // Step back and watch.
            if(k==2 && stand()!=null && !stand().loads.isEmpty()) onClose();
        }
    }
    private void set(Dial dial,int value) {
        value=dial.fit(value);
        if(dials[dial.ordinal()]==value) return;
        dials[dial.ordinal()]=value;
        dirty=true;
        refresh.forEach(Runnable::run);
    }
    private void send(Tune.Action action) {
        dirty=false;
        PacketDistributor.sendToServer(new Tune(pos,action,dials.clone()));
    }
    @Override public void tick() {
        age++;
        if(stand()==null || !minecraft.player.canInteractWithBlock(pos,2)) { onClose();return; }
        // Dragging a slider changes it many times a second. The frame outside follows at a calmer rate.
        if(dirty && age%3==0) send(Tune.Action.SET);
    }
    @Override public void removed() { if(dirty) send(Tune.Action.SET); }
    @Override public boolean isPauseScreen() { return false; }

    private Component label(Dial dial) {
        int v=dial.of(dials);
        Component value=switch(dial) {
            case BEARING -> Component.translatable("compass.japanese_festivals."+Math.floorMod(Math.round(v/45f),8)).append(" "+v+"°");
            case TILT,WIDTH -> Component.literal(v+"°");
            case ROLL -> v==0?Component.literal("0°"):Component.translatable("stand.japanese_festivals."+(v<0?"left":"right"),Math.abs(v));
            case TUBES -> Component.translatable("stand.japanese_festivals.tubes",v);
            case HEIGHT -> Component.translatable("stand.japanese_festivals.blocks",v);
            case SPEED -> Component.literal("×"+v/100.);
            case PACE,GAP -> Component.translatable("stand.japanese_festivals.seconds",String.format(Locale.ROOT,"%.2f",v/20.));
            case TURN -> Component.translatable("turn.japanese_festivals."+v);
        };
        return Component.translatable("dial.japanese_festivals."+dial.ordinal()).append(": ").append(value);
    }
    private final class Knob extends AbstractSliderButton {
        private final Dial dial;
        Knob(int x,int y,Dial dial) {
            super(x,y,150,18,label(dial),0);
            this.dial=dial;
            refresh();
        }
        private int steps() { return (dial.max-dial.min)/dial.step; }
        void refresh() { value=(dial.of(dials)-dial.min)/(double)(dial.max-dial.min);updateMessage(); }
        @Override protected void updateMessage() { setMessage(label(dial)); }
        @Override protected void applyValue() { set(dial,dial.min+(int)Math.round(value*steps())*dial.step);refresh(); }
        // One notch per key press or turn of the wheel, whatever the width of the slider.
        @Override public boolean keyPressed(int key,int scan,int mods) {
            int way=key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT?-1:key==org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT?1:0;
            if(way==0) return super.keyPressed(key,scan,mods);
            nudge(way);
            return true;
        }
        @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
            if(!isMouseOver(x,y) || dy==0) return false;
            nudge(dy>0?1:-1);
            return true;
        }
        private void nudge(int way) {
            int to=dial.of(dials)+way*dial.step;
            set(dial,dial==Dial.BEARING?to:Math.clamp((long)to,dial.min,dial.max));
        }
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        var stand=stand();
        if(stand==null) return;
        g.drawString(font,title,left+2,top+2,0xffffff);
        var loaded=Component.translatable("stand.japanese_festivals.loaded",stand.loads.size(),FanStand.LIMIT);
        g.drawString(font,loaded,left+WIDE-2-font.width(loaded),top+2,0xffe2b0);
        int y=top+13,h=VIEW-4;
        double now=(age+partial);
        // Seen from behind: the plane of the fan.
        panel(g,left,y,150,h,"behind");
        front(g,left+75,y+h-9,now,stand);
        panel(g,left+154,y,72,h,"side");
        profile(g,left+154+14,y+h-9);
        panel(g,left+230,y,74,h,"above");
        compass(g,left+230+37,y+h/2+5);
    }
    private void panel(GuiGraphics g,int x,int y,int w,int h,String name) {
        g.fill(x,y,x+w,y+h,0xd00a0c18);
        g.renderOutline(x,y,w,h,0xff5a4a36);
        g.drawString(font,Component.translatable("stand.japanese_festivals."+name),x+4,y+3,0xa8a090,false);
    }
    private static void line(GuiGraphics g,double x0,double y0,double x1,double y1,double thick,int color) {
        double length=Math.hypot(x1-x0,y1-y0);
        if(length<.5) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x0,y0,1);
        pose.mulPose(Axis.ZP.rotation((float)Math.atan2(y1-y0,x1-x0)));
        pose.scale((float)length,(float)thick,1);
        pose.translate(0,-.5,0);
        g.fill(0,0,1,1,color);
        pose.popPose();
    }
    private double reach(int span) { return span*(.35+.65*Dial.HEIGHT.of(dials)/Dial.HEIGHT.max); }
    /** The tubes light in the order, at the pace and with the speed that were set. */
    private void front(GuiGraphics g,int x,int y,double now,Stand stand) {
        int n=Dial.TUBES.of(dials),gap=Dial.GAP.of(dials);
        double far=reach(54),pace=Dial.PACE.of(dials),flight=26*100./Dial.SPEED.of(dials);
        var turn=Turn.values()[Dial.TURN.of(dials)];
        for(int i=0;i<n;i++) {
            double a=FanStand.angle(dials,i),dx=Math.sin(a),dy=-Math.cos(a)*Math.cos(Math.toRadians(Dial.TILT.of(dials)));
            double fx=x+FanStand.side(dials,i)*7;
            line(g,fx,y,fx+dx*far,y+dy*far,.6,0x50c8b48c);
            for(int back=0;back<8;back++) {
                int round=(int)Math.floor(now/gap)-back;
                if(round<0) break;
                double t=now-round*gap-turn.place(i,n,round,7)*pace;
                if(t<0 || t>flight) continue;
                double f=t/flight,at=(1-Math.pow(1-f,2.4))*far,tail=Math.max(0,at-far*.4*(1-f*.5));
                int alpha=(int)(255*(1-f*f));
                int color=stand.loads.isEmpty()?0xffd9a0:tint(stand.loads.getFirst());
                line(g,fx+dx*tail,y+dy*tail,fx+dx*at,y+dy*at,1.6,Math.max(8,alpha*2/3)<<24|color);
                line(g,fx+dx*(at-1.5),y+dy*(at-1.5),fx+dx*at,y+dy*at,2.2,Math.max(8,alpha)<<24|0xfff6e4);
            }
        }
        line(g,x-10,y+1,x+10,y+1,3,0xff7a5a38);
    }
    private static int tint(Novelty.Type type) { return type==Novelty.Type.STAR_BOUQUET?0xff5f9e:type==Novelty.Type.CRACKLE_FLOWERS?0xff6a4c:0xffc27a; }
    private void profile(GuiGraphics g,int x,int y) {
        double t=Math.toRadians(Dial.TILT.of(dials)),far=reach(52);
        line(g,x,y,x,y-far,.6,0x50c8b48c);
        line(g,x,y,x+Math.sin(t)*far,y-Math.cos(t)*far,1.8,0xffffc27a);
        line(g,x-6,y+1,x+50,y+1,1,0xff5a4a36);
        line(g,x-6,y+1,x+6,y+1,3,0xff7a5a38);
    }
    /** Map view with north at the top. The bar is the width of the fan, the arrow its front. */
    private void compass(GuiGraphics g,int x,int y) {
        for(int i=0;i<4;i++) {
            double a=Math.toRadians(90*i);
            g.drawCenteredString(font,Component.translatable("compass.japanese_festivals."+2*i),(int)Math.round(x+Math.sin(a)*29),(int)Math.round(y-Math.cos(a)*25)-4,i==0?0xffb0a0:0x90887c);
        }
        var f=FanStand.forward(dials);
        var r=FanStand.right(dials);
        double ex=x+f.x*16,ey=y+f.z*16;
        line(g,x-r.x*9,y-r.z*9,x+r.x*9,y+r.z*9,2,0xffc8a070);
        line(g,x,y,ex,ey,1.4,0xffffc27a);
        for(int s=-1;s<2;s+=2) line(g,ex,ey,ex-f.x*5+s*r.x*4,ey-f.z*5+s*r.z*4,1.4,0xffffc27a);
        double me=Math.toRadians(minecraft.player.getYRot()+180);
        line(g,x+Math.sin(me)*18,y-Math.cos(me)*18,x+Math.sin(me)*21,y-Math.cos(me)*21,2.5,0xff80c8ff);
    }
}
