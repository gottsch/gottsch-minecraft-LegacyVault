/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2022 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.legacyvault.core.gui;

import net.minecraft.client.renderer.RenderPipelines;
import java.awt.Color;


import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.capability.IPlayerVaultsHandler;
import mod.gottsch.neo.legacyvault.core.capability.ModAttachments;
import mod.gottsch.neo.legacyvault.core.config.Config.ServerConfig;
import mod.gottsch.neo.legacyvault.core.inventory.VaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.util.LangUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * TODO going to need a CommunityVaultScreen and remove all the respective conditional code in each.
 * TODO abstract out the screen because most of the code is the same.
 * @author Mark Gottschling on Jun 21, 2022
 *
 */
public class VaultScreen extends AbstractContainerScreen<VaultContainerMenu> {
	// the resource locations for the background images of the GUI
	private static final Identifier BG_TEXTURE = Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "textures/gui/container/standard_vault.png");
	private static final Identifier LARGE_BG_TEXTURE = Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "textures/gui/container/large_vault.png");
	private static final Identifier XLARGE_BG_TEXTURE = Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "textures/gui/container/xlarge_vault.png");

	private Identifier bgTexture;
	private Inventory inventory;
	/**
	 * 
	 * @param containerMenu
	 * @param inventory
	 * @param name
	 */
	public VaultScreen(VaultContainerMenu containerMenu, Inventory inventory, Component name) {
		this(containerMenu, inventory, name, 247, 246);
	}

	protected VaultScreen(VaultContainerMenu containerMenu, Inventory inventory, Component name, int imageWidth, int imageHeight) {
		super(containerMenu, inventory, name, imageWidth, imageHeight);

		this.inventory = inventory;

		// placeholder dimensions — will be replaced when the scrollable upgrade GUI is built
		bgTexture = XLARGE_BG_TEXTURE;
	}

    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        extractOverlays(graphics);
    }

    /**
     * Called after slots and widgets are rendered but before the tooltip.
     * Subclasses override to draw locked-slot overlays, search dimming, etc.
     */
    protected void extractOverlays(GuiGraphicsExtractor graphics) {
        // no-op by default
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
		final int LABEL_XPOS = 8;
		final int FONT_Y_SPACING = 12;
		final int CHEST_LABEL_YPOS = getMenu().getTitleYPos() - FONT_Y_SPACING;
        gui.text(this.font, Component.translatable(LangUtil.screen("vault.name")).getString(), LABEL_XPOS, CHEST_LABEL_YPOS, Color.DARK_GRAY.getRGB(), false);

		String vaultsRemaining = "";

		if (ServerConfig.COMMUNITY.enabled.get()) {
			vaultsRemaining = Component.translatable(LangUtil.screen("community_vault")).getString();
		}
		else if (ServerConfig.PERSONAL.enabled.get()){
			// check for unlimited
			if (!ServerConfig.PERSONAL.unlimitedVaults.get()) {
				IPlayerVaultsHandler cap = ModAttachments.getPlayerVaults(inventory.player).orElseThrow(() -> {
					return new RuntimeException("player does not have PlayerVaultsHandler capability.'");
				});
				vaultsRemaining = Component.translatable(LangUtil.screen("vaults_remaining"), String.valueOf(ServerConfig.PERSONAL.vaultsPerPlayer.get() - cap.getCount()), ServerConfig.PERSONAL.vaultsPerPlayer.get()).getString();
			}
			else {
				vaultsRemaining = Component.translatable(LangUtil.screen("unlimited_vaults")).getString();
			}
		}
		gui.text(this.font, vaultsRemaining, LABEL_XPOS, getMenu().getVaultsRemainingYPos(), Color.DARK_GRAY.getRGB(), false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        graphics.blit(RenderPipelines.GUI_TEXTURED, getBgTexture(), leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
    }

	protected Identifier getBgTexture() {
		return bgTexture;
	}

	public Inventory getInventory() {
		return inventory;
	}
}
