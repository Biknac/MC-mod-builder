package com.universalslabs.util;

import com.universalslabs.ModConfig;
import com.universalslabs.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SlabDetector {
    private SlabDetector() {}

    public static boolean isBottomSlab(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.is(ModBlocks.SLAB_HOST.get()) || state.is(ModBlocks.SLAB_CAP.get())) {
            return false;
        }

        // 1. Standard vanilla & modded SlabBlock
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            return state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM;
        }

        // 2. Modded slabs with custom EnumProperty named "type" having "bottom"
        if (state.is(BlockTags.SLABS)) {
            for (Property<?> prop : state.getProperties()) {
                if (prop.getName().equals("type")) {
                    Object val = state.getValue(prop);
                    if (val.toString().equalsIgnoreCase("bottom")) {
                        return true;
                    }
                }
            }
        }

        // 3. Any custom terrain half-block whose collision box ends near y = 0.5
        if (ModConfig.ALLOW_ANY_HALF_HEIGHT_BLOCK.get()) {
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                AABB bounds = shape.bounds();
                return bounds.minY <= 0.05
                        && bounds.maxY >= 0.40 && bounds.maxY <= 0.60
                        && bounds.minX <= 0.10 && bounds.maxX >= 0.90
                        && bounds.minZ <= 0.10 && bounds.maxZ >= 0.90;
            }
        }

        return false;
    }

    public static boolean isMountableBlock(Block block) {
        if (block == ModBlocks.SLAB_HOST.get() || block == ModBlocks.SLAB_CAP.get()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return !ModConfig.BLOCK_BLACKLIST.get().contains(id.toString());
    }

    public static boolean isVerticalDoubleBlock(Block block, BlockState state) {
        return block instanceof DoorBlock
                || block instanceof DoublePlantBlock
                || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    public static boolean isBedBlock(Block block, BlockState state) {
        return block instanceof BedBlock
                || state.hasProperty(BlockStateProperties.BED_PART);
    }
}
