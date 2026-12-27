package net.japanesefestivals;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class ShellPart extends Item {
    ShellPart() { super(new Item.Properties().stacksTo(16)); }

    ItemStack ofDesign(int design) {
        var stack=new ItemStack(this);
        if (design!=0) CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt("Design",design));
        return stack;
    }

    static int design(ItemStack stack) {
        int id=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt("Design");
        return id>=0 && id<Festivals.SHELLS.size()?id:0;
    }

    @Override public Component getName(ItemStack stack) {
        String kind=Festivals.SHELLS.get(design(stack)).getId().getPath();
        return Component.translatable(getDescriptionId(),Component.translatable("bench.japanese_festivals."+kind));
    }
}
