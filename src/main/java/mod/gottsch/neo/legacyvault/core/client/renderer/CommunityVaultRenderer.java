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

import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.block.entity.CommunityVaultBlockEntity;
import mod.gottsch.neo.legacyvault.core.client.model.CommunityVaultModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.Identifier;

/**
 * 
 * @author Mark Gottschling on Feb 18, 2025
 *
 */
public class CommunityVaultRenderer extends AbstractVaultRenderer<CommunityVaultBlockEntity> {
	public static final Identifier COMMUNITY_VAULT_RENDERER_ATLAS_TEXTURE = Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "entity/vault/community_vault");

	public CommunityVaultRenderer(BlockEntityRendererProvider.Context context) {
		super(context, new CommunityVaultModel(context.bakeLayer(CommunityVaultModel.LAYER_LOCATION)), COMMUNITY_VAULT_RENDERER_ATLAS_TEXTURE);
	}
}
