/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2025 Mark Gottschling (gottsch)
 *
 * All rights reserved.
 *
 * Legacy Vault is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Legacy Vault is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Legacy Vault.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */
package mod.gottsch.neo.legacyvault.core.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mod.gottsch.neo.legacyvault.core.block.ILegacyVaultBlock;
import mod.gottsch.neo.legacyvault.core.block.entity.AbstractVaultBlockEntity;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a vault with its lid. Each vault type gives its own model and texture.
 *
 * Created by Mark Gottschling on 2/18/2025
 */
public abstract class AbstractVaultRenderer<T extends AbstractVaultBlockEntity> implements BlockEntityRenderer<T, VaultRenderState> {

    private final SpriteGetter sprites;
    private final SpriteId sprite;
    private final Model<VaultRenderState> vaultModel;

    /**
     * @param texture on the block atlas (see assets/minecraft/atlases/blocks.json)
     */
    protected AbstractVaultRenderer(BlockEntityRendererProvider.Context context, Model<VaultRenderState> vaultModel, Identifier texture) {
        this.sprites = context.sprites();
        this.vaultModel = vaultModel;
        this.sprite = new SpriteId(TextureAtlas.LOCATION_BLOCKS, texture);
    }

    @Override
    public VaultRenderState createRenderState() {
        return new VaultRenderState();
    }

    @Override
    public void extractRenderState(T vault, VaultRenderState state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(vault, state, partialTicks, cameraPosition, breakProgress);
        state.facing = vault.getLevel() != null ? vault.getBlockState().getValue(ILegacyVaultBlock.FACING) : Direction.NORTH;
        state.lidAngle = Mth.lerp(partialTicks, vault.getPrevLidAngle(), vault.getLidAngle());
    }

    @Override
    public void submit(VaultRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        // The model is authored upside down, with its origin 1.5 blocks up.
        poseStack.translate(0.5, 1.5, 0.5);
        poseStack.scale(-1, -1, 1);
        poseStack.mulPose(Axis.YP.rotationDegrees(-getHorizontalAngle(state.facing)));
        collector.submitModel(vaultModel, state, poseStack, state.lightCoords, OverlayTexture.NO_OVERLAY, -1,
                sprite, sprites, 0, state.breakProgress);
        poseStack.popPose();
    }

    /**
     * Angles for a model whose front faces north.
     */
    private static int getHorizontalAngle(Direction facing) {
        return switch (facing) {
            case SOUTH -> 180;
            case WEST -> 90;
            case EAST -> -90;
            default -> 0;
        };
    }
}
