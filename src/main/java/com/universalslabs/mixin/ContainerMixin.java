package com.universalslabs.mixin;

import com.universalslabs.block.entity.SlabHostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Container.class)
public interface ContainerMixin {

    @Inject(method = "stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",
            at = @At("HEAD"), cancellable = true)
    private static void universalslabs$stillValidBlockEntity(BlockEntity blockEntity, Player player, float distance,
                                                             CallbackInfoReturnable<Boolean> cir) {
        Level level = blockEntity.getLevel();
        if (level == null) return;
        BlockPos pos = blockEntity.getBlockPos();
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host
                && host.getMountedBlockEntity() == blockEntity) {
            cir.setReturnValue(player.canInteractWithBlock(pos, distance));
        }
    }
}
