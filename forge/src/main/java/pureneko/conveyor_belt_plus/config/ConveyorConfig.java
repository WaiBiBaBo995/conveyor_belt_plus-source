package pureneko.conveyor_belt_plus.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Native Forge SERVER configuration: persistence, validation, reload and sync belong to the loader. */
public final class ConveyorConfig {
    public static final String FILE_NAME = "conveyor_belt_plus.toml";
    public static final int MAX_FILTER_RULES = 54;
    public static final int MAX_BATCH_ITEMS = 4096;
    public static final int MAX_SPLITTER_BUFFER = 1_048_576;
    public static final BatchMigration SPEC;
    public static final ForgeConfigSpec.DoubleValue[] SPEEDS = new ForgeConfigSpec.DoubleValue[3];
    public static final ForgeConfigSpec.IntValue[] ITEMS = new ForgeConfigSpec.IntValue[3];
    public static final ForgeConfigSpec.IntValue[] FILTER_LIMITS = new ForgeConfigSpec.IntValue[3];
    public static final ForgeConfigSpec.IntValue[] FLUID_AMOUNTS = new ForgeConfigSpec.IntValue[3];
    public static final ForgeConfigSpec.IntValue[] FLUID_FILTER_LIMITS = new ForgeConfigSpec.IntValue[3];
    public static final ForgeConfigSpec.IntValue SPLITTER_BUFFER;
    public static final ForgeConfigSpec.BooleanValue CHUTE_EXTRACTION_SIDES;
    public static final ForgeConfigSpec.DoubleValue MINIMUM_BELT_ANGLE;
    public static final ForgeConfigSpec.DoubleValue MINIMUM_BELT_TURN_RADIUS;
    public static final ForgeConfigSpec.IntValue MAX_SPAN;
    public static final ForgeConfigSpec.DoubleValue CHUTE_HARDNESS;
    public static final ForgeConfigSpec.DoubleValue BELT_HARDNESS;
    public static final ForgeConfigSpec.DoubleValue SPLITTER_HARDNESS;
    public static final ForgeConfigSpec.DoubleValue SUPPORT_HARDNESS;

    static {
        var builder = new ForgeConfigSpec.Builder();
        String[] names = {"standard", "advanced", "ultimate"};
        String[] chinese = {"普通", "高级", "终极"};
        int[] speed = {1, 2, 4}, filters = {5, 10, 15};
        for (int i = 0; i < names.length; i++) {
            FLUID_AMOUNTS[i] = builder.comment(chinese[i] + "流体接口/通用接口每批抽取上限（mB）。", "Fluid and universal interface batch limit in mB.")
                    .translation("config.conveyor_belt_plus.fluid_chute." + names[i] + ".millibuckets")
                    .defineInRange("fluid_chute." + names[i] + ".millibuckets", new int[]{1000, 16000, 64000}[i], 1, 1_048_576);
            FLUID_FILTER_LIMITS[i] = builder.comment(chinese[i] + "流体类型与流体标签规则数量；超出部分保留但不生效。", "Fluid type/tag rule limit; excess saved rules remain inactive.")
                    .translation("config.conveyor_belt_plus.fluid_chute." + names[i] + ".filters")
                    .defineInRange("fluid_chute." + names[i] + ".filters", filters[i], 1, MAX_FILTER_RULES);
            String speedKey = "belt." + names[i] + ".speed";
            String batchPrefix = "chute." + names[i] + ".";

            String filtersKey = "chute." + names[i] + ".filters";
            SPEEDS[i] = builder.comment(chinese[i] + "传送带速度（格/秒），范围 0.1～64。",
                            names[i] + " belt speed in blocks/second, 0.1..64.")
                    .translation("config.conveyor_belt_plus." + speedKey).defineInRange(speedKey, (double) speed[i], .1, 64);
            ITEMS[i] = builder.comment(chinese[i] + "物品接口和通用接口每批输出的物品件数上限。仅合并物品和组件相同的槽位。",
                            names[i] + " item and universal chute batch limit in individual items with identical components.")
                    .translation("config.conveyor_belt_plus." + batchPrefix + "items")
                    .defineInRange(batchPrefix + "items", 64, 1, MAX_BATCH_ITEMS);
            FILTER_LIMITS[i] = builder.comment(chinese[i] + "接口过滤规则上限，物品、标签、组件规则共用；降低上限不会删除已有规则。",
                            names[i] + " chute shared item/tag/component rule limit; excess saved rules remain inactive.")
                    .translation("config.conveyor_belt_plus." + filtersKey).defineInRange(filtersKey, filters[i], 1, MAX_FILTER_RULES);
        }
        SPLITTER_BUFFER = builder.comment("分流器单种物品缓存上限（个），默认 512；降低容量不会删除已有物品。",
                        "Splitter buffer capacity in individual items, default 512; reducing it never deletes stored items.")
                .translation("config.conveyor_belt_plus.splitter.buffer_items").defineInRange("splitter.buffer_items", 512, 1, MAX_SPLITTER_BUFFER);
        CHUTE_EXTRACTION_SIDES = builder.comment("启用接口抽取方向设置（默认开启），允许多选所贴容器的六个面；仍遵守容器该面的抽取限制。",
                        "Enable chute extraction-side selection (default true); selected faces still obey the container's sided extraction rules.",
                        "关闭时隐藏设置面板并恢复只从接口贴着的面抽取；保存的选择不会删除，不影响向容器输入的方向。",
                        "When disabled, hide the panel and use only the attached face; preserve saved selections and leave insertion unchanged.")
                .translation("config.conveyor_belt_plus.chute.extraction_sides_enabled")
                .define("chute.extraction_sides_enabled", true);
        MINIMUM_BELT_ANGLE = builder.comment("传送带允许放置的最小坡度角（度），按相邻端点/支架之间的垂直落差和水平距离分别计算；0 表示不限制。",
                        "Minimum incline angle in degrees for each endpoint-to-support section; 0 disables the limit.")
                .translation("config.conveyor_belt_plus.belt.minimum_angle")
                .defineInRange("belt.minimum_angle", 0.0, 0.0, 90.0);
        MINIMUM_BELT_TURN_RADIUS = builder.comment("传送带允许放置的最小局部转弯半径（格）；0 表示不限制。",
                        "Minimum local turn radius in blocks required to place a belt; 0 disables the limit.")
                .translation("config.conveyor_belt_plus.belt.minimum_turn_radius")
                .defineInRange("belt.minimum_turn_radius", 1.25, 0.0, 64.0);
        MAX_SPAN = builder.comment("每个传送带物品可铺设的长度（格）。每满一段自动布置支架，0 关闭限制。仅影响新建线路。",
                        "Blocks per belt item and automatic support interval. Zero disables the limit. New routes only.")
                .translation("config.conveyor_belt_plus.belt.max_span")
                .defineInRange("belt.max_span", 16, 0, 1_048_576);
        CHUTE_HARDNESS = builder.comment("各等级物品、流体和通用接口的硬度。数值越大，挖掘越慢。",
                        "All tiers of item, fluid and universal chutes. Higher hardness takes longer to mine.")
                .translation("config.conveyor_belt_plus.mining.chute_hardness")
                .defineInRange("mining.chute_hardness", 3.0, 0.1, 64.0);
        BELT_HARDNESS = builder.comment("传送带带面的硬度。数值越大，挖掘越慢。",
                        "Belt surface. Higher hardness takes longer to mine.")
                .translation("config.conveyor_belt_plus.mining.belt_hardness")
                .defineInRange("mining.belt_hardness", 2.0, 0.1, 64.0);
        SPLITTER_HARDNESS = builder.comment("物流分流器的硬度。数值越大，挖掘越慢。",
                        "Splitter. Higher hardness takes longer to mine.")
                .translation("config.conveyor_belt_plus.mining.splitter_hardness")
                .defineInRange("mining.splitter_hardness", 3.0, 0.1, 64.0);
        SUPPORT_HARDNESS = builder.comment("传送带支架的硬度。数值越大，挖掘越慢。",
                        "Belt support. Higher hardness takes longer to mine.")
                .translation("config.conveyor_belt_plus.mining.support_hardness")
                .defineInRange("mining.support_hardness", 2.0, 0.1, 64.0);
        SPEC = new BatchMigration(builder.build());
    }

