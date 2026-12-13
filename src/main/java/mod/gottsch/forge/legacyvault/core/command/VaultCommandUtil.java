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
package mod.gottsch.forge.legacyvault.core.command;

import mod.gottsch.forge.gottschcore.command.CommandResponseFormatter;
import mod.gottsch.forge.legacyvault.core.persistence.VaultPersistenceManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Shared replies of the vault commands.
 *
 * @author Mark Gottschling on 12/12/2026
 */
final class VaultCommandUtil {

    private VaultCommandUtil() {}

    /**
     * Tells the admin that nothing was done because the player's vault file could not be read, and how to
     * get the vault working again. Returns the command result.
     */
    static int sendNotLoaded(CommandSourceStack source, ServerPlayer target) {
        String name = target.getScoreboardName();
        List<Component> lines = CommandResponseFormatter.formatFailure(
                Component.literal("The vault of " + name + " is locked"),
                Component.literal("Its file could not be read and has not been changed: "
                        + VaultPersistenceManager.displayPath(VaultPersistenceManager.generateKey(target))
                        + ". The reason is in legacyvault.log. Restore the file, or move it away to start an empty vault, then run /legacyvault reload " + name + "."));
        lines.forEach(line -> source.sendSuccess(() -> line, false));
        return 0;
    }
}
