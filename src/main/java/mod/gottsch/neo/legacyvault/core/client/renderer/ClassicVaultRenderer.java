/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2021 Mark Gottschling (gottsch)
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

import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.block.entity.ClassicVaultBlockEntity;
import mod.gottsch.neo.legacyvault.core.client.model.ClassicVaultModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 
 * @author Mark Gottschling on Aug 9, 2022
 *
 */
public class ClassicVaultRenderer extends AbstractVaultRenderer<ClassicVaultBlockEntity> {
	public static final Identifier VAULT_RENDERER_ATLAS_TEXTURE = Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "entity/vault/vault");

	public ClassicVaultRenderer(BlockEntityRendererProvider.Context context) {
		super(context, new ClassicVaultModel(context.bakeLayer(ClassicVaultModel.LAYER_LOCATION)), VAULT_RENDERER_ATLAS_TEXTURE);
	}

	@Override
	public void extractRenderState(ClassicVaultBlockEntity vault, VaultRenderState state, float partialTicks, Vec3 cameraPosition,
								   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		super.extractRenderState(vault, state, partialTicks, cameraPosition, breakProgress);
		state.handleAngle = Mth.lerp(partialTicks, vault.getPrevHandleAngle(), vault.getHandleAngle());
		state.boltPosition = vault.getBoltPosition();
	}
}
