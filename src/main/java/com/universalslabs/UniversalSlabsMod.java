package com.universalslabs;

import com.mojang.logging.LogUtils;
import com.universalslabs.event.ModEvents;
import com.universalslabs.registry.ModBlockEntities;
import com.universalslabs.registry.ModBlocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(UniversalSlabsMod.MOD_ID)
public class UniversalSlabsMod {
    public static final String MOD_ID = "universalslabs";
    public static final Logger LOGGER = LogUtils.getLogger();

    public UniversalSlabsMod(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);

        modContainer.registerConfig(Type.COMMON, ModConfig.SPEC);
        NeoForge.EVENT_BUS.register(ModEvents.class);

        LOGGER.info("Universal Slabs initialized.");
    }
}
