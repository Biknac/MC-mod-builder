package com.universalslabs.registry;

import com.universalslabs.UniversalSlabsMod;
import com.universalslabs.block.SlabCapBlock;
import com.universalslabs.block.SlabHostBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(UniversalSlabsMod.MOD_ID);

    public static final DeferredBlock<Block> SLAB_HOST = BLOCKS.register("slab_host",
            () -> new SlabHostBlock(BlockBehaviour.Properties.of()
                    .strength(1.5F, 6.0F)
                    .noOcclusion()
                    .dynamicShape()));

    public static final DeferredBlock<Block> SLAB_CAP = BLOCKS.register("slab_cap",
            () -> new SlabCapBlock(BlockBehaviour.Properties.of()
                    .strength(1.5F, 6.0F)
                    .noOcclusion()
                    .dynamicShape()));
}
