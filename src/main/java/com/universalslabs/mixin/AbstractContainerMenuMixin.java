package com.universalslabs.mixin;

import com.universalslabs.block.entity.SlabHostBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Inject(method = "stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void universalslabs$stillValid(ContainerLevelAccess access, Player player, Block targetBlock,
                                                  CallbackInfoReturnable<Boolean> cir) {
        Boolean valid = access.evaluate((level, pos) -> {
            if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
                return host.getMountedState().is(targetBlock)
                        && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
            }
            return false;
        }, false);
        if (Boolean.TRUE.equals(valid)) {
            cir.setReturnValue(true);
        }
    }
}
