package net.japanesefestivals;

import java.util.*;
import me.shedaniel.math.*;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.widgets.*;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.*;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.*;
import me.shedaniel.rei.forge.REIPluginClient;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Loaded by REI only. */
@REIPluginClient
public final class WorksRei implements REIClientPlugin {
    private static CategoryIdentifier<Page> id(Works.Kind kind) { return CategoryIdentifier.of(kind.id()); }

    @Override public void registerItemComparators(me.shedaniel.rei.api.common.entry.comparison.ItemComparatorRegistry registry) {
        registry.register((context,stack)->Works.variant(stack).hashCode(),Works.variants().toArray(Item[]::new));
    }
    @Override public void registerCategories(CategoryRegistry registry) {
        for(var kind:Works.Kind.values()) {
            registry.add(new Category(kind));
            registry.addWorkstations(id(kind),EntryStacks.of(kind.station()));
        }
    }
    @Override public void registerDisplays(DisplayRegistry registry) {
        for(var kind:Works.Kind.values()) for(var work:Works.all(kind)) registry.add(new Page(work));
    }

    private record Page(Works work) implements Display {
        @Override public List<EntryIngredient> getInputEntries() { return work.materials().stream().map(EntryIngredients::of).toList(); }
        @Override public List<EntryIngredient> getOutputEntries() { return List.of(EntryIngredients.of(work.result())); }
        @Override public CategoryIdentifier<?> getCategoryIdentifier() { return id(work.kind()); }
        @Override public Optional<ResourceLocation> getDisplayLocation() { return Optional.of(work.id()); }
    }
    private record Category(Works.Kind kind) implements DisplayCategory<Page> {
        @Override public CategoryIdentifier<? extends Page> getCategoryIdentifier() { return id(kind); }
        @Override public Component getTitle() { return kind.title(); }
        @Override public Renderer getIcon() { return EntryStacks.of(kind.station()); }
        @Override public int getDisplayWidth(Page page) { return Works.WIDTH+10; }
        @Override public int getDisplayHeight() { return Works.HEIGHT+8; }
        @Override public List<Widget> setupDisplay(Page page,Rectangle bounds) {
            var work=page.work;
            int left=bounds.x+5,top=bounds.y+4;
            var widgets=new ArrayList<Widget>();
            widgets.add(Widgets.createRecipeBase(bounds));
            int x=left+4;
            for(var stack:work.materials()) {
                widgets.add(Widgets.createSlot(new Point(x,top+Works.MATERIALS+1)).entry(EntryStacks.of(stack)).markInput());
                x+=20;
            }
            x=left+4;
            for(var stack:work.tools()) {
                widgets.add(Widgets.createSlot(new Point(x,top+Works.TOOLS+1)).entry(EntryStacks.of(stack)));
                x+=20;
            }
            widgets.add(Widgets.createArrow(new Point(left+Works.ARROW,top+16)));
            var out=new Point(left+Works.RESULT,top+16);
            widgets.add(Widgets.createResultSlotBackground(out));
            widgets.add(Widgets.createSlot(out).entry(EntryStacks.of(work.result())).disableBackground().markOutput());
            int y=top+Works.TEXT;
            for(var line:work.lines()) {
                widgets.add(Widgets.createLabel(new Point(left+3,y),line).leftAligned().noShadow().color(0xff505050,0xffbbbbbb));
                y+=9;
            }
            return widgets;
        }
    }
}
