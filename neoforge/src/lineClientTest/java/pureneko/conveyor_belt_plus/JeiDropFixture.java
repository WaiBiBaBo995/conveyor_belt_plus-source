package pureneko.conveyor_belt_plus;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import pureneko.conveyor_belt_plus.blocks.SplitterValve;
import pureneko.conveyor_belt_plus.client.screens.SplitterScreen;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

/** Test-only JEI observer. Query the real registry and deliver a typed drop at the painted slot centre. */
@JeiPlugin
public final class JeiDropFixture implements IModPlugin {
    private static IJeiRuntime runtime;

    @Override public ResourceLocation getPluginUid() { return ConveyorBeltPlus.id("test_splitter_drop"); }
    @Override public void onRuntimeAvailable(IJeiRuntime value) { runtime = value; }
    @Override public void onRuntimeUnavailable() { runtime = null; }

    public static void drop(SplitterScreen screen, int slot, ItemStack stack) {
        if (runtime == null) throw new AssertionError("JEI did not discover the line test observer");
        if (slot < 0 || slot >= SplitterValve.SLOTS) throw new AssertionError("Invalid filter slot " + slot);
        var ingredient = runtime.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK, stack)
                .orElseThrow(() -> new AssertionError("Invalid JEI ingredient " + stack));
        var handlers = runtime.getScreenHelper().getGhostIngredientHandlers(screen);
        int x = screen.getGuiLeft() + 88 + slot * 18;
        int y = screen.getGuiTop() + 92;
        for (var handler : handlers) {
            var targets = handler.getTargetsTyped(screen, ingredient, true);
            if (targets.isEmpty()) continue;
            try {
                if (targets.size() != SplitterValve.SLOTS) throw new AssertionError("JEI expected five ghost targets");
                var hits = targets.stream().filter(target -> target.getArea().contains(x, y)).toList();
                if (hits.size() != 1 || hits.getFirst() != targets.get(slot))
                    throw new AssertionError("JEI target does not coincide with painted slot " + slot);
                var area = hits.getFirst().getArea();
                if (area.getX() != x - 9 || area.getY() != y - 9 || area.getWidth() != 18 || area.getHeight() != 18)
                    throw new AssertionError("JEI ghost hitbox must cover the whole 18x18 vanilla slot");
                hits.getFirst().accept(ingredient.getIngredient());
                return;
            } finally {
                handler.onComplete();
            }
        }
        throw new AssertionError("No JEI handler for SplitterScreen");
    }
}
