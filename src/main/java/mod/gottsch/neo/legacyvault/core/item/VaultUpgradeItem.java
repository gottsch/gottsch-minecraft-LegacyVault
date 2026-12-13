/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.legacyvault.core.item;

import java.util.function.Consumer;
import net.minecraft.world.item.component.TooltipDisplay;
import mod.gottsch.neo.legacyvault.core.util.LangUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;


/**
 * Consumed when right-clicked on a personal vault owned by the player.
 * Increments the player's vault tier by one, up to the configured maxTier.
 * Not craftable — obtained as loot or a reward.
 *
 * @author Mark Gottschling on May 2026
 */
public class VaultUpgradeItem extends Item {

    public VaultUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        LangUtil.appendAdvancedHoverText(flag, tooltip, t ->
                t.accept(Component.translatable(LangUtil.tooltip("vault_upgrade")).withStyle(ChatFormatting.GRAY))
        );
    }
}
