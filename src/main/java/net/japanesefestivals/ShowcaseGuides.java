package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.*;
import net.neoforged.fml.ModList;

/** Opens every Ponder scene and the handwork pages of whichever recipe viewer is installed. Development only. */
final class ShowcaseGuides {
    private static int k,index;
    private static boolean started;
    static void tick(Minecraft mc) {
        if(k++==0) mc.player.connection.sendCommand("time set midnight");
        if(k<30) return;
        var mods=ModList.get();
        if(!started) {
            started=true;
            System.out.println("Guides OK ponder="+mods.isLoaded("ponder")+" jei="+mods.isLoaded("jei")+" rei="+mods.isLoaded("roughlyenoughitems")+" emi="+mods.isLoaded("emi")+" create="+mods.isLoaded("create"));
        }
        int f=k-30;
        if(f==0) mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player,mc.player.connection.enabledFeatures(),false));
        if(f==30) {
            var tabs=net.neoforged.neoforge.common.CreativeModeTabRegistry.getSortedCreativeModeTabs();
            var ours=tabs.stream().filter(t->t==Festivals.TAB.get()).findFirst().orElseThrow();
            var others=tabs.stream().filter(t->t!=ours && t!=Festivals.FAIR_TAB.get() && t.getType()==CreativeModeTab.Type.CATEGORY).flatMap(t->t.getDisplayItems().stream())
                .filter(s->net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals(Festivals.ID)).count();
            var kinds=new HashSet<Item>();
            ours.getDisplayItems().forEach(s->kinds.add(s.getItem()));
            Festivals.FAIR_TAB.get().getDisplayItems().forEach(s->kinds.add(s.getItem()));
            if(others!=0 || kinds.size()!=Festivals.ITEMS.getEntries().size()) throw new IllegalStateException("Tab "+others+" "+kinds.size()+" / "+Festivals.ITEMS.getEntries().size());
            System.out.println("Tab OK "+ours.getDisplayItems().size());
            ((TabOpener)TabOpener::open).run(mc,ours);
        }
        if(f==45) shoot(mc,"tab");
        if(f<60) return;
        if(mods.isLoaded("ponder")) { if(!PonderCheck.tick(mc,f-60)) return; }
        int g=k-from(k);
        if(mods.isLoaded("jei") && !mods.isLoaded("emi")) { if(!view(mc,"jei",g,JeiCheck::open)) return; }
        else if(mods.isLoaded("roughlyenoughitems")) { if(!view(mc,"rei",g,ReiCheck::open)) return; }
        else if(mods.isLoaded("emi")) { if(!view(mc,"emi",g,EmiCheck::open)) return; }
        mc.stop();
    }
    private static int viewed=-1;
    private static int from(int now) { if(viewed<0) viewed=now;return viewed; }
    private interface TabOpener {
        void run(Minecraft mc,CreativeModeTab tab);
        static void open(Minecraft mc,CreativeModeTab tab) {
            try {
                for(var m:net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethods())
                    if(m.getName().equals("selectTab")) { m.setAccessible(true);m.invoke(mc.screen,tab); }
            } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }
    }
    static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"guide-"+name+".png",mc.getMainRenderTarget(),System.out::println); }

    private static List<ItemStack> subjects() {
        return List.of(Festivals.STARS.get().ofDesign(12),new ItemStack(Festivals.CASING.get()),Festivals.FILLED.get().ofDesign(3),
            Caliber.shell(3+32*3),Caliber.shell(3),new ItemStack(Festivals.GROUND_ITEM.get()),
            new ItemStack(Fair.item("takoyaki")),new ItemStack(Fair.item("shaved_ice_strawberry")),new ItemStack(Fair.item("goldfish_tank")));
    }
    private static boolean view(Minecraft mc,String name,int g,java.util.function.Consumer<ItemStack> open) {
        int i=g/24;
        if(i>=subjects().size()) return true;
        if(g%24==1) { mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));open.accept(subjects().get(i)); }
        if(g%24==22) {
            if(mc.screen==null || mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) throw new IllegalStateException("No page in "+name+" for "+subjects().get(i));
            shoot(mc,name+i);
            System.out.println("Page OK "+name+" "+subjects().get(i));
        }
        return false;
    }

    static final class PonderCheck {
        private static int scene=-1,age;
        private static List<ItemStack> items() {
            return List.of(new ItemStack(Festivals.TUBE.get()),new ItemStack(Festivals.SALVO_ITEM.get()),new ItemStack(Festivals.GROUND_ITEM.get()),
                new ItemStack(Festivals.TRAY_ITEM.get()),new ItemStack(Festivals.MOLD_ITEM.get()),new ItemStack(Festivals.RACK_ITEM.get()),new ItemStack(Festivals.WHEEL_ITEM.get()),new ItemStack(Festivals.STAND_ITEM.get()));
        }
        private static net.createmod.ponder.foundation.ui.PonderUI ui;
        static boolean tick(Minecraft mc,int f) {
            if(scene>items().size()+1) return true;
            if(ui==null || ui.getActiveScene().isFinished() || age>1200) {
                if(ui!=null) {
                    shoot(mc,"ponder"+scene+"-end");
                    if(age>1200) throw new IllegalStateException("Scene never ends");
                    System.out.println("Ponder OK "+ui.getActiveScene().getId()+" "+ui.getActiveScene().getTotalTime()+" ticks");
                }
                scene++;
                age=0;
                if(scene>items().size()+1) return true;
                // The rack has three scenes.
                if(scene>=items().size()) {
                    ui=net.createmod.ponder.foundation.ui.PonderUI.of(items().get(2));
                    mc.setScreen(ui);
                    try {
                        var scroll=net.createmod.ponder.foundation.ui.PonderUI.class.getDeclaredMethod("scroll",boolean.class);
                        scroll.setAccessible(true);
                        for(int i=items().size();i<=scene;i++) scroll.invoke(ui,true);
                    } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
                } else {
                    ui=net.createmod.ponder.foundation.ui.PonderUI.of(items().get(scene));
                    mc.setScreen(ui);
                }
                return false;
            }
            age++;
            if(age%45==0) shoot(mc,"ponder"+scene+"-"+age);
            return false;
        }
    }
    @mezz.jei.api.JeiPlugin
    public static final class JeiCheck implements mezz.jei.api.IModPlugin {
        private static mezz.jei.api.runtime.IJeiRuntime runtime;
        @Override public net.minecraft.resources.ResourceLocation getPluginUid() { return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Festivals.ID,"check"); }
        @Override public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime value) { runtime=value; }
        static void open(ItemStack stack) {
            runtime.getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT,mezz.jei.api.constants.VanillaTypes.ITEM_STACK,stack));
        }
    }
    static final class ReiCheck {
        static void open(ItemStack stack) {
            me.shedaniel.rei.api.client.view.ViewSearchBuilder.builder().addRecipesFor(me.shedaniel.rei.api.common.util.EntryStacks.of(stack)).open();
        }
    }
    static final class EmiCheck {
        static void open(ItemStack stack) { dev.emi.emi.api.EmiApi.displayRecipes(dev.emi.emi.api.stack.EmiStack.of(stack)); }
    }
}