    private ConveyorConfig() {}
    private static <T> T value(ForgeConfigSpec.ConfigValue<T> entry) {
        // Tooltips may render at the title screen, before a SERVER config is available.
        return SPEC.isLoaded() ? entry.get() : entry.getDefault();
    }
    /** Preserve vanilla tool, enchantment and event modifiers when applying the synced server hardness. */
    public static float miningScale(float baseHardness, ForgeConfigSpec.DoubleValue entry) {
        double hardness = value(entry);
        if (!Double.isFinite(hardness) || hardness <= 0) hardness = entry.getDefault();
        return baseHardness / (float) hardness;
    }
    public static float beltSpeed(int tier) {
        var entry = SPEEDS[net.minecraft.util.Mth.clamp(tier, 1, 3) - 1];
        double speed = value(entry);
        // Forge's numeric range correction leaves TOML nan unchanged; never feed it to transport math.
        return Double.isFinite(speed) ? (float) speed : entry.getDefault().floatValue();
    }
    public static int chuteItems(int tier) { return value(ITEMS[net.minecraft.util.Mth.clamp(tier, 1, 3) - 1]); }
    public static int chuteFilters(int tier) { return value(FILTER_LIMITS[net.minecraft.util.Mth.clamp(tier, 1, 3) - 1]); }
    public static int fluidAmount(int tier) { return value(FLUID_AMOUNTS[net.minecraft.util.Mth.clamp(tier, 1, 3) - 1]); }
    public static int fluidFilters(int tier) { return value(FLUID_FILTER_LIMITS[net.minecraft.util.Mth.clamp(tier, 1, 3) - 1]); }
    public static int splitterBufferItems() { return value(SPLITTER_BUFFER); }
    public static int maxSpan() { return value(MAX_SPAN); }
    public static boolean extractionSidesEnabled() { return value(CHUTE_EXTRACTION_SIDES); }
    public static double minimumBeltAngle() {
        double angle = value(MINIMUM_BELT_ANGLE);
        return Double.isFinite(angle) ? angle : MINIMUM_BELT_ANGLE.getDefault();
    }
    public static double minimumBeltTurnRadius() {
        double radius = value(MINIMUM_BELT_TURN_RADIUS);
        return Double.isFinite(radius) ? radius : MINIMUM_BELT_TURN_RADIUS.getDefault();
    }
}
