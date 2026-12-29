package com.universalslabs.util;

import com.universalslabs.ModConfig;
import com.universalslabs.block.SlabCapBlock;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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

    /**
     * Returns true when a SlabCapBlock(offset=1) represents a flat half-height top surface
     * (e.g. the upper half of a full block mounted on a bottom slab) that can support stacked blocks.
     */
    public static boolean canStackOnCap(BlockGetter level, BlockPos capPos, BlockState capState) {
        if (!capState.is(ModBlocks.SLAB_CAP.get())) return false;
        if (capState.getValue(SlabCapBlock.OFFSET) != 1) return false;
        if (!(level.getBlockEntity(capPos.below()) instanceof SlabHostBlockEntity host)) return false;
        if (host.getMountedState().isAir() || !host.getUpperMountedState().isAir()) return false;

        VoxelShape mountedShape;
        if (level instanceof Level lvl) {
            try (var ignored = SlabDelegationContext.enterPair(lvl, host, host.getLinkedPartnerHost())) {
                mountedShape = host.getMountedState().getShape(lvl, capPos.below());
            }
        } else {
            mountedShape = host.getMountedState().getShape(level, capPos.below());
        }

        VoxelShape upperSlice = ShapeHelper.getUpperSlice(mountedShape);
        if (upperSlice.isEmpty()) return false;
        AABB bounds = upperSlice.bounds();
        return bounds.minY <= 0.05
                && bounds.maxY >= 0.40 && bounds.maxY <= 0.60
                && bounds.minX <= 0.10 && bounds.maxX >= 0.90
                && bounds.minZ <= 0.10 && bounds.maxZ >= 0.90;
    }

    /**
     * Matches either a normal bottom slab OR a flat SlabCapBlock(offset=1) above a mounted block.
     */
    public static boolean isHalfSurface(BlockGetter level, BlockPos pos, BlockState state) {
        return isBottomSlab(level, pos, state) || canStackOnCap(level, pos, state);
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
