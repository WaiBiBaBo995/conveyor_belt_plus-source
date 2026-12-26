package pureneko.conveyor_belt_plus.blocks;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.filter.FilterRules;
import pureneko.conveyor_belt_plus.util.ItemRate;

/** Item-only controls stored by world direction, independent of the current connection. */
public final class SplitterValve {
    public static final int SLOTS = 5;
    private boolean enabled = true;
    private boolean whitelist;
    private final FilterRules rules = new FilterRules();
    final ItemRate input = new ItemRate();
    final ItemRate output = new ItemRate();

    public boolean enabled() { return enabled; }
    public boolean whitelist() { return whitelist; }
    public int inputRate() { return input.limit(); }
    public int outputRate() { return output.limit(); }
    public FilterRule rule(int slot) { return rules.get(slot); }
    public boolean allows(ItemStack stack) {
        // An unconfigured splitter face remains open in either mode. Chutes keep their own semantics.
        return enabled && (rules.used(SLOTS) == 0 || rules.allows(stack, SLOTS, whitelist));
    }
    public boolean isDefault() {
        return enabled && !whitelist && inputRate() == -1 && outputRate() == -1 && rules.used(SLOTS) == 0;
    }

    void configure(boolean enabled, int in, int out, boolean whitelist) {
        this.enabled = enabled;
        this.whitelist = whitelist;
        input.set(in);
        output.set(out);
    }

    boolean setRule(int slot, FilterRule rule) {
        return !rule.isFluidRule() && rules.set(slot, SLOTS, rule);
    }

    public CompoundTag save(RegistryAccess lookup) {
        var tag = new CompoundTag();
        tag.putBoolean("enabled", enabled);
        tag.putBoolean("whitelist", whitelist);
        tag.putInt("in", inputRate());
        tag.putInt("out", outputRate());
        rules.write(tag, lookup);
        return tag;
    }

    public void load(CompoundTag tag, RegistryAccess lookup) {
        configure(!tag.contains("enabled") || tag.getBoolean("enabled"),
                readRate(tag, "in"), readRate(tag, "out"), tag.getBoolean("whitelist"));
        rules.read(tag, lookup);
    }

    private static int readRate(CompoundTag tag, String key) {
        return tag.contains(key) ? net.minecraft.util.Mth.clamp(tag.getInt(key), ItemRate.UNLIMITED, ItemRate.MAX) : ItemRate.UNLIMITED;
    }
}
