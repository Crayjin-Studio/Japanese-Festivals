package net.japanesefestivals;

import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.subtypes.*;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Loaded by JEI only. */
@JeiPlugin
public final class WorksJei implements IModPlugin {
    private static final Map<Works.Kind,RecipeType<Works>> TYPES=new EnumMap<>(Works.Kind.class);
    static {
        for(var kind:Works.Kind.values()) TYPES.put(kind,new RecipeType<>(kind.id(),Works.class));
    }
    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(Festivals.ID,"works"); }
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        var interpreter=new ISubtypeInterpreter<ItemStack>() {
            @Override public Object getSubtypeData(ItemStack stack,UidContext context) { return Works.variant(stack); }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack,UidContext context) { return Works.variant(stack); }
        };
        Works.variants().forEach(item->registration.registerSubtypeInterpreter(item,interpreter));
    }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        for(var kind:Works.Kind.values()) registration.addRecipeCategories(new Category(kind,registration.getJeiHelpers().getGuiHelper()));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        TYPES.forEach((kind,type)->registration.addRecipes(type,Works.all(kind)));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        TYPES.forEach((kind,type)->registration.addRecipeCatalyst(kind.station(),type));
    }

    private record Category(Works.Kind kind,IDrawable icon) implements IRecipeCategory<Works> {
        Category(Works.Kind kind,IGuiHelper gui) { this(kind,gui.createDrawableItemStack(kind.station())); }
        @Override public RecipeType<Works> getRecipeType() { return TYPES.get(kind); }
        @Override public Component getTitle() { return kind.title(); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return Works.WIDTH; }
        @Override public int getHeight() { return Works.HEIGHT; }
        @Override public ResourceLocation getRegistryName(Works work) { return work.id(); }
        @Override public void setRecipe(IRecipeLayoutBuilder builder,Works work,IFocusGroup focuses) {
            int x=4;
            for(var stack:work.materials()) {
                builder.addInputSlot(x,Works.MATERIALS+1).setStandardSlotBackground().addItemStack(stack);
                x+=20;
            }
            x=4;
            for(var stack:work.tools()) {
                builder.addSlot(RecipeIngredientRole.CATALYST,x,Works.TOOLS+1).setStandardSlotBackground().addItemStack(stack);
                x+=20;
            }
            builder.addOutputSlot(Works.RESULT,16).setOutputSlotBackground().addItemStack(work.result());
        }
        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras,Works work,IFocusGroup focuses) {
            extras.addRecipeArrow(Works.ARROW,16);
            int y=Works.TEXT;
            for(var line:work.lines()) {
                extras.addText(line,Works.WIDTH-4,10).setPosition(3,y).setColor(0x505050);
                y+=9;
            }
        }
    }
}
