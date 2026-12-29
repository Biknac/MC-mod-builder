package com.universalslabs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.universalslabs.block.entity.SlabHostBlockEntity;
import com.universalslabs.util.PlacedItem;
import com.universalslabs.util.SlabDelegationContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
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
    private final ItemRenderer itemRenderer;
    private final BlockEntityRenderDispatcher beRendererDispatcher;

    public SlabHostRenderer(BlockEntityRendererProvider.Context context) {
        this.blockRenderer = context.getBlockRenderDispatcher();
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
        int upperLight = LevelRenderer.getLightColor(level, abovePos);
        RandomSource random = RandomSource.create();

        // 1. Base bottom slab
        renderBlockState(level, host.getBaseSlabState(), pos, poseStack, bufferSource, packedOverlay, random);

        // 2. Lower mounted block (or LOWER half of door / double plant, or FOOT/HEAD half of bed)
        BlockState mounted = host.getMountedState();
        if (!mounted.isAir()) {
            poseStack.pushPose();
            poseStack.translate(0.0, 0.5, 0.0);

            if (mounted.getRenderShape() == RenderShape.MODEL) {
                renderBlockState(level, mounted, abovePos, poseStack, bufferSource, packedOverlay, random);
            }

            // Dynamic BlockEntity renderers (beds, chests, enchanting tables, modded machines)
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
            poseStack.pushPose();
            poseStack.translate(0.0, 1.5, 0.0);
            renderBlockState(level, upperMounted, upperPos, poseStack, bufferSource, packedOverlay, random);
            poseStack.popPose();
        }

        // 4. Loose items placed directly onto the slab surface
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

    private void renderBlockState(Level level, BlockState state, BlockPos lightPos, PoseStack poseStack,
                                  MultiBufferSource bufferSource, int packedOverlay, RandomSource random) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) return;
        BakedModel model = blockRenderer.getBlockModel(state);
        long seed = state.getSeed(lightPos);
        for (RenderType renderType : model.getRenderTypes(state, random, ModelData.EMPTY)) {
            blockRenderer.getModelRenderer().tesselateBlock(
                    level, model, state, lightPos, poseStack,
                    bufferSource.getBuffer(renderType), false,
                    random, seed, packedOverlay, ModelData.EMPTY, renderType);
        }
    }

    @Override
    public AABB getRenderBoundingBox(SlabHostBlockEntity blockEntity) {
        return new AABB(blockEntity.getBlockPos()).expandTowards(0.0, 2.5, 0.0);
    }
}
