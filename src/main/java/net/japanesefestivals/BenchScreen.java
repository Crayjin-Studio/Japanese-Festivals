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
        advance.active=menu.ready();
        advance.setMessage(label("step"+menu.stage()));
        super.render(g,mx,my,delta);
        for (int i=0;i<3;i++) {
            if (isHovering(143+i*51,143,48,21,mx,my))
                g.renderTooltip(font,new ItemStack(menu.ingredient(i)),mx,my);
        }
    }

    @Override protected void containerTick() {
        if (lastDesign!=menu.design()) completed=0;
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
        g.drawCenteredString(font,label("phase"+menu.stage()),cx,y+10,PAPER);
        g.fillGradient(x+143,y+25,x+293,y+115,0xff090f22,0xff293459);
        g.renderOutline(x+143,y+25,150,90,0xff916849);
        int type=menu.design();
        int color=0xff000000|COLORS[type];
        if(menu.stage()==0) flower(g,cx,y+69,type,color);
        else if(menu.stage()==1) {
            // Stars in a sorting tray.
            g.fill(cx-45,y+43,cx+45,y+98,0xffb47337);
            g.fill(cx-42,y+46,cx+42,y+95,0xff56312b);
            for(int row=0;row<4;row++) for(int col=0;col<7;col++)
                bead(g,cx-34+col*11+row%2*3,y+54+row*11,color);
        } else {
            // Decorative cross section of the shell before wrapping.
            disk(g,cx,y+69,36,0xffbd8745);
            disk(g,cx,y+69,34,PAPER);
            disk(g,cx,y+69,31,0xff4c3034);
            for(int i=0;i<18;i++) {
                double a=Math.TAU*i/18;
                int c=switch(BenchMenu.TYPES[type]) {
                    case SATURN, NISHIKI -> GOLD;
                    case SENRIN -> 0xff000000|COLORS[i%COLORS.length];
                    default -> color;
                };
                bead(g,cx+(int)Math.round(25*Math.sin(a)),y+69+(int)Math.round(25*Math.cos(a)),c);
            }
            switch(BenchMenu.TYPES[type]) {
                case PEONY, NISHIKI, SATURN, CHANGING -> {
                    int core=switch(BenchMenu.TYPES[type]) {
                        case PEONY -> 0xff61ff84;
                        case CHANGING -> 0xffff4651;
                        default -> color;
                    };
                    for(int i=0;i<8;i++) bead(g,cx+(int)Math.round(13*Math.sin(Math.TAU*i/8)),
                            y+69+(int)Math.round(13*Math.cos(Math.TAU*i/8)),core);
                }
                default -> {}
            }
            g.renderItem(Festivals.SHELLS.get(type).get().getDefaultInstance(),cx-8,y+61);
        }
        for(int i=0;i<3;i++) {
            int left=x+143+i*51;
            g.fill(left,y+119,left+48,y+122,i<=menu.stage()?GOLD:0xff535a70);
            g.fill(left,y+143,left+48,y+164,0xff10162a);
            g.renderItem(new ItemStack(menu.ingredient(i)),left+2,y+145);
            int count=menu.available(i);
            String qty=minecraft.player.hasInfiniteMaterials()?"x"+BenchMenu.needed(i):
                    (count>99?"99+":count)+"/"+BenchMenu.needed(i);
            g.drawString(font,qty,left+18,y+149,count<BenchMenu.needed(i) && !menu.ready()?0xffff8881:PAPER,false);
        }
        g.drawCenteredString(font,label("materials"),cx,y+129,GOLD);
        boolean done=completed>0 && menu.stage()==0;
        g.drawCenteredString(font,label(done?"done":menu.ready()?"hint":"missing"),cx,y+169,
                done?0xff98edbc:menu.ready()?PAPER:0xffff8881);
    }

    private static void disk(GuiGraphics g,int x,int y,int radius,int color) {
        for(int h=-radius;h<=radius;h++) {
            int w=(int)Math.round(Math.sqrt(radius*radius-h*h));
            g.fill(x-w,y+h,x+w+1,y+h+1,color);
        }
    }

    private static void bead(GuiGraphics g,int x,int y,int color) {
        g.fill(x-4,y-2,x+4,y+3,INK);
        g.fill(x-2,y-4,x+3,y+4,INK);
        g.fill(x-3,y-2,x+3,y+2,color);
        g.fill(x-2,y-3,x+2,y+3,color);
        g.fill(x-2,y-2,x,y,0xffffffff);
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
