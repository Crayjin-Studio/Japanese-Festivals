package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.japanesefestivals.Salvo.*;

/** Pattern and firing rate of a starmine battery, with a preview that runs in real time. */
final class SalvoScreen extends Screen {
    private static final int WIDE=304,TALL=190,VIEW=112;
    private static final List<Integer> SAMPLE=Collections.nCopies(8,Festivals.Shell.PEONY.ordinal());
    private final BlockPos pos;
    private Mode mode;
    private final int[] gaps;
    private boolean dirty;
    private int age,from,left,top;
    private Button pattern;
    private Rate rate;

    static void open(BlockPos pos) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(mc.level!=null && mc.level.getBlockEntity(pos) instanceof Magazine m) mc.setScreen(new SalvoScreen(pos,m));
    }
    private SalvoScreen(BlockPos pos,Magazine m) {
        super(Component.translatable("block.japanese_festivals.starmine"));
        this.pos=pos;mode=m.mode;gaps=m.gaps.clone();
    }
    private Magazine battery() { return minecraft.level!=null && minecraft.level.getBlockEntity(pos) instanceof Magazine m?m:null; }
    private static MutableComponent text(String key,Object... args) { return Component.translatable("salvo.japanese_festivals."+key,args); }
    private int gap() { return gaps[mode.ordinal()]; }
    /** The breaks of SYNC and the groups of FINALE have a wording of their own. */
    private String wording() { return mode==Mode.SYNC || mode==Mode.FINALE?"gap."+mode.ordinal():"gap"; }
    private static String seconds(int ticks) { return String.format(Locale.ROOT,"%.2f",ticks/20.); }

    @Override protected void init() {
        left=(width-WIDE)/2;top=Math.max(2,(height-TALL)/2);
        int y=top+14+VIEW;
        pattern=addRenderableWidget(Button.builder(Component.empty(),b->turn(hasShiftDown()?-1:1)).bounds(left,y,227,18)
            .tooltip(Tooltip.create(text("pattern.tip"))).build());
        addRenderableWidget(Button.builder(text("usual"),b->set(mode.start)).bounds(left+231,y,73,18).build());
        rate=addRenderableWidget(new Rate(left,y+20));
        String[] names={"unload","fire"};
        for(int i=0;i<2;i++) {
            boolean fire=i==1;
            addRenderableWidget(Button.builder(Component.translatable("stand.japanese_festivals."+names[i]),b->press(fire)).bounds(left+i*102,y+44,100,18).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE,b->onClose()).bounds(left+204,y+44,100,18).build());
        refresh();
    }
    private void refresh() {
        pattern.setMessage(text("pattern",text(""+mode.ordinal())));
        rate.refresh();
        from=age;
    }
    private void turn(int way) {
        mode=Mode.values()[Math.floorMod(mode.ordinal()+way,Mode.values().length)];
        dirty=true;
        refresh();
    }
    private void set(int gap) {
        gap=Math.clamp(gap,0,Salvo.SLOWEST);
        if(gap==gap()) return;
        gaps[mode.ordinal()]=gap;
        dirty=true;
        refresh();
    }
    private void press(boolean fire) {
        send(fire?Tune.Action.FIRE:Tune.Action.UNLOAD);
        // Step back and watch.
        if(fire && battery()!=null && !battery().loads.isEmpty()) onClose();
    }
    private void send(Tune.Action action) {
        dirty=false;
        PacketDistributor.sendToServer(new Tune(pos,action,mode,gaps.clone()));
    }
    @Override public void tick() {
        age++;
        if(battery()==null || !minecraft.player.canInteractWithBlock(pos,2)) { onClose();return; }
        if(dirty && age%3==0) send(Tune.Action.SET);
    }
    @Override public void removed() { if(dirty) send(Tune.Action.SET); }
    @Override public boolean isPauseScreen() { return false; }

    private final class Rate extends AbstractSliderButton {
        Rate(int x,int y) { super(x,y,WIDE,18,Component.empty(),0); }
        void refresh() {
            value=gap()/(double)Salvo.SLOWEST;
            setTooltip(Tooltip.create(text(wording()+".tip")));
            updateMessage();
        }
        @Override protected void updateMessage() { setMessage(text(wording(),gap()==0?text("together"):text("seconds",seconds(gap())))); }
        @Override protected void applyValue() { set((int)Math.round(value*Salvo.SLOWEST));refresh(); }
        @Override public boolean keyPressed(int key,int scan,int mods) {
            int way=key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT?-1:key==org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT?1:0;
            if(way==0) return super.keyPressed(key,scan,mods);
            set(gap()+way);
            return true;
        }
        @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
            if(!isMouseOver(x,y) || dy==0) return false;
            set(gap()+(dy>0?1:-1));
            return true;
        }
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        var battery=battery();
        if(battery==null) return;
        g.drawString(font,title,left+2,top+2,0xffffff);
        var loaded=Component.translatable("stand.japanese_festivals.loaded",battery.loads.size(),Salvo.LIMIT);
        g.drawString(font,loaded,left+WIDE-2-font.width(loaded),top+2,0xffe2b0);
        int y=top+13,h=VIEW-4;
        g.fill(left,y,left+WIDE,y+h,0xd00a0c18);
        g.renderOutline(left,y,WIDE,h,0xff5a4a36);
        boolean sample=battery.loads.isEmpty();
        var loads=sample?SAMPLE:battery.loads;
        var beats=Salvo.beats(mode,gap(),loads);
        int last=0;
        for(int i=0;i<loads.size();i++) last=Math.max(last,beats.get(i).delay()+Caliber.of(loads.get(i)).riseTicks);
        g.drawString(font,text("length",String.format(Locale.ROOT,"%.1f",last/20.)),left+4,y+3,0xa8a090,false);
        if(sample) g.drawString(font,text("sample"),left+WIDE-4-font.width(text("sample")),y+3,0xa8a090,false);
        g.enableScissor(left+1,y+1,left+WIDE-1,y+h-1);
        double now=(age-from+partial)%(last+50);
        // One scale for both directions, small enough for the tallest shell and the widest pattern.
        double tall=1,wide=1;
        for(int i=0;i<loads.size();i++) {
            var size=Caliber.of(loads.get(i));
            tall=Math.max(tall,size.height+20*size.scale);
            wide=Math.max(wide,Math.abs(beats.get(i).offset()+beats.get(i).station())+20*size.scale);
        }
        double scale=Math.min((h-20)/tall,(WIDE/2.-6)/wide),floor=y+h-7,middle=left+WIDE/2.;
        for(int i=0;i<loads.size();i++) shell(g,loads.get(i),beats.get(i),now-beats.get(i).delay(),middle,floor,scale);
        StandScreen.line(g,left+4,floor+1,left+WIDE-4,floor+1,1,0xff5a4a36);
        StandScreen.line(g,middle-6,floor,middle+6,floor,4,0xff7a5a38);
        g.disableScissor();
    }
    private static void shell(GuiGraphics g,int code,Beat beat,double t,double middle,double floor,double scale) {
        var size=Caliber.of(code);
        double x0=middle+beat.station()*scale,x1=x0+beat.offset()*scale,y1=floor-size.height*scale;
        if(t<0 || t>size.riseTicks+34) return;
        if(t<size.riseTicks) {
            double f=climb(t/size.riseTicks),b=climb(Math.max(0,t-7)/size.riseTicks);
            StandScreen.line(g,x0+(x1-x0)*b,floor+(y1-floor)*b,x0+(x1-x0)*f,floor+(y1-floor)*f,1.2,0xc0ffd9a0);
            return;
        }
        double f=(t-size.riseTicks)/34,reach=17*size.scale*scale*(1-Math.pow(1-f,3));
        int alpha=Math.max(8,(int)(255*(1-f*f))),color=Festivals.Shell.values()[code%32].dye.getTextColor()&0xffffff;
        if(color==0) color=0xffc27a;
        for(int k=0;k<14;k++) {
            double a=Math.PI*2*k/14,dx=Math.cos(a),dy=Math.sin(a);
            StandScreen.line(g,x1+dx*reach*.55,y1+dy*reach*.55,x1+dx*reach,y1+dy*reach,1.3,alpha<<24|color);
        }
    }
    private static double climb(double f) { return 1-(1-f)*(1-f); }
}
