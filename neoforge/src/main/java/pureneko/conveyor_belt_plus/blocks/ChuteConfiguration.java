package pureneko.conveyor_belt_plus.blocks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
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
    public static final Codec<ChuteConfiguration> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Page.CODEC.optionalFieldOf("items").forGetter(ChuteConfiguration::items),
            Page.CODEC.optionalFieldOf("fluids").forGetter(ChuteConfiguration::fluids)
    ).apply(builder, ChuteConfiguration::new));

    public static ChuteConfiguration copy(ChuteBlockEntity chute, HolderLookup.Provider lookup) {
        return new ChuteConfiguration(Page.capture(chute, false, lookup), Page.capture(chute, true, lookup));
    }

    public enum Result { ITEMS, FLUIDS, BOTH, INCOMPATIBLE, TOO_MANY_ITEMS, TOO_MANY_FLUIDS }

    public record Page(boolean whitelist, int sides, int mode, List<String> rules) {
        static final Codec<Page> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                Codec.BOOL.fieldOf("whitelist").forGetter(Page::whitelist),
                Codec.intRange(0, ExtractionSide.ALL_MASK).fieldOf("sides").forGetter(Page::sides),
                Codec.intRange(0, RedstoneControl.Mode.values().length - 1).fieldOf("redstone").forGetter(Page::mode),
                Codec.sizeLimitedString(FilterRule.MAX_TEXT).sizeLimitedListOf(ConveyorConfig.MAX_FILTER_RULES)
                        .fieldOf("rules").forGetter(Page::rules)
        ).apply(builder, Page::new));

        public Page { rules = List.copyOf(rules); }

        static Optional<Page> capture(ChuteBlockEntity chute, boolean fluid, HolderLookup.Provider lookup) {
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

        FilterRule[] decode(boolean fluid, int capacity, HolderLookup.Provider lookup) {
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
