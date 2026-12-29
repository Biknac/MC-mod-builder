package com.universalslabs.block.entity;

import com.universalslabs.UniversalSlabsMod;
import com.universalslabs.block.SlabCapBlock;
import com.universalslabs.registry.ModBlockEntities;
import com.universalslabs.registry.ModBlocks;
import com.universalslabs.util.PlacedItem;
import com.universalslabs.util.ShapeHelper;
import com.universalslabs.util.SlabDelegationContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class SlabHostBlockEntity extends BlockEntity {
    private boolean capBacked = false;
    private BlockState baseSlabState = Blocks.STONE_SLAB.defaultBlockState();
    private BlockState mountedState = Blocks.AIR.defaultBlockState();
    private BlockState upperMountedState = Blocks.AIR.defaultBlockState();
    @Nullable
    private BlockPos linkedPartnerPos = null;
    @Nullable
    private BlockEntity mountedBlockEntity = null;
    @Nullable
    private CompoundTag pendingBeTag = null;
    private final List<PlacedItem> placedItems = new ArrayList<>();

    private boolean skipOnRemoveDrops = false;
    private boolean skipPartnerCleanup = false;
    private boolean skipBelowCapRestore = false;
    private boolean skipCascadeAbove = false;
    private boolean updatingInternal = false;
    private boolean tickerFailed = false;

    public SlabHostBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SLAB_HOST.get(), pos, state);
    }

    public boolean isCapBacked() { return capBacked; }
    public BlockState getBaseSlabState() { return baseSlabState; }
    public BlockState getMountedState() { return mountedState; }
    public BlockState getUpperMountedState() { return upperMountedState; }
    @Nullable
    public BlockPos getLinkedPartnerPos() { return linkedPartnerPos; }
    public List<PlacedItem> getPlacedItems() { return placedItems; }
    public boolean shouldSkipOnRemoveDrops() { return skipOnRemoveDrops; }
    public boolean shouldSkipPartnerCleanup() { return skipPartnerCleanup; }
    public boolean shouldSkipBelowCapRestore() { return skipBelowCapRestore; }
    public boolean shouldSkipCascadeAbove() { return skipCascadeAbove; }

    public void markSkipOnRemoveDrops() { this.skipOnRemoveDrops = true; }
    public void markSkipPartnerCleanup() { this.skipPartnerCleanup = true; }
    public void markSkipBelowCapRestore() { this.skipBelowCapRestore = true; }
    public void markSkipCascadeAbove() { this.skipCascadeAbove = true; }

    public void setCapBacked(boolean capBacked) {
        this.capBacked = capBacked;
        if (capBacked) {
            this.baseSlabState = Blocks.AIR.defaultBlockState();
        }
        syncToClient();
    }

    @Nullable
    public SlabHostBlockEntity getBelowHost() {
        if (this.level == null) return null;
        return this.level.getBlockEntity(this.worldPosition.below()) instanceof SlabHostBlockEntity below
                ? below : null;
    }

    @Nullable
    public SlabHostBlockEntity getLinkedPartnerHost() {
        if (this.level == null || this.linkedPartnerPos == null) return null;
        return this.level.getBlockEntity(this.linkedPartnerPos) instanceof SlabHostBlockEntity partner
                ? partner : null;
    }

    public void setLinkedPartnerPos(@Nullable BlockPos partnerPos) {
        this.linkedPartnerPos = partnerPos == null ? null : partnerPos.immutable();
        syncToClient();
    }

    public void setBaseSlabState(BlockState state) {
        this.baseSlabState = state;
        syncToClient();
    }

    public VoxelShape getBaseShape(BlockGetter queryLevel, BlockPos pos, CollisionContext context, boolean collision) {
        if (!capBacked) {
            return collision
                    ? baseSlabState.getCollisionShape(queryLevel, pos, context)
                    : baseSlabState.getShape(queryLevel, pos, context);
        }
        if (queryLevel.getBlockEntity(pos.below()) instanceof SlabHostBlockEntity below
                && !below.getMountedState().isAir()) {
            VoxelShape belowMounted;
            if (queryLevel instanceof Level lvl) {
                try (var ignored = SlabDelegationContext.enterPair(lvl, below, below.getLinkedPartnerHost())) {
                    belowMounted = collision
                            ? below.getMountedState().getCollisionShape(lvl, pos.below(), context)
                            : below.getMountedState().getShape(lvl, pos.below(), context);
                }
            } else {
                belowMounted = collision
                        ? below.getMountedState().getCollisionShape(queryLevel, pos.below(), context)
                        : below.getMountedState().getShape(queryLevel, pos.below(), context);
            }
            return ShapeHelper.getUpperSlice(belowMounted);
        }
        return Shapes.empty();
    }

    public void setMountedState(BlockState state, @Nullable CompoundTag initialBeTag) {
        setMountedTallState(state, Blocks.AIR.defaultBlockState(), initialBeTag);
    }

    public void setMountedTallState(BlockState lowerState, BlockState upperState, @Nullable CompoundTag initialBeTag) {
        this.mountedState = lowerState;
        this.upperMountedState = upperState;
        this.mountedBlockEntity = null;
        this.pendingBeTag = initialBeTag;
        this.tickerFailed = false;

        if (this.level != null && !lowerState.isAir()) {
            ensureMountedBeInitialized();
        }
        syncCapBlocks();
        syncToClient();
    }

    public void updateMountedStateFromDelegation(BlockState newState) {
        if (updatingInternal || this.level == null) return;
        updatingInternal = true;
        try {
            if (newState.isAir()) {
                clearMountedAndRestoreBase(this.linkedPartnerPos != null, true);
                return;
            }
            boolean sameBlock = this.mountedState.is(newState.getBlock());
            this.mountedState = newState;

            if (!this.upperMountedState.isAir()) {
                if (sameBlock) {
                    this.upperMountedState = syncUpperHalfProperties(this.upperMountedState, newState);
                } else {
                    this.upperMountedState = Blocks.AIR.defaultBlockState();
                }
            }

            if (!sameBlock) {
                this.mountedBlockEntity = null;
                this.pendingBeTag = null;
                this.tickerFailed = false;
                ensureMountedBeInitialized();
            }
            syncCapBlocks();
            syncToClient();
        } finally {
            updatingInternal = false;
        }
    }

    public void setBedOccupiedState(boolean occupied) {
        if (this.mountedState.hasProperty(BlockStateProperties.OCCUPIED)
                && this.mountedState.getValue(BlockStateProperties.OCCUPIED) != occupied) {
            this.mountedState = this.mountedState.setValue(BlockStateProperties.OCCUPIED, occupied);
            syncToClient();
        }
    }

    private static BlockState syncUpperHalfProperties(BlockState upper, BlockState lower) {
        BlockState updated = upper;
        for (Property<?> prop : lower.getProperties()) {
            if (prop == BlockStateProperties.DOUBLE_BLOCK_HALF) continue;
            updated = copyProperty(updated, lower, prop);
        }
        if (updated.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            updated = updated.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        }
        return updated;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyProperty(BlockState target, BlockState source, Property prop) {
        if (target.hasProperty(prop) && source.hasProperty(prop)) {
            return target.setValue(prop, source.getValue(prop));
        }
        return target;
    }

    @Nullable
    public BlockEntity getMountedBlockEntity() {
        ensureMountedBeInitialized();
        return mountedBlockEntity;
    }

    public void ensureMountedBeInitialized() {
        if (this.level == null || this.mountedState.isAir()) return;
        if (this.mountedBlockEntity != null) return;
        if (!(this.mountedState.getBlock() instanceof EntityBlock entityBlock)) return;

        BlockEntity created = entityBlock.newBlockEntity(this.worldPosition, this.mountedState);
        if (created != null) {
            created.setLevel(this.level);
            if (this.pendingBeTag != null) {
                created.loadWithComponents(this.pendingBeTag, this.level.registryAccess());
                this.pendingBeTag = null;
            }
            this.mountedBlockEntity = created;
        }
    }

    public void addPlacedItem(PlacedItem item) {
        this.placedItems.add(item);
        syncToClient();
    }

    public ItemStack popClosestItem(double hitX, double hitZ) {
        if (placedItems.isEmpty()) return ItemStack.EMPTY;
        float relX = (float) (hitX - worldPosition.getX());
        float relZ = (float) (hitZ - worldPosition.getZ());

        int bestIdx = 0;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < placedItems.size(); i++) {
            PlacedItem item = placedItems.get(i);
            double dx = item.localX() - relX;
            double dz = item.localZ() - relZ;
            double d = dx * dx + dz * dz;
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        ItemStack removed = placedItems.remove(bestIdx).stack();
        syncToClient();
        tryRestoreBaseIfEmpty();
        return removed;
    }

    public void dropPlacedItems() {
        if (this.level == null || this.level.isClientSide) return;
        for (PlacedItem item : placedItems) {
            if (!item.stack().isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6,
                        worldPosition.getZ() + 0.5, item.stack());
            }
        }
        placedItems.clear();
        syncToClient();
    }

    public void dropLinkedBlockOnce(@Nullable Entity breaker, ItemStack tool) {
        if (!(this.level instanceof ServerLevel serverLevel) || mountedState.isAir()) return;

        SlabHostBlockEntity partner = getLinkedPartnerHost();
        SlabHostBlockEntity dropSource = this;

        if (mountedState.hasProperty(BlockStateProperties.BED_PART)) {
            if (mountedState.getValue(BlockStateProperties.BED_PART) != BedPart.HEAD) {
                if (partner != null && partner.getMountedState().hasProperty(BlockStateProperties.BED_PART)
                        && partner.getMountedState().getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
                    dropSource = partner;
                } else {
                    BlockState headFallback = mountedState.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
                    Block.dropResources(headFallback, serverLevel, worldPosition,
                            getMountedBlockEntity(), breaker, tool);
                    return;
                }
            }
        }

        Block.dropResources(dropSource.getMountedState(), serverLevel, dropSource.getBlockPos(),
                dropSource.getMountedBlockEntity(), breaker, tool);
    }

    public void dropMountedBlock(@Nullable Entity breaker, ItemStack tool) {
        if (!(this.level instanceof ServerLevel serverLevel) || mountedState.isAir()) return;

        if (linkedPartnerPos != null || mountedState.getBlock() instanceof BedBlock) {
            dropLinkedBlockOnce(breaker, tool);
            return;
        }

        BlockEntity be = getMountedBlockEntity();
        if (!(mountedState.getBlock() instanceof ShulkerBoxBlock)) {
            try (var ignored = SlabDelegationContext.enter(serverLevel, worldPosition, this, true)) {
                mountedState.onRemove(serverLevel, worldPosition, Blocks.AIR.defaultBlockState(), false);
            }
        }
        Block.dropResources(mountedState, serverLevel, worldPosition, be, breaker, tool);
    }

    public void dropBaseSlab(@Nullable Entity breaker, ItemStack tool) {
        if (capBacked) return;
        if (!(this.level instanceof ServerLevel serverLevel) || baseSlabState.isAir()) return;
        Block.dropResources(baseSlabState, serverLevel, worldPosition, null, breaker, tool);
    }

    public void clearMountedAndRestoreBase() {
        clearMountedAndRestoreBase(true, true);
    }

    public void clearMountedAndRestoreBase(boolean alsoClearPartner) {
        clearMountedAndRestoreBase(alsoClearPartner, true);
    }

    public void clearMountedAndRestoreBase(boolean alsoClearPartner, boolean dropAbove) {
        if (this.level == null) return;

        // First cascade upward so stacked capBacked hosts don't float after their support breaks
        cascadeClearCapBackedAbove(dropAbove);

        SlabHostBlockEntity partner = alsoClearPartner ? getLinkedPartnerHost() : null;
        this.linkedPartnerPos = null;
        this.mountedState = Blocks.AIR.defaultBlockState();
        this.upperMountedState = Blocks.AIR.defaultBlockState();
        this.mountedBlockEntity = null;
        this.pendingBeTag = null;
        removeCapBlocks();

        if (partner != null) {
            partner.markSkipPartnerCleanup();
            partner.markSkipOnRemoveDrops();
            partner.clearMountedAndRestoreBase(false, dropAbove);
        }

        if (placedItems.isEmpty()) {
            restoreCapOrBase();
        } else {
            syncToClient();
        }
    }

    public void cascadeClearCapBackedAbove(boolean dropContents) {
        if (this.level == null || this.level.isClientSide) return;
        BlockPos abovePos = this.worldPosition.above();
        if (abovePos.getY() >= level.getMaxBuildHeight()) return;
        if (!(level.getBlockEntity(abovePos) instanceof SlabHostBlockEntity aboveHost)) return;
        if (!aboveHost.isCapBacked()) return;

        aboveHost.markSkipBelowCapRestore();
        aboveHost.markSkipCascadeAbove();
        aboveHost.markSkipOnRemoveDrops();

        if (dropContents) {
            aboveHost.dropMountedBlock(null, ItemStack.EMPTY);
            aboveHost.dropPlacedItems();
        }
        aboveHost.cascadeClearCapBackedAbove(dropContents);
        aboveHost.removeCapBlocks();

        SlabHostBlockEntity partner = aboveHost.getLinkedPartnerHost();
        if (partner != null) {
            partner.markSkipPartnerCleanup();
            partner.markSkipOnRemoveDrops();
            partner.clearMountedAndRestoreBase(false, dropContents);
        }

        aboveHost.linkedPartnerPos = null;
        aboveHost.mountedState = Blocks.AIR.defaultBlockState();
        aboveHost.upperMountedState = Blocks.AIR.defaultBlockState();
        aboveHost.mountedBlockEntity = null;
        aboveHost.pendingBeTag = null;
        level.setBlock(abovePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    public void restoreCapOrBase() {
        if (this.level == null || this.level.isClientSide) return;
        this.skipOnRemoveDrops = true;
        this.skipPartnerCleanup = true;
        this.skipCascadeAbove = true;

        if (this.capBacked) {
            this.skipBelowCapRestore = true;
            SlabHostBlockEntity below = getBelowHost();
            if (below != null && !below.getMountedState().isAir()) {
                level.setBlock(worldPosition,
                        ModBlocks.SLAB_CAP.get().defaultBlockState().setValue(SlabCapBlock.OFFSET, 1),
                        Block.UPDATE_ALL);
                below.syncCapBlocks();
            } else {
                level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        } else {
            level.setBlock(worldPosition, this.baseSlabState, Block.UPDATE_ALL);
        }
    }

    public void tryRestoreBaseIfEmpty() {
        if (this.level != null && !this.level.isClientSide && mountedState.isAir() && placedItems.isEmpty()) {
            removeCapBlocks();
            restoreCapOrBase();
        }
    }

    public void syncCapBlocks() {
        if (this.level == null || this.level.isClientSide) return;

        if (mountedState.isAir()) {
            removeCapBlocks();
            return;
        }

        VoxelShape lowerShape;
        VoxelShape upperShape = Shapes.empty();
        try (var ignored = SlabDelegationContext.enterPair(level, this, getLinkedPartnerHost())) {
            lowerShape = mountedState.getShape(level, worldPosition);
            if (!upperMountedState.isAir()) {
                upperShape = upperMountedState.getShape(level, worldPosition.above());
            }
        }

        boolean needOffset1 = !ShapeHelper.getUpperSlice(lowerShape).isEmpty()
                || !ShapeHelper.getLowerSlice(upperShape).isEmpty();
        boolean needOffset2 = !upperMountedState.isAir()
                && !ShapeHelper.getUpperSlice(upperShape).isEmpty();

        syncSingleCap(worldPosition.above(1), 1, needOffset1);
        syncSingleCap(worldPosition.above(2), 2, needOffset2);
    }

    private void syncSingleCap(BlockPos capPos, int offset, boolean needed) {
        if (this.level == null || capPos.getY() >= level.getMaxBuildHeight()) return;
        BlockState existing = level.getBlockState(capPos);

        // Never overwrite a stacked capBacked SlabHostBlock occupying this cell
        if (offset == 1 && level.getBlockEntity(capPos) instanceof SlabHostBlockEntity aboveHost
                && aboveHost.isCapBacked()) {
            return;
        }

        if (needed) {
            BlockState desired = ModBlocks.SLAB_CAP.get().defaultBlockState().setValue(SlabCapBlock.OFFSET, offset);
            if (existing.is(ModBlocks.SLAB_CAP.get())) {
                if (existing.getValue(SlabCapBlock.OFFSET) != offset) {
                    level.setBlock(capPos, desired, Block.UPDATE_ALL);
                }
            } else if (existing.canBeReplaced()) {
                level.setBlock(capPos, desired, Block.UPDATE_ALL);
            }
        } else if (existing.is(ModBlocks.SLAB_CAP.get()) && existing.getValue(SlabCapBlock.OFFSET) == offset) {
            level.setBlock(capPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    public void removeCapBlocks() {
        if (this.level == null || this.level.isClientSide) return;
        for (int offset = 1; offset <= 2; offset++) {
            BlockPos capPos = worldPosition.above(offset);
            if (capPos.getY() >= level.getMaxBuildHeight()) continue;
            BlockState st = level.getBlockState(capPos);
            if (st.is(ModBlocks.SLAB_CAP.get()) && st.getValue(SlabCapBlock.OFFSET) == offset) {
                level.setBlock(capPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    public void syncToClient() {
        setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    @SuppressWarnings("unchecked")
    public static void tick(Level level, BlockPos pos, BlockState state, SlabHostBlockEntity host) {
        if (host.mountedState.isAir() || host.tickerFailed) return;
        if (!(host.mountedState.getBlock() instanceof EntityBlock entityBlock)) return;

        BlockEntity vbe = host.getMountedBlockEntity();
        if (vbe == null) return;

        BlockEntityTicker<BlockEntity> ticker = (BlockEntityTicker<BlockEntity>)
                entityBlock.getTicker(level, host.mountedState, vbe.getType());
        if (ticker == null) return;

        try (var ignored = SlabDelegationContext.enterPair(level, host, host.getLinkedPartnerHost())) {
            ticker.tick(level, pos, host.mountedState, vbe);
        } catch (Throwable t) {
            host.tickerFailed = true;
            UniversalSlabsMod.LOGGER.error("Disabled ticker for mounted block {} at {}: {}",
                    host.mountedState.getBlock(), pos, t.getMessage());
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("CapBacked", capBacked);
        tag.put("BaseSlab", NbtUtils.writeBlockState(baseSlabState));
        tag.put("MountedState", NbtUtils.writeBlockState(mountedState));
        tag.put("UpperMountedState", NbtUtils.writeBlockState(upperMountedState));

        if (linkedPartnerPos != null) {
            tag.putLong("LinkedPos", linkedPartnerPos.asLong());
        }

        if (mountedBlockEntity != null) {
            tag.put("MountedBE", mountedBlockEntity.saveWithFullMetadata(registries));
        } else if (pendingBeTag != null) {
            tag.put("MountedBE", pendingBeTag.copy());
        }

        ListTag list = new ListTag();
        for (PlacedItem item : placedItems) {
            list.add(item.save(registries));
        }
        tag.put("PlacedItems", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        HolderGetter<Block> blockLookup = registries.lookupOrThrow(Registries.BLOCK);

        this.capBacked = tag.getBoolean("CapBacked");

        if (tag.contains("BaseSlab", Tag.TAG_COMPOUND)) {
            this.baseSlabState = NbtUtils.readBlockState(blockLookup, tag.getCompound("BaseSlab"));
        }
        if (tag.contains("MountedState", Tag.TAG_COMPOUND)) {
            this.mountedState = NbtUtils.readBlockState(blockLookup, tag.getCompound("MountedState"));
        } else {
            this.mountedState = Blocks.AIR.defaultBlockState();
        }
        if (tag.contains("UpperMountedState", Tag.TAG_COMPOUND)) {
            this.upperMountedState = NbtUtils.readBlockState(blockLookup, tag.getCompound("UpperMountedState"));
        } else {
            this.upperMountedState = Blocks.AIR.defaultBlockState();
        }

        this.linkedPartnerPos = tag.contains("LinkedPos", Tag.TAG_LONG)
                ? BlockPos.of(tag.getLong("LinkedPos"))
                : null;

        this.mountedBlockEntity = null;
        this.pendingBeTag = tag.contains("MountedBE", Tag.TAG_COMPOUND)
                ? tag.getCompound("MountedBE").copy()
                : null;
        this.tickerFailed = false;

        this.placedItems.clear();
        if (tag.contains("PlacedItems", Tag.TAG_LIST)) {
            ListTag list = tag.getList("PlacedItems", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                PlacedItem loaded = PlacedItem.load(list.getCompound(i), registries);
                if (!loaded.stack().isEmpty()) {
                    this.placedItems.add(loaded);
                }
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        ensureMountedBeInitialized();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
