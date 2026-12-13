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
package mod.gottsch.neo.legacyvault.datagen;

import mod.gottsch.neo.legacyvault.core.LegacyVault;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;


/**
 * 
 * @author Mark Gottschling on Feb 2, 2025
 *
 */
@EventBusSubscriber(modid = LegacyVault.MOD_ID)
public class DataGenerators {

	@SubscribeEvent
	public static void gatherData(GatherDataEvent.Client event) {
		event.createProvider(Recipes.Runner::new);
		event.createProvider(ModBlockTagsProvider::new);
		event.createProvider(ItemTagsProvider::new);
		event.createProvider(ItemModelsProvider::new);
		event.createProvider(output -> new LanguageGen(output, "en_us"));
	}
}