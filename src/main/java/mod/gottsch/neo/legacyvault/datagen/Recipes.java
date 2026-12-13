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


import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.block.ModBlocks;
import mod.gottsch.neo.legacyvault.core.item.ModItems;
import mod.gottsch.neo.legacyvault.core.recipe.condition.VaultEasyTierCondition;
import mod.gottsch.neo.legacyvault.core.recipe.condition.VaultHardTierCondition;
import mod.gottsch.neo.legacyvault.core.recipe.condition.VaultNormalTierCondition;
import mod.gottsch.neo.legacyvault.core.tags.ModTags;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.concurrent.CompletableFuture;

/**
 * NeoForge has no multi-alternative ConditionalRecipe: a condition gates a whole recipe file.
 * So each vault gets one file per tier. The 1.20.1 ConditionalRecipe used the first alternative whose
 * condition passed (order: normal, easy, hard); the NOT conditions below keep that precedence, so only
 * one recipe per vault loads even if a datapack puts the vault in several tier tags.
 * The normal-tier file keeps the original recipe id (e.g. legacyvault:rustic_vault).
 *
 * @author Mark Gottschling Feb 2, 2025
 */
public class Recipes extends RecipeProvider {

	public Recipes(HolderLookup.Provider registries, RecipeOutput output) {
		super(registries, output);
	}

	private ICondition[] normalTier() {
		return new ICondition[] {VaultNormalTierCondition.INSTANCE};
	}

	private ICondition[] easyTier() {
		return new ICondition[] {VaultEasyTierCondition.INSTANCE, NeoForgeConditions.not(VaultNormalTierCondition.INSTANCE)};
	}

	private ICondition[] hardTier() {
		return new ICondition[] {VaultHardTierCondition.INSTANCE, NeoForgeConditions.not(VaultNormalTierCondition.INSTANCE), NeoForgeConditions.not(VaultEasyTierCondition.INSTANCE)};
	}

	private static ResourceKey<Recipe<?>> id(String path) {
		return ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, path));
	}

	@Override
	protected void buildRecipes() {
		RecipeOutput recipe = output;

		// contract
		shaped(RecipeCategory.MISC, ModItems.CONTRACT.get())
				.pattern("pip")
				.pattern("pip")
				.pattern("pip")
				.define('p', Items.PAPER)
				.define('i', Items.INK_SAC)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.PAPER, Items.INK_SAC))
				.save(recipe);

		// rustic vault
		shaped(RecipeCategory.MISC, ModBlocks.RUSTIC_VAULT.get())
				.pattern(	"iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.NORMAL_RECIPE_BASE_MATERIALS)// Items.IRON_INGOT)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.CHEST)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.CHEST, Items.IRON_INGOT, ModItems.CONTRACT.get()))
				.save(recipe.withConditions(normalTier()), id("rustic_vault"));
		buildEasyTierVaultRecipe(recipe.withConditions(easyTier()));
		buildHardTierVaultRecipe(recipe.withConditions(hardTier()));

		// classic vault
		shaped(RecipeCategory.MISC, ModBlocks.CLASSIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.NORMAL_RECIPE_BASE_MATERIALS)//Items.IRON_INGOT)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.BARREL)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.BARREL, Items.IRON_INGOT, ModItems.CONTRACT.get()))
				.save(recipe.withConditions(normalTier()), id("classic_vault"));

		shaped(RecipeCategory.MISC, ModBlocks.CLASSIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.EASY_RECIPE_BASE_MATERIALS)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.BARREL)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.BARREL, ModItems.CONTRACT.get()))
				.save(recipe.withConditions(easyTier()), id("classic_vault_easy"));

		shaped(RecipeCategory.MISC, ModBlocks.CLASSIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.HARD_RECIPE_BASE_MATERIALS)//Items.IRON_BLOCK)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.BARREL)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.BARREL, Items.IRON_BLOCK, ModItems.CONTRACT.get()))
				.save(recipe.withConditions(hardTier()), id("classic_vault_hard"));
	}

	protected void buildNormalTierVaultRecipe(RecipeOutput recipe) {

		shaped(RecipeCategory.MISC, ModBlocks.RUSTIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', Items.IRON_INGOT)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.CHEST)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.CHEST, Items.IRON_INGOT, ModItems.CONTRACT.get()))
				.save(recipe, id("rustic_vault"));
	}

	protected void buildEasyTierVaultRecipe(RecipeOutput recipe) {

		shaped(RecipeCategory.MISC, ModBlocks.RUSTIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.EASY_RECIPE_BASE_MATERIALS)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.CHEST)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.CHEST, ModItems.CONTRACT.get()))
				.save(recipe, id("rustic_vault_easy"));
	}

	protected void buildHardTierVaultRecipe(RecipeOutput recipe) {

		shaped(RecipeCategory.MISC, ModBlocks.RUSTIC_VAULT.get())
				.pattern("iiv")
				.pattern("ici")
				.pattern("iii")
				.define('i', ModTags.Items.HARD_RECIPE_BASE_MATERIALS) //Items.IRON_BLOCK)
				.define('v', ModTags.Items.VAULT_CONTRACTS)
				.define('c', Items.CHEST)
				.unlockedBy("has", InventoryChangeTrigger.TriggerInstance.hasItems(
						Items.CHEST, Items.IRON_BLOCK, ModItems.CONTRACT.get()))
				.save(recipe, id("rustic_vault_hard"));
	}

	public static class Runner extends RecipeProvider.Runner {
		public Runner(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
			super(output, registries);
		}

		@Override
		protected RecipeProvider createRecipeProvider(HolderLookup.Provider registries, RecipeOutput output) {
			return new Recipes(registries, output);
		}

		@Override
		public String getName() {
			return "Recipes: " + LegacyVault.MOD_ID;
		}
	}
}
