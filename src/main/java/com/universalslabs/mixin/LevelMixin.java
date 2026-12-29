package com.universalslabs.mixin;

import com.universalslabs.util.SlabDelegationContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {

    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void universalslabs$getBlockState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (SlabDelegationContext.ACTIVE_DEPTH.get() == 0) return;
        SlabDelegationContext.Frame frame = SlabDelegationContext.findActive((Level) (Object) this, pos);
        if (frame != null && !frame.overrideState().isAir()) {
            cir.setReturnValue(frame.overrideState());
        }
    }

    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void universalslabs$getBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (SlabDelegationContext.ACTIVE_DEPTH.get() == 0) return;
        SlabDelegationContext.Frame frame = SlabDelegationContext.findActive((Level) (Object) this, pos);
        if (frame != null && frame.host() != null) {
            BlockEntity mounted = frame.host().getMountedBlockEntity();
            if (mounted != null) {
                cir.setReturnValue(mounted);
            }
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void universalslabs$setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (SlabDelegationContext.ACTIVE_DEPTH.get() == 0) return;
        SlabDelegationContext.Frame frame = SlabDelegationContext.findActive((Level) (Object) this, pos);
        if (frame != null) {
            if (!frame.suppressSetBlock() && frame.host() != null) {
                frame.host().updateMountedStateFromDelegation(state);
            }
            cir.setReturnValue(true);
        }
    }
}
