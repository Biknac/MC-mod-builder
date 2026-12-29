package com.universalslabs.util;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;

public record PlacedItem(ItemStack stack, float localX, float localZ, float yaw, boolean upright) {

    public static boolean shouldRenderUpright(ItemStack stack) {
        return stack.getItem() instanceof SwordItem
                || stack.getItem() instanceof DiggerItem
                || stack.getItem() instanceof BlockItem;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (!stack.isEmpty()) {
            tag.put("Item", stack.save(registries));
        }
        tag.putFloat("X", localX);
        tag.putFloat("Z", localZ);
        tag.putFloat("Yaw", yaw);
        tag.putBoolean("Upright", upright);
        return tag;
    }

    public static PlacedItem load(CompoundTag tag, HolderLookup.Provider registries) {
        ItemStack stack = tag.contains("Item")
                ? ItemStack.parseOptional(registries, tag.getCompound("Item"))
                : ItemStack.EMPTY;
        float x = tag.getFloat("X");
        float z = tag.getFloat("Z");
        float yaw = tag.getFloat("Yaw");
        boolean upright = tag.getBoolean("Upright");
        return new PlacedItem(stack, x, z, yaw, upright);
    }
}
