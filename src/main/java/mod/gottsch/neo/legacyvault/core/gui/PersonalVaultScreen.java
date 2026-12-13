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
package mod.gottsch.neo.legacyvault.core.gui;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.config.Config;
import mod.gottsch.neo.legacyvault.core.capability.IPlayerVaultsHandler;
import mod.gottsch.neo.legacyvault.core.capability.ModAttachments;
import mod.gottsch.neo.legacyvault.core.inventory.PersonalVaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.inventory.VaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.inventory.VaultSlot;
import mod.gottsch.neo.legacyvault.core.network.SortVaultPacket;
import mod.gottsch.neo.legacyvault.core.util.LangUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * @author Mark Gottschling on 2/21/2025
 */
public class PersonalVaultScreen extends VaultScreen {

    private static final Identifier BG_TEXTURE =
            Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, "textures/gui/container/personal_vault.png");

    // Scrollbar geometry (panel-relative)
    private static final int SCROLLBAR_X = 172;
    private static final int SCROLLBAR_Y = 42;
    private static final int SCROLLBAR_WIDTH = 12;
    private static final int SCROLLBAR_HEIGHT = PersonalVaultContainerMenu.VISIBLE_ROWS * 18 - 2; // 90
    private static final int THUMB_HEIGHT = 15;

    // UV coordinates of the scrollbar thumb sprite within the texture sheet
    private static final int THUMB_U = 232;
    private static final int THUMB_V = 0;

    // UV coordinates of the locked-slot overlay sprite within the texture sheet
    private static final int LOCKED_SLOT_U = 196;
    private static final int LOCKED_SLOT_V = 0;

    private float scrollOffs = 0.0f;
    private boolean isDraggingScrollBar = false;

    private EditBox searchBox;
    private final Set<Integer> dimmedSlots = new HashSet<>();

    public PersonalVaultScreen(VaultContainerMenu containerMenu, Inventory inventory, Component name) {
        super(containerMenu, inventory, name, 195, 238);
    }

    @Override
    protected void init() {
        super.init();
        // Search box: panel x=8, y=18 → screen-absolute
        searchBox = new EditBox(this.font, leftPos + 8, topPos + 18, 142, 20, Component.empty());
        searchBox.setMaxLength(50);
        searchBox.setResponder(this::onSearchChanged);
        addRenderableWidget(searchBox);

        // Sort button: immediately right of search box
        addRenderableWidget(Button.builder(Component.literal("Az"), b -> sendSortRequest())
                .pos(leftPos + 152, topPos + 18)
                .size(20, 20)
                .build());
    }

    // -------------------------------------------------------------------------
    // Rendering
    // -------------------------------------------------------------------------

    @Override
    protected Identifier getBgTexture() {
        return BG_TEXTURE;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        if (isScrollBarActive()) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BG_TEXTURE, leftPos + SCROLLBAR_X, getThumbTop(),
                    THUMB_U, THUMB_V, SCROLLBAR_WIDTH, THUMB_HEIGHT, 256, 256);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        final int LABEL_X = 8;
        gui.text(this.font,
                Component.translatable(LangUtil.screen("personal_vault.name")).getString(),
                LABEL_X, 6, Color.DARK_GRAY.getRGB(), false);

        gui.text(this.font, this.playerInventoryTitle,
                LABEL_X, personalMenu().getPlayerInventoryYPos() - 12,
                Color.DARK_GRAY.getRGB(), false);

        if (Config.ServerConfig.PERSONAL.enabled.get()) {
            String vaultsRemaining;
            if (!Config.ServerConfig.PERSONAL.unlimitedVaults.get()) {
                IPlayerVaultsHandler cap = ModAttachments.getPlayerVaults(getInventory().player)
                        .orElseThrow(() -> new RuntimeException("player does not have PlayerVaultsHandler capability"));
                vaultsRemaining = Component.translatable(LangUtil.screen("vaults_remaining"),
                        String.valueOf(Config.ServerConfig.PERSONAL.vaultsPerPlayer.get() - cap.getCount()),
                        Config.ServerConfig.PERSONAL.vaultsPerPlayer.get()).getString();
            } else {
                vaultsRemaining = Component.translatable(LangUtil.screen("unlimited_vaults")).getString();
            }
            gui.text(this.font, vaultsRemaining, LABEL_X, getMenu().getVaultsRemainingYPos(),
                    Color.DARK_GRAY.getRGB(), false);
        }
    }

    @Override
    protected void extractOverlays(GuiGraphicsExtractor graphics) {
        int firstSlot = personalMenu().getContainerFirstSlotIndex();
        int activeSlots = personalMenu().getVaultTier() * 9;
        int totalSlots = personalMenu().getMaxTier() * 9;

        for (int i = 0; i < totalSlots; i++) {
            Slot slot = getMenu().slots.get(firstSlot + i);
            if (slot.y < 0) continue;  // off-viewport
            int invSlot = slot.getSlotIndex();

            if (invSlot >= activeSlots) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, BG_TEXTURE,
                        slot.x - 1, slot.y - 1,
                        LOCKED_SLOT_U, LOCKED_SLOT_V, 18, 18, 256, 256);
            } else if (dimmedSlots.contains(invSlot)) {
                graphics.fill(slot.x, slot.y,
                        slot.x + 16, slot.y + 16,
                        0xA0101010);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Mouse / keyboard input
    // -------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && isScrollBarActive()) {
            int thumbTop = getThumbTop();
            if (event.x() >= leftPos + SCROLLBAR_X && event.x() < leftPos + SCROLLBAR_X + SCROLLBAR_WIDTH
                    && event.y() >= thumbTop && event.y() < thumbTop + THUMB_HEIGHT) {
                isDraggingScrollBar = true;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (isDraggingScrollBar) {
            int trackTop = topPos + SCROLLBAR_Y;
            int trackRange = SCROLLBAR_HEIGHT - THUMB_HEIGHT;
            scrollOffs = (float) ((event.y() - trackTop - THUMB_HEIGHT / 2.0) / trackRange);
            scrollOffs = Mth.clamp(scrollOffs, 0.0f, 1.0f);
            applyScroll();
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (isDraggingScrollBar) {
            isDraggingScrollBar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double delta) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, delta)) return true;
        if (!isScrollBarActive()) return false;
        int scrollableRows = personalMenu().getMaxTier() - PersonalVaultContainerMenu.VISIBLE_ROWS;
        scrollOffs = Mth.clamp(scrollOffs - (float) (delta / scrollableRows), 0.0f, 1.0f);
        applyScroll();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // ESC must always reach the screen so the player can close the GUI,
        // even while the search box has keyboard focus.
        if (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            return super.keyPressed(event);
        }
        if (searchBox.keyPressed(event)) return true;
        if (searchBox.isFocused() && searchBox.isVisible()) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchBox.charTyped(event)) return true;
        return super.charTyped(event);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private boolean isScrollBarActive() {
        return personalMenu().getMaxTier() > PersonalVaultContainerMenu.VISIBLE_ROWS;
    }

    private int getThumbTop() {
        int trackRange = SCROLLBAR_HEIGHT - THUMB_HEIGHT;
        return topPos + SCROLLBAR_Y + (int) (scrollOffs * trackRange);
    }

    private void applyScroll() {
        int scrollableRows = personalMenu().getMaxTier() - PersonalVaultContainerMenu.VISIBLE_ROWS;
        int firstRow = Math.round(scrollOffs * scrollableRows);
        personalMenu().scrollTo(firstRow);
    }

    private void onSearchChanged(String query) {
        dimmedSlots.clear();
        if (query.isEmpty()) return;
        String lower = query.toLowerCase(Locale.ROOT);
        // Walk the full backing inventory (not just the visible viewport)
        int total = personalMenu().getMaxTier() * 9;
        for (int invSlot = 0; invSlot < total; invSlot++) {
            ItemStack stack = personalMenu().getVaultInventory().getItem(invSlot);
            if (!stack.isEmpty()) {
                String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
                if (!name.contains(lower)) {
                    dimmedSlots.add(invSlot);
                }
            }
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredSlot != null
                && hoveredSlot.index >= personalMenu().getContainerFirstSlotIndex()
                && !stack.isEmpty()) {
            int total = countItemTotal(stack);
            if (total > stack.getCount()) {
                tooltip.add(Component.literal("× " + total + " in vault")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        return tooltip;
    }

    private int countItemTotal(ItemStack target) {
        int total = 0;
        int activeSlots = personalMenu().getVaultTier() * 9;
        for (int i = 0; i < activeSlots; i++) {
            ItemStack s = personalMenu().getVaultInventory().getItem(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(target, s)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private void sendSortRequest() {
        ClientPacketDistributor.sendToServer(SortVaultPacket.INSTANCE);
    }

    private PersonalVaultContainerMenu personalMenu() {
        return (PersonalVaultContainerMenu) getMenu();
    }
}
