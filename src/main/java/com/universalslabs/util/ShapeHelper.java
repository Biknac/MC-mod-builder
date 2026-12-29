package com.universalslabs.util;

import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShapeHelper {
    private static final VoxelShape UNIT_CUBE = Shapes.box(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);

    private ShapeHelper() {}

    /**
     * Slice occupying [0.5, 1.0] inside slabPos after shifting mountedShape up by +0.5 Y.
     */
    public static VoxelShape getLowerSlice(VoxelShape mountedShape) {
        if (mountedShape.isEmpty()) return Shapes.empty();
        VoxelShape shifted = mountedShape.move(0.0, 0.5, 0.0);
        return Shapes.joinUnoptimized(shifted, UNIT_CUBE, BooleanOp.AND).optimize();
    }

    /**
     * Slice occupying [0.0, 1.0] inside slabPos.above() after shifting mountedShape up by +0.5 Y.
     */
    public static VoxelShape getUpperSlice(VoxelShape mountedShape) {
        if (mountedShape.isEmpty()) return Shapes.empty();
        VoxelShape shiftedToAbove = mountedShape.move(0.0, -0.5, 0.0);
        return Shapes.joinUnoptimized(shiftedToAbove, UNIT_CUBE, BooleanOp.AND).optimize();
    }
}
