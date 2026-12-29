package com.universalslabs.registry;

import com.universalslabs.UniversalSlabsMod;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, UniversalSlabsMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlabHostBlockEntity>> SLAB_HOST =
            BLOCK_ENTITIES.register("slab_host",
                    () -> BlockEntityType.Builder.of(SlabHostBlockEntity::new, ModBlocks.SLAB_HOST.get()).build(null));
}
