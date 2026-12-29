package com.universalslabs.block;

import com.universalslabs.ModConfig;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.util.ShapeHelper;
import com.universalslabs.util.SlabDelegationContext;
import com.universalslabs.util.SlabDetector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class SlabCapBlock extends Block {
    public static final IntegerProperty OFFSET = IntegerProperty.create("offset", 1, 2);

    public SlabCapBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(OFFSET, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OFFSET);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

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

    private BlockPos getAnchorPos(BlockState state, BlockPos pos) {
        return pos.below(state.getValue(OFFSET));
    }

    @Nullable
    private SlabHostBlockEntity getHost(BlockGetter level, BlockState state, BlockPos pos) {
        BlockPos anchor = getAnchorPos(state, pos);
        return level.getBlockEntity(anchor) instanceof SlabHostBlockEntity host ? host : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host == null || host.getMountedState().isAir()) return Shapes.empty();

        int offset = state.getValue(OFFSET);
        BlockPos anchor = getAnchorPos(state, pos);

        VoxelShape lowerShape;
        VoxelShape upperShape = Shapes.empty();
        if (level instanceof Level lvl) {
            try (var ignored = SlabDelegationContext.enterPair(lvl, host, host.getLinkedPartnerHost())) {
                lowerShape = host.getMountedState().getShape(lvl, anchor, context);
                if (!host.getUpperMountedState().isAir()) {
                    upperShape = host.getUpperMountedState().getShape(lvl, anchor.above(), context);
                }
            }
        } else {
            lowerShape = host.getMountedState().getShape(level, anchor, context);
            if (!host.getUpperMountedState().isAir()) {
                upperShape = host.getUpperMountedState().getShape(level, anchor.above(), context);
            }
        }

        if (offset == 1) {
            VoxelShape fromLower = ShapeHelper.getUpperSlice(lowerShape);
            VoxelShape fromUpper = ShapeHelper.getLowerSlice(upperShape);
            return Shapes.or(fromLower, fromUpper);
        }
        return ShapeHelper.getUpperSlice(upperShape);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host == null || host.getMountedState().isAir()) return Shapes.empty();

        int offset = state.getValue(OFFSET);
        BlockPos anchor = getAnchorPos(state, pos);

        VoxelShape lowerShape;
        VoxelShape upperShape = Shapes.empty();
        if (level instanceof Level lvl) {
            try (var ignored = SlabDelegationContext.enterPair(lvl, host, host.getLinkedPartnerHost())) {
                lowerShape = host.getMountedState().getCollisionShape(lvl, anchor, context);
                if (!host.getUpperMountedState().isAir()) {
                    upperShape = host.getUpperMountedState().getCollisionShape(lvl, anchor.above(), context);
                }
            }
        } else {
            lowerShape = host.getMountedState().getCollisionShape(level, anchor, context);
            if (!host.getUpperMountedState().isAir()) {
                upperShape = host.getUpperMountedState().getCollisionShape(level, anchor.above(), context);
            }
        }

        if (offset == 1) {
            VoxelShape fromLower = ShapeHelper.getUpperSlice(lowerShape);
            VoxelShape fromUpper = ShapeHelper.getLowerSlice(upperShape);
            return Shapes.or(fromLower, fromUpper);
        }
        return ShapeHelper.getUpperSlice(upperShape);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) {
            SlabHostBlockEntity host = getHost(level, state, pos);
            if (host != null) {
                SlabHostBlock.handleDoorRedstone(level, getAnchorPos(state, pos), host);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN) {
            if (getHost(level, state, pos) == null) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host != null && !host.getMountedState().isAir()) {
            return host.getMountedState().getSoundType(level, getAnchorPos(state, pos), entity);
        }
        return super.getSoundType(state, level, pos, entity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host == null || host.getMountedState().isAir()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        BlockPos anchor = getAnchorPos(state, pos);

        // 1. Always let the mounted block (chests, furnaces, doors, levers, etc.) handle the click first
        ItemInteractionResult mountedRes = SlabHostBlock.interactWithMountedItemOn(
                host, stack, level, anchor, player, hand, hit);
        if (mountedRes != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            return mountedRes;
        }

        if (hand == InteractionHand.MAIN_HAND) {
            InteractionResult noItemRes = SlabHostBlock.interactWithMountedWithoutItem(
                    host, level, anchor, player, hit);
            if (noItemRes.consumesAction()) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 2. If the mounted block did not consume the click and the player clicked its flat top (y + 1.5),
        //    upgrade this cap into a capBacked SlabHostBlock so blocks/items stack flush with zero air gap
        if (hit.getDirection() == Direction.UP && !stack.isEmpty() && SlabDetector.canStackOnCap(level, pos, state)) {
            if (stack.getItem() instanceof BlockItem blockItem && SlabDetector.isMountableBlock(blockItem.getBlock())) {
                if (!ModConfig.REQUIRE_SNEAK_FOR_BLOCKS.get() || player.isShiftKeyDown()) {
                    boolean mounted = SlabHostBlock.tryMountOnCap(blockItem, stack, level, pos, player, hand, hit);
                    return mounted
                            ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                            : ItemInteractionResult.FAIL;
                }
            } else if (!ModConfig.REQUIRE_SNEAK_FOR_ITEMS.get()) {
                if (!level.isClientSide) {
                    SlabHostBlockEntity capHost = SlabHostBlock.ensureHost(
                            level, pos, Blocks.AIR.defaultBlockState(), null, true);
                    if (capHost != null) {
                        SlabHostBlock.placeLooseItem(capHost, stack, pos, hit.getLocation(), player);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host != null && !host.getMountedState().isAir()) {
            return SlabHostBlock.interactWithMountedWithoutItem(host, level,
                    getAnchorPos(state, pos), player, hit);
        }
        return InteractionResult.PASS;
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host != null && !host.getMountedState().isAir()) {
            return host.getMountedState().getDestroyProgress(player, level, getAnchorPos(state, pos));
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                         boolean willHarvest, FluidState fluid) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host != null) {
            return SlabHostBlock.breakMountedPartOnly(host, level, getAnchorPos(state, pos), player);
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        SlabHostBlockEntity host = getHost(level, state, pos);
        if (host != null && !host.getMountedState().isAir()) {
            return host.getMountedState().getCloneItemStack(target, level, getAnchorPos(state, pos), player);
        }
        return ItemStack.EMPTY;
    }
}
