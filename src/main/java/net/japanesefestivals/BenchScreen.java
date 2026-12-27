package net.japanesefestivals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid=Festivals.ID, value=Dist.CLIENT)
public final class BenchScreen extends AbstractContainerScreen<BenchMenu> {
    private static final int INK=0xff222840, GOLD=0xffffd080, PAPER=0xffffefd0, RED=0xff97352d;
    private static final int[] COLORS={0xfffaf1,0xff4557,0xffbd42,0xbf81ff,0xff6aba,0xff9030,
            0xd3e7ff,0x64d7ff,0x76f795,0xff6695};
    private Button advance;
    private float yaw=-.22f,pitch=.66f;
    private boolean rotating;
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button==0 && isHovering(143,25,150,90,x,y)) {
            rotating=true;
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(!rotating) return super.mouseDragged(x,y,button,dx,dy);
        yaw+=(float)dx*.027f;
        pitch=Math.clamp(pitch+(float)dy*.018f,.22f,1.32f);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        rotating=false;
        return super.mouseReleased(x,y,button);
    }
    private int lastStage, lastDesign, completed;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(Festivals.BENCH_MENU.get(),BenchScreen::new);
    }

    private BenchScreen(BenchMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth=304;
        imageHeight=216;
    }

    private static Component label(String key) {
        return Component.translatable("bench.japanese_festivals."+key);
    }

    private void send(int button) {
        if (menu.busy()) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);
    }

    @Override protected void init() {
        super.init();
        for (int i=0;i<BenchMenu.TYPES.length;i++) addRenderableWidget(new DesignButton(i));
        advance=addRenderableWidget(Button.builder(label("step0"),b->send(menu.action()))
                .bounds(leftPos+143,topPos+183,150,22).build());
    }

    private final class DesignButton extends Button {
        private final int index;
        private final ItemStack icon;
        DesignButton(int index) {
            super(leftPos+9,topPos+26+index*18,123,18,
                    label(BenchMenu.TYPES[index].name().toLowerCase(java.util.Locale.ROOT)),
                    b->send(index),DEFAULT_NARRATION);
            this.index=index;
            icon=Festivals.SHELLS.get(index).get().getDefaultInstance();
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float delta) {
            int x=getX(),y=getY();
            boolean selected=index==menu.design();
            g.fill(x,y,x+width,y+17,selected?RED:isHoveredOrFocused()?0xffffd899:PAPER);
            if (selected) g.fill(x,y,x+3,y+17,GOLD);
            g.renderItem(icon,x+4,y);
            g.drawString(font,font.plainSubstrByWidth(getMessage().getString(),99),x+22,y+5,selected?PAPER:INK,false);
        }
    }

    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        advance.active=menu.ready() && !menu.busy();
        advance.setMessage(label((menu.busy()?"working":"step")+menu.stage()));
        super.render(g,mx,my,delta);
        for (int i=0;i<3;i++) {
            if (isHovering(143+i*51,143,48,21,mx,my))
                g.renderTooltip(font,new ItemStack(menu.ingredient(i)),mx,my);
        }
    }

    @Override protected void containerTick() {
        if (lastDesign!=menu.design() || menu.busy()) completed=0;
        else if (lastStage==2 && menu.stage()==0) completed=36;
        else if (completed>0) completed--;
        lastStage=menu.stage();
        lastDesign=menu.design();
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my) {
        int x=leftPos,y=topPos;
        g.fill(x,y,x+304,y+216,0xff41262a);
        g.fill(x+2,y+2,x+302,y+214,0xffae7040);
        g.fill(x+4,y+4,x+300,y+212,INK);
        g.fill(x+8,y+25,x+133,y+207,0xffba9364);
        g.drawString(font,title,x+11,y+10,GOLD,false);
        int cx=x+218;
        g.drawCenteredString(font,label(completed>0 && !menu.busy()?"done":"phase"+menu.stage()),cx,y+10,PAPER);
        g.fillGradient(x+143,y+25,x+293,y+115,0xff090f22,0xff293459);
        g.renderOutline(x+143,y+25,150,90,0xff916849);
        int type=menu.design();
        boolean done=completed>0 && menu.stage()==0 && !menu.busy();
        double progress=menu.busy()?Math.min(1,(menu.elapsed()-1+delta)/BenchMenu.duration(menu.stage())):0;
        if(!done && !menu.busy() && menu.stage()==0 && isHovering(9,26,123,180,mx,my) && !rotating) {
            int sample=Math.clamp((my-y-26)/18,0,COLORS.length-1);
            flower(g,cx,y+69,sample,0xff000000|COLORS[sample]);
        } else {
            BenchScene.preview(g,cx,y+70,type,done?2:menu.stage(),done?1:progress,yaw,pitch);
        }
        for(int i=0;i<3;i++) {
            int left=x+143+i*51;
            g.fill(left,y+119,left+48,y+122,0xff535a70);
            if(i<menu.stage() || done) g.fill(left,y+119,left+48,y+122,GOLD);
            else if(i==menu.stage()) g.fill(left,y+119,left+Math.max(2,(int)(48*progress)),y+122,GOLD);
            g.fill(left,y+143,left+48,y+164,0xff10162a);
            g.renderItem(new ItemStack(menu.ingredient(i)),left+2,y+145);
            int count=menu.available(i);
            String qty=minecraft.player.hasInfiniteMaterials()?"x"+BenchMenu.needed(i):
                    (count>99?"99+":count)+"/"+BenchMenu.needed(i);
            g.drawString(font,qty,left+18,y+149,count<BenchMenu.needed(i) && !menu.ready()?0xffff8881:PAPER,false);
        }
        g.drawCenteredString(font,label("materials"),cx,y+129,GOLD);
        g.drawCenteredString(font,label(done?"received":menu.busy()?"drag":menu.ready()?"hint":"missing"),cx,y+169,
                done?0xff98edbc:menu.ready()?PAPER:0xffff8881);
    }

    // Tiny pattern samples for the design book, in GUI pixels.
    private static void flower(GuiGraphics g,int x,int y,int type,int color) {
        for(int i=0;i<96;i++) {
            double a=i*Math.TAU/96, r=8+i%4*8;
            double u=r*Math.sin(a),v=r*Math.cos(a);
            int c=color;
            switch(BenchMenu.TYPES[type]) {
                case HEART -> {
                    u=2*16*Math.pow(Math.sin(a),3);
                    v=-2*(13*Math.cos(a)-5*Math.cos(2*a)-2*Math.cos(3*a)-Math.cos(4*a)+2);
                }
                case SATURN -> {
                    if(i%3!=0) {
                        c=GOLD;
                        u=36*Math.cos(a);
                        v=-u*.38+10*Math.sin(a);
                    } else {u*=.4;v*=.4;}
                }
                case PEONY, CHANGING -> {if(r<19) c=type==1?0xff61ff84:0xffff4651;}
                case NISHIKI -> {if(r>13) c=GOLD;}
                case SENRIN -> {
                    double b=(i/12)*Math.TAU/8;
                    u=25*Math.cos(b)+7*Math.cos(a*8);
                    v=25*Math.sin(b)+7*Math.sin(a*8);
                    c=0xff000000|COLORS[1+i/12];
                }
                case WILLOW, PALM, BEES -> {
                    double b=(i/8)*Math.TAU/12,t=(1+i%8)/8.;
                    u=34*t*Math.cos(b);
                    v=30*t*Math.sin(b)+18*t*t-10;
                    if(type==6) u+=4*Math.sin(17*t+b);
                    if(type==5) v-=10*t;
                }
                default -> {}
            }
            int px=x+(int)Math.round(u),py=y+(int)Math.round(v);
            g.fill(px-1,py-1,px+1,py+1,c);
        }
    }
}
