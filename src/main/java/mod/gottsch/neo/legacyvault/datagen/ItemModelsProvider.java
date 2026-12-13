/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2022, Mark Gottschling (gottsch)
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
package mod.gottsch.neo.legacyvault.datagen;

import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.item.ModItems;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.core.Holder;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.stream.Stream;

/**
 * 
 * @author Mark Gottschling Feb 2, 2025
 *
 */
public class ItemModelsProvider extends ModelProvider {

	public ItemModelsProvider(PackOutput output) {
		super(output, LegacyVault.MOD_ID);
	}

	@Override
	protected void registerModels(BlockModelGenerators blockModels, ItemModelGenerators itemModels) {
		itemModels.generateFlatItem(ModItems.APPLICATION.get(), ModelTemplates.FLAT_ITEM);
		itemModels.generateFlatItem(ModItems.CONTRACT.get(), ModelTemplates.FLAT_ITEM);
		itemModels.generateFlatItem(ModItems.VAULT_UPGRADE.get(), ModelTemplates.FLAT_ITEM);

		blockItem(itemModels, ModItems.CLASSIC_VAULT);
		blockItem(itemModels, ModItems.RUSTIC_VAULT);
		blockItem(itemModels, ModItems.COMMUNITY_VAULT);
	}

	/**
	 * Vault items show the hand-written block model.
	 */
	private void blockItem(ItemModelGenerators itemModels, DeferredItem<Item> item) {
		itemModels.itemModelOutput.accept(item.get(), ItemModelUtils.plainModel(item.getId().withPrefix("block/")));
	}

	/**
	 * The blockstates and block models are hand-written, so none are expected here.
	 */
	@Override
	protected Stream<? extends Holder<Block>> getKnownBlocks() {
		return Stream.empty();
	}
}
