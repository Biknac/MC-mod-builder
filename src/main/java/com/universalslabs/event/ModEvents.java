package com.universalslabs.event;

import com.universalslabs.ModConfig;
import com.universalslabs.block.SlabHostBlock;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.util.SlabDetector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class ModEvents {
    private record PendingEntitySnap(Level level, BlockPos slabPos, long expireTick) {}

    private static final List<PendingEntitySnap> PENDING_SNAPS = new ArrayList<>();

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getFace() != Direction.UP) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;

        boolean isSlab = SlabDetector.isBottomSlab(level, pos, state);
        boolean isCap = !isSlab && SlabDetector.canStackOnCap(level, pos, state);
        if (!isSlab && !isCap) return;
        if (!level.getBlockState(pos.above()).canBeReplaced()) return;

        Item item = stack.getItem();

        // 1. Track entity-spawning items on both bottom slabs and stacked SlabCapBlock surfaces
        if (ModConfig.ENABLE_ENTITY_SNAPPING.get() && isLikelyEntityItem(item)) {
            if (!level.isClientSide) {
                PENDING_SNAPS.add(new PendingEntitySnap(level, pos.immutable(), level.getGameTime() + 2));
            }
            return;
        }

        // For SlabCapBlock without sneaking, let SlabCapBlock.useItemOn run first so chests/furnaces/doors
        // open normally and non-interactive blocks (like stripped logs) stack flush inside useItemOn.
        if (isCap && !player.isShiftKeyDown()) {
            if (ModConfig.ENABLE_ENTITY_SNAPPING.get() && !level.isClientSide && !(item instanceof BlockItem)) {
                PENDING_SNAPS.add(new PendingEntitySnap(level, pos.immutable(), level.getGameTime() + 2));
            }
            return;
        }

        // 2. Mount BlockItem (normal bottom slab OR sneaking onto a SlabCapBlock)
        if (item instanceof BlockItem blockItem) {
            Block blockToPlace = blockItem.getBlock();
            if (isSlab && blockToPlace == state.getBlock() && !player.isShiftKeyDown()) {
                return;
            }
            if (!SlabDetector.isMountableBlock(blockToPlace)) return;
            if (ModConfig.REQUIRE_SNEAK_FOR_BLOCKS.get() && !player.isShiftKeyDown()) return;

            boolean mounted = isCap
                    ? SlabHostBlock.tryMountOnCap(blockItem, stack, level, pos,
                            player, event.getHand(), event.getHitVec())
                    : SlabHostBlock.tryMountBlock(null, blockItem, stack, level, pos,
                            player, event.getHand(), event.getHitVec(), false, false);
            event.setCanceled(true);
            event.setCancellationResult(mounted
                    ? InteractionResult.sidedSuccess(level.isClientSide)
                    : InteractionResult.FAIL);
            return;
        }

        // 3. Place loose items onto slab or cap surface
        if (!ModConfig.REQUIRE_SNEAK_FOR_ITEMS.get() || player.isShiftKeyDown()) {
            Vec3 hitLoc = event.getHitVec().getLocation();
            if (!level.isClientSide) {
                SlabHostBlockEntity host = SlabHostBlock.ensureHost(
                        level, pos, isCap ? Blocks.AIR.defaultBlockState() : state, null, isCap);
                if (host != null) {
                    SlabHostBlock.placeLooseItem(host, stack, pos, hitLoc, player);
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            return;
        }

        if (ModConfig.ENABLE_ENTITY_SNAPPING.get() && !level.isClientSide) {
            PENDING_SNAPS.add(new PendingEntitySnap(level, pos.immutable(), level.getGameTime() + 2));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.isSleeping()) return;
        player.getSleepingPos().ifPresent(bedPos -> {
            Level level = player.level();
            if (level.getBlockEntity(bedPos) instanceof SlabHostBlockEntity host
                    && host.getMountedState().getBlock() instanceof BedBlock) {
                double expectedY = bedPos.getY() + 0.6875 + 0.5;
                if (Math.abs(player.getY() - expectedY) > 0.05) {
                    player.setPos(player.getX(), expectedY, player.getZ());
                }
            }
        });
    }

    private static boolean isLikelyEntityItem(Item item) {
        return item instanceof SpawnEggItem
                || item instanceof ArmorStandItem
                || item instanceof BoatItem
                || item instanceof MinecartItem;
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        Level level = event.getLevel();
        if (level.isClientSide || PENDING_SNAPS.isEmpty()) return;

        Entity entity = event.getEntity();
        if (entity instanceof Player) return;

        long now = level.getGameTime();
        Iterator<PendingEntitySnap> it = PENDING_SNAPS.iterator();
        while (it.hasNext()) {
            PendingEntitySnap snap = it.next();
            if (now > snap.expireTick()) {
                it.remove();
                continue;
            }
            if (snap.level() != level) continue;

            BlockPos p = snap.slabPos();
            double dx = Math.abs(entity.getX() - (p.getX() + 0.5));
            double dz = Math.abs(entity.getZ() - (p.getZ() + 0.5));
            double dy = entity.getY() - p.getY();

            if (dx <= 1.0 && dz <= 1.0 && dy >= 0.9 && dy <= 2.0) {
                double targetY = Math.max(p.getY() + 0.5, entity.getY() - 0.5);
                entity.moveTo(entity.getX(), targetY, entity.getZ(), entity.getYRot(), entity.getXRot());
                it.remove();
                break;
            }
        }
    }
}
