package net.japanesefestivals;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import static net.japanesefestivals.Festivals.*;

/**
 * The handwork of a firework maker as recipes. Ordinary crafting recipes reach every recipe viewer by themselves.
 * This list feeds the steps that happen in the hands to JEI, REI and EMI, which all draw it the same way.
 */
record Works(Kind kind,int design,int size,List<ItemStack> materials,List<ItemStack> tools,ItemStack result) {
    enum Kind {
        STARS(()->TRAY_ITEM.get()), CASING(()->MOLD_ITEM.get()), PACKING(()->RACK_ITEM.get()), WRAPPING(()->WHEEL_ITEM.get()),
        SHAVED_ICE(Cooker.Dish.SHAVED_ICE), TAKOYAKI(Cooker.Dish.TAKOYAKI), YAKISOBA(Cooker.Dish.YAKISOBA), IKAYAKI(Cooker.Dish.IKAYAKI), KARAAGE(Cooker.Dish.KARAAGE);
        private final Supplier<Item> station;
        /** Set for the kitchens of the stalls. */
        final Cooker.Dish dish;
        Kind(Supplier<Item> station) { this.station=station;dish=null; }
        Kind(Cooker.Dish dish) { station=()->Fair.item(dish.block);this.dish=dish; }
        ItemStack station() { return new ItemStack(station.get()); }
        ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath(ID,name().toLowerCase(Locale.ROOT)); }
        Component title() { return Component.translatable("works.japanese_festivals."+id().getPath()); }
    }
    static final int WIDTH=150,HEIGHT=88,MATERIALS=4,TOOLS=27,ARROW=84,RESULT=122,TEXT=51;

    static List<Works> all(Kind kind) {
        var list=new ArrayList<Works>();
        var paper=new ItemStack(Items.PAPER);
        if(kind==Kind.CASING) {
            list.add(new Works(kind,0,0,List.of(paper),List.of(kind.station()),new ItemStack(CASING.get())));
            return list;
        }
        if(kind.dish!=null) {
            var steps=kind.dish.steps.stream().filter(Cooker.Step.Add.class::isInstance).map(Cooker.Step.Add.class::cast).toList();
            for(int i=0;i<steps.getLast().items().size();i++) {
                int choice=i;
                list.add(new Works(kind,i,0,steps.stream().map(step->new ItemStack(step.items().get(Math.min(choice,step.items().size()-1)).get())).toList(),
                    List.of(kind.station()),kind.dish.result(i)));
            }
            return list;
        }
        for(int i=0;i<SHELLS.size();i++) switch(kind) {
            case STARS -> list.add(new Works(kind,i,0,List.of(new ItemStack(DyeItem.byColor(Shell.values()[i].dye),2),new ItemStack(Items.GUNPOWDER)),
                List.of(kind.station(),new ItemStack(SCOOP.get())),STARS.get().ofDesign(i).copyWithCount(3)));
            case PACKING -> list.add(new Works(kind,i,0,List.of(new ItemStack(CASING.get()),STARS.get().ofDesign(i).copyWithCount(3)),
                List.of(kind.station()),FILLED.get().ofDesign(i)));
            default -> {
                for(var size:Caliber.ORDER) {
                    var tools=new ArrayList<>(List.of(kind.station(),new ItemStack(BRUSH.get())));
                    if(size!=Caliber.FIVE) {
                        var gauge=new ItemStack(GAUGE.get());
                        size.apply(gauge);
                        tools.add(gauge);
                    }
                    list.add(new Works(kind,i,size.ordinal(),List.of(FILLED.get().ofDesign(i),paper),tools,Caliber.shell(i+32*size.ordinal())));
                }
            }
        }
        return list;
    }
    /** Items whose stacks differ only in their stored design or size. */
    static List<Item> variants() {
        var items=new ArrayList<Item>(List.of(STARS.get(),FILLED.get(),BARE.get(),GAUGE.get()));
        SHELLS.forEach(s->items.add(s.get()));
        return items;
    }
    static String variant(ItemStack stack) {
        return stack.getItem() instanceof ShellPart?"design"+ShellPart.design(stack):"size"+Caliber.read(stack).ordinal();
    }
    ResourceLocation id() { return kind.id().withSuffix("/"+Shell.values()[design].name().toLowerCase(Locale.ROOT)+"_"+size).withPrefix("/"); }
    List<Component> lines() {
        String key="works.japanese_festivals."+kind.id().getPath()+".step";
        if(kind==Kind.STARS && design>=10) key+="_sneak";
        if(kind==Kind.WRAPPING && size!=0) key+="_gauge";
        return Minecraft.getInstance().font.getSplitter().splitLines(Component.translatable(key),WIDTH-4,Style.EMPTY).stream()
            .<Component>map(line->Component.literal(line.getString())).toList();
    }
}
