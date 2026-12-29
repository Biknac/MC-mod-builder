package com.universalslabs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.util.PlacedItem;
import com.universalslabs.util.SlabDelegationContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

public class SlabHostRenderer implements BlockEntityRenderer<SlabHostBlockEntity> {
    private final BlockRenderDispatcher blockRenderer;
    private final BlockColors blockColors;
    private final ItemRenderer itemRenderer;
    private final BlockEntityRenderDispatcher beRendererDispatcher;

    public SlabHostRenderer(BlockEntityRendererProvider.Context context) {
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.blockColors = Minecraft.getInstance().getBlockColors();
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
        this.beRendererDispatcher = context.getBlockEntityRenderDispatcher();
    }

    @Override
    public void render(SlabHostBlockEntity host, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = host.getLevel();
        if (level == null) return;

        BlockPos pos = host.getBlockPos();
        BlockPos abovePos = pos.above(1);
        BlockPos upperPos = pos.above(2);

        // 1. Base bottom slab (skipped for capBacked stacked hosts since the host below already rendered it)
        if (!host.isCapBacked()) {
            BlockState base = host.getBaseSlabState();
            int baseLight = computeSafeLight(level, pos, abovePos, base);
            renderBlockState(level, base, pos, poseStack, bufferSource, baseLight, packedOverlay);
        }

        int upperLight = computeSafeLight(level, abovePos, pos, host.getMountedState());

        // 2. Lower mounted block (or LOWER half of door / double plant, or FOOT/HEAD half of bed)
        BlockState mounted = host.getMountedState();
        if (!mounted.isAir()) {
            poseStack.pushPose();
            poseStack.translate(0.0, 0.5, 0.0);

            if (mounted.getRenderShape() == RenderShape.MODEL) {
                renderBlockState(level, mounted, abovePos, poseStack, bufferSource, upperLight, packedOverlay);
            }

            BlockEntity vbe = host.getMountedBlockEntity();
            if (vbe != null) {
                BlockEntityRenderer<BlockEntity> renderer = beRendererDispatcher.getRenderer(vbe);
                if (renderer != null) {
                    try (var ignored = SlabDelegationContext.enterPair(level, host, host.getLinkedPartnerHost())) {
                        renderer.render(vbe, partialTick, poseStack, bufferSource, upperLight, packedOverlay);
                    } catch (Throwable ignored) {
                        // Guard render loop against unusual modded BlockEntityRenderers
                    }
                }
            }
            poseStack.popPose();
        }

        // 3. Upper half of vertical two-block objects (doors, double plants) at y + 1.5
        BlockState upperMounted = host.getUpperMountedState();
        if (!upperMounted.isAir() && upperMounted.getRenderShape() == RenderShape.MODEL) {
            int topLight = computeSafeLight(level, upperPos, abovePos, upperMounted);
            poseStack.pushPose();
            poseStack.translate(0.0, 1.5, 0.0);
            renderBlockState(level, upperMounted, upperPos, poseStack, bufferSource, topLight, packedOverlay);
            poseStack.popPose();
        }

        // 4. Loose items placed directly onto the slab/cap surface
        for (PlacedItem item : host.getPlacedItems()) {
            if (item.stack().isEmpty()) continue;
            poseStack.pushPose();
            double yOff = item.upright() ? 0.22 : 0.025;
            poseStack.translate(item.localX(), 0.5 + yOff, item.localZ());
            poseStack.mulPose(Axis.YP.rotationDegrees(-item.yaw() + 180.0F));
            if (!item.upright()) {
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            }
            poseStack.scale(0.45F, 0.45F, 0.45F);
            itemRenderer.renderStatic(item.stack(), ItemDisplayContext.FIXED, upperLight, packedOverlay,
                    poseStack, bufferSource, level, pos.hashCode());
            poseStack.popPose();
        }
    }

    /**
     * Uses entity-format block sheets (Sheets.cutoutBlockSheet / translucentCullBlockSheet)
     * with ModelBlockRenderer.renderModel so faces touching adjacent slabs/blocks never suffer
     * pitch-black chunk-AO sampling bugs, while preserving BlockColors (redstone, grass, plants).
     */
    private void renderBlockState(Level level, BlockState state, BlockPos colorPos, PoseStack poseStack,
                                  MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) return;
        BakedModel model = blockRenderer.getBlockModel(state);
        RandomSource random = RandomSource.create(state.getSeed(colorPos));

        int tint = blockColors.getColor(state, level, colorPos, 0);
        float r = 1.0F;
        float g = 1.0F;
        float b = 1.0F;
        if (tint != -1) {
            r = (float) ((tint >> 16) & 0xFF) / 255.0F;
            g = (float) ((tint >> 8) & 0xFF) / 255.0F;
            b = (float) (tint & 0xFF) / 255.0F;
        }

        for (RenderType chunkType : model.getRenderTypes(state, random, ModelData.EMPTY)) {
            RenderType entityType = toEntityRenderType(chunkType);
            blockRenderer.getModelRenderer().renderModel(
                    poseStack.last(),
                    bufferSource.getBuffer(entityType),
                    state, model,
                    r, g, b,
                    packedLight, packedOverlay,
                    ModelData.EMPTY,
                    chunkType);
        }
    }

    private static RenderType toEntityRenderType(RenderType chunkType) {
        if (chunkType == RenderType.translucent() || chunkType == RenderType.tripwire()) {
            return Sheets.translucentCullBlockSheet();
        }
        return Sheets.cutoutBlockSheet();
    }

    private static int computeSafeLight(Level level, BlockPos primaryPos, BlockPos fallbackPos, BlockState state) {
        int emissive = state.isAir() ? 0 : state.getLightEmission(level, primaryPos);
        if (emissive >= 15) return LightTexture.FULL_BRIGHT;

        int packed = LevelRenderer.getLightColor(level, primaryPos);
        int sky = LightTexture.sky(packed);
        int blk = LightTexture.block(packed);

        if (sky == 0 && blk == 0) {
            int fb = LevelRenderer.getLightColor(level, fallbackPos);
            sky = Math.max(sky, LightTexture.sky(fb));
            blk = Math.max(blk, LightTexture.block(fb));
        }

        if (sky == 0 && blk == 0) {
            for (Direction dir : Direction.values()) {
                BlockPos nPos = primaryPos.relative(dir);
                BlockState nState = level.getBlockState(nPos);
                if (!nState.isSolidRender(level, nPos)) {
                    int nLight = LevelRenderer.getLightColor(level, nPos);
                    sky = Math.max(sky, LightTexture.sky(nLight));
                    blk = Math.max(blk, LightTexture.block(nLight));
                }
            }
        }

        blk = Math.max(blk, emissive);
        return LightTexture.pack(blk, sky);
    }

    @Override
    public AABB getRenderBoundingBox(SlabHostBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).expandTowards(0.0, 2.5, 0.0);
    }
}
