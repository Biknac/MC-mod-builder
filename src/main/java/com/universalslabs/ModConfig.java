package com.universalslabs;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class ModConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue REQUIRE_SNEAK_FOR_BLOCKS = BUILDER
            .comment("If true, player must hold Sneak to mount a block onto a bottom slab.")
            .define("requireSneakForBlocks", false);

    public static final ModConfigSpec.BooleanValue REQUIRE_SNEAK_FOR_ITEMS = BUILDER
            .comment("If true, player must hold Sneak to place non-block items onto a bottom slab.")
            .define("requireSneakForItems", true);

    public static final ModConfigSpec.BooleanValue ALLOW_ANY_HALF_HEIGHT_BLOCK = BUILDER
            .comment("Detect non-standard modded terrain half-blocks by collision shape height (~0.5).")
            .define("allowAnyHalfHeightBlock", true);

    public static final ModConfigSpec.BooleanValue ENABLE_ENTITY_SNAPPING = BUILDER
            .comment("Snap newly spawned entities (vanilla and modded) down to y + 0.5 on bottom slabs.")
            .define("enableEntitySnapping", true);

    public static final ModConfigSpec.IntValue MAX_ITEMS_PER_SLAB = BUILDER
            .comment("Maximum number of loose items placed simultaneously on one bottom slab.")
            .defineInRange("maxItemsPerSlab", 4, 1, 16);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCK_BLACKLIST = BUILDER
            .comment("Block IDs that should never be mounted inside a slab host.")
            .defineListAllowEmpty("blockBlacklist", List.of(), () -> "", obj -> obj instanceof String);

    public static final ModConfigSpec SPEC = BUILDER.build();
}
