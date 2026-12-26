package pureneko.conveyor_belt_plus.blocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.RegistryAccess;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.util.ExtractionSide;
import pureneko.conveyor_belt_plus.util.RedstoneControl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Immutable tool component. Only editable configuration travels with the item. */
public record ChuteConfiguration(Optional<Page> items, Optional<Page> fluids) {
    public CompoundTag write() {
        var tag = new CompoundTag();
        items.ifPresent(page -> tag.put("items", page.write()));
        fluids.ifPresent(page -> tag.put("fluids", page.write()));
        return tag;
    }

    public static ChuteConfiguration read(CompoundTag tag) {
        return new ChuteConfiguration(Page.read(tag, "items"), Page.read(tag, "fluids"));
    }
    public static ChuteConfiguration copy(ChuteBlockEntity chute, RegistryAccess lookup) {
        return new ChuteConfiguration(Page.capture(chute, false, lookup), Page.capture(chute, true, lookup));
    }

    public enum Result { ITEMS, FLUIDS, BOTH, INCOMPATIBLE, TOO_MANY_ITEMS, TOO_MANY_FLUIDS }

    public record Page(boolean whitelist, int sides, int mode, List<String> rules) {
        public Page {
            if (!ExtractionSide.validMask(sides) || mode < 0 || mode >= RedstoneControl.Mode.values().length
                    || rules.size() > ConveyorConfig.MAX_FILTER_RULES
                    || rules.stream().anyMatch(rule -> rule.length() > FilterRule.MAX_TEXT))
                throw new IllegalArgumentException("Invalid chute settings");
            rules = List.copyOf(rules);
        }

        private CompoundTag write() {
            var tag = new CompoundTag();
            tag.putBoolean("whitelist", whitelist);
            tag.putInt("sides", sides);
            tag.putInt("redstone", mode);
            var list = new ListTag();
            for (String rule : rules) list.add(StringTag.valueOf(rule));
            tag.put("rules", list);
            return tag;
        }

        private static Optional<Page> read(CompoundTag root, String key) {
            if (!root.contains(key)) return Optional.empty();
            var tag = root.getCompound(key);
            if (!tag.contains("whitelist", Tag.TAG_BYTE) || !tag.contains("sides", Tag.TAG_INT)
                    || !tag.contains("redstone", Tag.TAG_INT) || !(tag.get("rules") instanceof ListTag list)
                    || list.size() > ConveyorConfig.MAX_FILTER_RULES
                    || !list.isEmpty() && list.getElementType() != Tag.TAG_STRING)
                throw new IllegalArgumentException("Invalid chute configuration");
            var rules = new ArrayList<String>(list.size());
            for (int i = 0; i < list.size(); i++) rules.add(list.getString(i));
            return Optional.of(new Page(tag.getBoolean("whitelist"), tag.getInt("sides"), tag.getInt("redstone"), rules));
        }
        static Optional<Page> capture(ChuteBlockEntity chute, boolean fluid, RegistryAccess lookup) {
            if (!chute.getKind().supports(fluid)) return Optional.empty();
            var rules = new ArrayList<String>();
            for (int i = 0; i < chute.getFilterSlotCount(fluid); i++) {
                var rule = chute.getRule(fluid, i);
                rules.add(rule.isEmpty() ? "" : rule.toText(lookup));
            }
            return Optional.of(new Page(chute.isWhitelistMode(fluid), chute.getExtractionSides(fluid),
                    chute.getRedstoneMode(fluid).ordinal(), rules));
        }

        int used() { return (int) rules.stream().filter(rule -> !rule.isEmpty()).count(); }

        FilterRule[] decode(boolean fluid, int capacity, RegistryAccess lookup) {
            var result = new FilterRule[capacity];
            Arrays.fill(result, FilterRule.EMPTY);
            int free = 0;
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).isEmpty()) continue;
                var rule = FilterRule.fromText(rules.get(i), lookup);
                if (rule.isEmpty() || rule.isFluidRule() != fluid) throw new IllegalArgumentException("Wrong rule type");
                rule.toText(lookup);
                // Keep positions where possible. Only relocate rules beyond a smaller target's last slot.
                if (i < capacity) result[i] = rule;
                else {
                    while (!result[free].isEmpty()) free++;
                    result[free++] = rule;
                }
            }
            return result;
        }
    }
}
