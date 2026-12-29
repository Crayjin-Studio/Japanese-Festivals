package net.japanesefestivals;

import dev.emi.emi.api.*;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.*;
import net.minecraft.network.chat.Component;

/** Loaded by EMI only. */
@EmiEntrypoint
public final class WorksEmi implements EmiPlugin {
    @Override public void register(EmiRegistry registry) {
        for(var item:Works.variants()) registry.setDefaultComparison((Object)item,Comparison.compareComponents());
        for(var kind:Works.Kind.values()) {
            var station=EmiStack.of(kind.station());
            var category=new EmiRecipeCategory(kind.id(),station) {
                @Override public Component getName() { return kind.title(); }
            };
            registry.addCategory(category);
            registry.addWorkstation(category,station);
            for(var work:Works.all(kind)) registry.addRecipe(new Page(category,work));
        }
    }

    private static final class Page extends BasicEmiRecipe {
        private final Works work;
        Page(EmiRecipeCategory category,Works work) {
            super(category,work.id(),Works.WIDTH,Works.HEIGHT);
            this.work=work;
            work.materials().forEach(stack->inputs.add(EmiStack.of(stack)));
            // Shown and searchable as tools, but not consumed.
            work.tools().forEach(stack->catalysts.add(EmiStack.of(stack)));
            outputs.add(EmiStack.of(work.result()));
        }
        @Override public void addWidgets(WidgetHolder widgets) {
            int x=3;
            for(var stack:inputs) { widgets.addSlot(stack,x,Works.MATERIALS);x+=20; }
            x=3;
            for(var stack:catalysts) { widgets.addSlot(stack,x,Works.TOOLS).catalyst(true);x+=20; }
            widgets.addTexture(EmiTexture.EMPTY_ARROW,Works.ARROW,16);
            widgets.addSlot(outputs.getFirst(),Works.RESULT-5,12).large(true).recipeContext(this);
            int y=Works.TEXT;
            for(var line:work.lines()) { widgets.addText(line,3,y,0x505050,false);y+=9; }
        }
    }
}
