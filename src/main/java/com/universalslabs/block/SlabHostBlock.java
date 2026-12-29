package com.universalslabs.block;

import com.universalslabs.ModConfig;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.registry.ModBlockEntities;
import com.universalslabs.registry.ModBlocks;
import com.universalslabs.util.PlacedItem;
import com.universalslabs.util.ShapeHelper;
import com.universalslabs.util.SlabDelegationContext;
import com.universalslabs.util.SlabDetector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class SlabHostBlock extends Block implements EntityBlock {
    private static final VoxelShape DEFAULT_SLAB = Block.box(0, 0, 0, 16, 8, 16);

    public SlabHostBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SlabHostBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.SLAB_HOST.get()
                ? (lvl, pos, st, be) -> SlabHostBlockEntity.tick(lvl, pos, st, (SlabHostBlockEntity) be)
                : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    // Prevent full-cube VoxelShapes on mounted blocks from darkening neighbors or casting black AO shadows
    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return false;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            VoxelShape base = host.getBaseShape(level, pos, context, false);
            if (!host.getMountedState().isAir()) {
                VoxelShape mounted;
                if (level instanceof Level lvl) {
                    try (var ignored = SlabDelegationContext.enterPair(lvl, host, host.getLinkedPartnerHost())) {
                        mounted = host.getMountedState().getShape(lvl, pos, context);
                    }
                } else {
                    mounted = host.getMountedState().getShape(level, pos, context);
                }
                return Shapes.or(base, ShapeHelper.getLowerSlice(mounted));
            }
            return base;
        }
        return DEFAULT_SLAB;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            VoxelShape base = host.getBaseShape(level, pos, context, true);
            if (!host.getMountedState().isAir()) {
                VoxelShape mounted;
                if (level instanceof Level lvl) {
                    try (var ignored = SlabDelegationContext.enterPair(lvl, host, host.getLinkedPartnerHost())) {
                        mounted = host.getMountedState().getCollisionShape(lvl, pos, context);
                    }
                } else {
                    mounted = host.getMountedState().getCollisionShape(level, pos, context);
                }
                return Shapes.or(base, ShapeHelper.getLowerSlice(mounted));
            }
            return base;
        }
        return DEFAULT_SLAB;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            int light = host.isCapBacked() ? 0 : host.getBaseSlabState().getLightEmission(level, pos);
            if (!host.getMountedState().isAir()) {
                light = Math.max(light, host.getMountedState().getLightEmission(level, pos));
            }
            if (!host.getUpperMountedState().isAir()) {
                light = Math.max(light, host.getUpperMountedState().getLightEmission(level, pos));
            }
            return light;
        }
        return 0;
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            if (!host.getMountedState().isAir()) {
                return host.getMountedState().getSoundType(level, pos, entity);
            }
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null && !below.getMountedState().isAir()) {
                    return below.getMountedState().getSoundType(level, pos.below(), entity);
                }
            } else {
                return host.getBaseSlabState().getSoundType(level, pos, entity);
            }
        }
        return super.getSoundType(state, level, pos, entity);
    }

    @Override
    public boolean isBed(BlockState state, BlockGetter level, BlockPos pos, @Nullable LivingEntity sleeper) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            return SlabDetector.isBedBlock(host.getMountedState().getBlock(), host.getMountedState());
        }
        return false;
    }

    @Override
    public Direction getBedDirection(BlockState state, LevelReader level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host
                && host.getMountedState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return host.getMountedState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return Direction.NORTH;
    }

    @Override
    public void setBedOccupied(BlockState state, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            host.setBedOccupiedState(occupied);
            SlabHostBlockEntity partner = host.getLinkedPartnerHost();
            if (partner != null) {
                partner.setBedOccupiedState(occupied);
            }
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            handleDoorRedstone(level, pos, host);
        }
    }

    public static void handleDoorRedstone(Level level, BlockPos pos, SlabHostBlockEntity host) {
        if (level.isClientSide) return;
        BlockState mounted = host.getMountedState();
        if (!(mounted.getBlock() instanceof DoorBlock door)) return;

        boolean powered = level.hasNeighborSignal(pos)
                || level.hasNeighborSignal(pos.above(1))
                || level.hasNeighborSignal(pos.above(2));
        if (powered != mounted.getValue(DoorBlock.POWERED)) {
            boolean wasOpen = mounted.getValue(DoorBlock.OPEN);
            BlockState updated = mounted.setValue(DoorBlock.POWERED, powered).setValue(DoorBlock.OPEN, powered);
            host.updateMountedStateFromDelegation(updated);
            if (wasOpen != powered) {
                level.playSound(null, pos,
                        powered ? door.type().doorOpen() : door.type().doorClose(),
                        SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                level.gameEvent(null, powered ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SlabHostBlockEntity host)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        double hitY = hit.getLocation().y - pos.getY();
        if (hitY < 0.49) {
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null && !below.getMountedState().isAir()) {
                    return interactWithMountedItemOn(below, stack, level, pos.below(), player, hand, hit);
                }
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (!host.getMountedState().isAir()) {
            return interactWithMountedItemOn(host, stack, level, pos, player, hand, hit);
        }

        if (!stack.isEmpty()) {
            if (stack.getItem() instanceof BlockItem blockItem && SlabDetector.isMountableBlock(blockItem.getBlock())) {
                if (!ModConfig.REQUIRE_SNEAK_FOR_BLOCKS.get() || player.isShiftKeyDown()) {
                    if (tryMountBlock(host, blockItem, stack, level, pos, player, hand, hit, true, host.isCapBacked())) {
                        return ItemInteractionResult.sidedSuccess(level.isClientSide);
                    }
                    return ItemInteractionResult.FAIL;
                }
            } else if (!ModConfig.REQUIRE_SNEAK_FOR_ITEMS.get() || player.isShiftKeyDown()) {
                if (host.getPlacedItems().size() < ModConfig.MAX_ITEMS_PER_SLAB.get()) {
                    if (!level.isClientSide) {
                        placeLooseItem(host, stack, pos, hit.getLocation(), player);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SlabHostBlockEntity host)) {
            return InteractionResult.PASS;
        }

        double hitY = hit.getLocation().y - pos.getY();
        if (hitY < 0.49) {
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null && !below.getMountedState().isAir()) {
                    return interactWithMountedWithoutItem(below, level, pos.below(), player, hit);
                }
            }
            return InteractionResult.PASS;
        }

        if (!host.getMountedState().isAir()) {
            return interactWithMountedWithoutItem(host, level, pos, player, hit);
        }

        if (!host.getPlacedItems().isEmpty()) {
            if (!level.isClientSide) {
                ItemStack popped = host.popClosestItem(hit.getLocation().x, hit.getLocation().z);
                if (!player.getInventory().add(popped)) {
                    player.drop(popped, false);
                }
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.1F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    public static ItemInteractionResult interactWithMountedItemOn(SlabHostBlockEntity host, ItemStack stack,
                                                                  Level level, BlockPos pos, Player player,
                                                                  InteractionHand hand, BlockHitResult hit) {
        BlockHitResult shiftedHit = new BlockHitResult(
                hit.getLocation().subtract(0, 0.5, 0), hit.getDirection(), pos, hit.isInside());
        try (var ignored = SlabDelegationContext.enterPair(level, host, host.getLinkedPartnerHost())) {
            return host.getMountedState().useItemOn(stack, level, player, hand, shiftedHit);
        }
    }

    public static InteractionResult interactWithMountedWithoutItem(SlabHostBlockEntity host, Level level,
                                                                   BlockPos pos, Player player, BlockHitResult hit) {
        BlockHitResult shiftedHit = new BlockHitResult(
                hit.getLocation().subtract(0, 0.5, 0), hit.getDirection(), pos, hit.isInside());

        if (!level.isClientSide) {
            BlockEntity vbe = host.getMountedBlockEntity();
            if (vbe instanceof MenuProvider menuProvider) {
                player.openMenu(menuProvider);
                return InteractionResult.CONSUME;
            }
        }

        try (var ignored = SlabDelegationContext.enterPair(level, host, host.getLinkedPartnerHost())) {
            return host.getMountedState().useWithoutItem(level, player, shiftedHit);
        }
    }

    /**
     * Upgrades a SlabCapBlock(offset=1) into a capBacked SlabHostBlock and mounts a block flush onto y + 1.5.
     */
    public static boolean tryMountOnCap(BlockItem blockItem, ItemStack stack, Level level, BlockPos capPos,
                                        Player player, InteractionHand hand, BlockHitResult hit) {
        return tryMountBlock(null, blockItem, stack, level, capPos, player, hand, hit, false, true);
    }

    public static boolean tryMountBlock(@Nullable SlabHostBlockEntity existingHost, BlockItem blockItem,
                                        ItemStack stack, Level level, BlockPos pos, Player player,
                                        InteractionHand hand, BlockHitResult hit, boolean alreadyHosted) {
        return tryMountBlock(existingHost, blockItem, stack, level, pos, player, hand, hit, alreadyHosted,
                existingHost != null && existingHost.isCapBacked());
    }

    public static boolean tryMountBlock(@Nullable SlabHostBlockEntity existingHost, BlockItem blockItem,
                                        ItemStack stack, Level level, BlockPos pos, Player player,
                                        InteractionHand hand, BlockHitResult hit,
                                        boolean alreadyHosted, boolean capBacked) {
        Block block = blockItem.getBlock();
        BlockState defaultState = block.defaultBlockState();

        if (SlabDetector.isBedBlock(block, defaultState)) {
            return tryMountBed(existingHost, block, stack, level, pos, player, alreadyHosted, capBacked);
        }
        if (SlabDetector.isVerticalDoubleBlock(block, defaultState)) {
            return tryMountVerticalDouble(existingHost, blockItem, stack, level, pos, player, hand, hit,
                    alreadyHosted, capBacked);
        }
        return mountSingleBlock(existingHost, blockItem, stack, level, pos, player, hand, hit,
                alreadyHosted, capBacked);
    }

    private static boolean mountSingleBlock(@Nullable SlabHostBlockEntity existingHost, BlockItem blockItem,
                                            ItemStack stack, Level level, BlockPos pos, Player player,
                                            InteractionHand hand, BlockHitResult hit,
                                            boolean alreadyHosted, boolean capBacked) {
        BlockState baseSlab = capBacked
                ? Blocks.AIR.defaultBlockState()
                : (alreadyHosted && existingHost != null ? existingHost.getBaseSlabState() : level.getBlockState(pos));

        BlockPlaceContext ctx = new BlockPlaceContext(player, hand, stack,
                new BlockHitResult(hit.getLocation(), Direction.UP, pos, false));
        BlockState placedState = blockItem.getBlock().getStateForPlacement(ctx);
        if (placedState == null) {
            placedState = blockItem.getBlock().defaultBlockState();
        }
        if (placedState.hasProperty(BlockStateProperties.WATERLOGGED)) {
            placedState = placedState.setValue(BlockStateProperties.WATERLOGGED, false);
        }

        if (!level.isClientSide) {
            SlabHostBlockEntity host = ensureHost(level, pos, baseSlab,
                    alreadyHosted ? existingHost : null, capBacked);
            if (host == null) return false;
            host.dropPlacedItems();
            host.setMountedState(placedState, null);
            try (var ignored = SlabDelegationContext.enter(level, pos, host)) {
                placedState.getBlock().setPlacedBy(level, pos, placedState, player, stack);
            }
            playPlaceAndConsume(level, pos, placedState, player, stack);
        }
        return true;
    }

    private static boolean tryMountVerticalDouble(@Nullable SlabHostBlockEntity existingHost, BlockItem blockItem,
                                                  ItemStack stack, Level level, BlockPos pos, Player player,
                                                  InteractionHand hand, BlockHitResult hit,
                                                  boolean alreadyHosted, boolean capBacked) {
        if (pos.getY() >= level.getMaxBuildHeight() - 2) return false;
        if (!level.getBlockState(pos.above(1)).canBeReplaced()) return false;
        if (!level.getBlockState(pos.above(2)).canBeReplaced()) return false;

        BlockState baseSlab = capBacked
                ? Blocks.AIR.defaultBlockState()
                : (alreadyHosted && existingHost != null ? existingHost.getBaseSlabState() : level.getBlockState(pos));

        BlockPlaceContext ctx = new BlockPlaceContext(player, hand, stack,
                new BlockHitResult(hit.getLocation(), Direction.UP, pos, false));
        BlockState lowerState = blockItem.getBlock().getStateForPlacement(ctx);
        if (lowerState == null) {
            lowerState = blockItem.getBlock().defaultBlockState();
        }
        if (lowerState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            lowerState = lowerState.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        }
        if (lowerState.hasProperty(BlockStateProperties.WATERLOGGED)) {
            lowerState = lowerState.setValue(BlockStateProperties.WATERLOGGED, false);
        }

        BlockState upperState = lowerState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                ? lowerState.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                : lowerState;

        if (!level.isClientSide) {
            SlabHostBlockEntity host = ensureHost(level, pos, baseSlab,
                    alreadyHosted ? existingHost : null, capBacked);
            if (host == null) return false;
            host.dropPlacedItems();
            host.setMountedTallState(lowerState, upperState, null);
            try (var ignored = SlabDelegationContext.enterWithSuppressedNeighbor(level, host, pos.above(1), upperState)) {
                lowerState.getBlock().setPlacedBy(level, pos, lowerState, player, stack);
            }
            playPlaceAndConsume(level, pos, lowerState, player, stack);
        }
        return true;
    }

    private static boolean tryMountBed(@Nullable SlabHostBlockEntity existingHost, Block block,
                                       ItemStack stack, Level level, BlockPos footPos, Player player,
                                       boolean alreadyHosted, boolean footCapBacked) {
        Direction facing = player.getDirection();
        BlockPos headPos = footPos.relative(facing);

        if (!level.getWorldBorder().isWithinBounds(headPos)) return false;
        BlockState headStateExisting = level.getBlockState(headPos);
        if (!SlabDetector.isHalfSurface(level, headPos, headStateExisting)) return false;
        if (!level.getBlockState(footPos.above(1)).canBeReplaced()) return false;
        if (!level.getBlockState(headPos.above(1)).canBeReplaced()) return false;

        boolean headCapBacked = SlabDetector.canStackOnCap(level, headPos, headStateExisting);
        BlockState footBaseState = footCapBacked
                ? Blocks.AIR.defaultBlockState()
                : (alreadyHosted && existingHost != null ? existingHost.getBaseSlabState() : level.getBlockState(footPos));
        BlockState headBaseState = headCapBacked ? Blocks.AIR.defaultBlockState() : headStateExisting;

        BlockState footState = block.defaultBlockState();
        BlockState headState = block.defaultBlockState();
        if (footState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            footState = footState.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            headState = headState.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (footState.hasProperty(BlockStateProperties.BED_PART)) {
            footState = footState.setValue(BlockStateProperties.BED_PART, BedPart.FOOT);
            headState = headState.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
        }
        if (footState.hasProperty(BlockStateProperties.OCCUPIED)) {
            footState = footState.setValue(BlockStateProperties.OCCUPIED, false);
            headState = headState.setValue(BlockStateProperties.OCCUPIED, false);
        }

        if (!level.isClientSide) {
            SlabHostBlockEntity footHost = ensureHost(level, footPos, footBaseState,
                    alreadyHosted ? existingHost : null, footCapBacked);
            SlabHostBlockEntity headHost = ensureHost(level, headPos, headBaseState, null, headCapBacked);
            if (footHost == null || headHost == null) return false;

            footHost.dropPlacedItems();
            footHost.setLinkedPartnerPos(headPos);
            headHost.setLinkedPartnerPos(footPos);

            footHost.setMountedState(footState, null);
            headHost.setMountedState(headState, null);

            playPlaceAndConsume(level, footPos, footState, player, stack);
        }
        return true;
    }

    @Nullable
    public static SlabHostBlockEntity ensureHost(Level level, BlockPos pos, BlockState baseSlab,
                                                 @Nullable SlabHostBlockEntity existing, boolean capBacked) {
        if (existing != null) return existing;
        level.setBlock(pos, ModBlocks.SLAB_HOST.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity created) {
            created.setCapBacked(capBacked);
            if (!capBacked) {
                created.setBaseSlabState(baseSlab);
            }
            return created;
        }
        return null;
    }

    private static void playPlaceAndConsume(Level level, BlockPos pos, BlockState placedState,
                                            Player player, ItemStack stack) {
        SoundType sound = placedState.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        if (!player.isCreative()) {
            stack.shrink(1);
        }
    }

    public static void placeLooseItem(SlabHostBlockEntity host, ItemStack stack, BlockPos pos, Vec3 hitLoc, Player player) {
        float lx = (float) Math.max(0.15, Math.min(0.85, hitLoc.x - pos.getX()));
        float lz = (float) Math.max(0.15, Math.min(0.85, hitLoc.z - pos.getZ()));
        ItemStack single = stack.copyWithCount(1);
        host.addPlacedItem(new PlacedItem(single, lx, lz, player.getYRot(), PlacedItem.shouldRenderUpright(single)));
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        if (host.getLevel() != null) {
            host.getLevel().playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
            double hitY = (hit instanceof BlockHitResult bhr && bhr.getBlockPos().equals(pos))
                    ? (bhr.getLocation().y - pos.getY())
                    : 0.0;
            if (hitY >= 0.49 && !host.getMountedState().isAir()) {
                return host.getMountedState().getDestroyProgress(player, level, pos);
            }
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null && !below.getMountedState().isAir()) {
                    return below.getMountedState().getDestroyProgress(player, level, pos.below());
                }
            }
            return host.getBaseSlabState().getDestroyProgress(player, level, pos);
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                         boolean willHarvest, FluidState fluid) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
            double hitY = (hit instanceof BlockHitResult bhr && bhr.getBlockPos().equals(pos))
                    ? (bhr.getLocation().y - pos.getY())
                    : 0.0;

            if (hitY >= 0.49) {
                return breakMountedPartOnly(host, level, pos, player);
            }
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null) {
                    return breakMountedPartOnly(below, level, pos.below(), player);
                }
            }
            if (player.isCreative()) {
                host.markSkipOnRemoveDrops();
                if (!level.isClientSide) {
                    host.cascadeClearCapBackedAbove(false);
                }
            }
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    public static boolean breakMountedPartOnly(SlabHostBlockEntity host, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide) {
            boolean drop = !player.isCreative();
            if (!host.getMountedState().isAir()) {
                if (drop) {
                    host.dropMountedBlock(player, player.getMainHandItem());
                }
                host.clearMountedAndRestoreBase(true, drop);
            } else if (!host.getPlacedItems().isEmpty()) {
                if (drop) {
                    host.dropPlacedItems();
                } else {
                    host.getPlacedItems().clear();
                }
                host.tryRestoreBaseIfEmpty();
            }
        }
        return false;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            if (!level.isClientSide) {
                if (!host.shouldSkipOnRemoveDrops()) {
                    host.dropBaseSlab(null, ItemStack.EMPTY);
                    host.dropMountedBlock(null, ItemStack.EMPTY);
                    host.dropPlacedItems();
                }
                if (!host.shouldSkipCascadeAbove()) {
                    host.cascadeClearCapBackedAbove(!host.shouldSkipOnRemoveDrops());
                }
                if (!host.shouldSkipPartnerCleanup()) {
                    SlabHostBlockEntity partner = host.getLinkedPartnerHost();
                    if (partner != null) {
                        partner.markSkipPartnerCleanup();
                        partner.markSkipOnRemoveDrops();
                        partner.clearMountedAndRestoreBase(false, !host.shouldSkipOnRemoveDrops());
                    }
                }
                host.removeCapBlocks();
                if (host.isCapBacked() && !host.shouldSkipBelowCapRestore()
                        && newState.isAir()) {
                    SlabHostBlockEntity below = host.getBelowHost();
                    if (below != null && !below.getMountedState().isAir()) {
                        below.syncCapBlocks();
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof SlabHostBlockEntity host) {
            if (target instanceof BlockHitResult bhr && (bhr.getLocation().y - pos.getY()) >= 0.49) {
                if (!host.getMountedState().isAir()) {
                    return host.getMountedState().getCloneItemStack(target, level, pos, player);
                }
                if (!host.getPlacedItems().isEmpty()) {
                    return host.getPlacedItems().get(0).stack().copy();
                }
            }
            if (host.isCapBacked()) {
                SlabHostBlockEntity below = host.getBelowHost();
                if (below != null && !below.getMountedState().isAir()) {
                    return below.getMountedState().getCloneItemStack(target, level, pos.below(), player);
                }
            }
            return host.getBaseSlabState().getCloneItemStack(target, level, pos, player);
        }
        return ItemStack.EMPTY;
    }
}
