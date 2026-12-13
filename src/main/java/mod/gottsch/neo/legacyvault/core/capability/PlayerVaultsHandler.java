/*
 * This file is part of Legacy Vault.
 * Copyright (c) 2021 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.legacyvault.core.capability;

import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import mod.gottsch.neo.gottschcore.spatial.DimensionCoords;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * NeoForge attachment holder for {@link PlayerVaultData} (registered in {@link ModAttachments}).
 * All persistent state lives in PlayerVaultData (no loader-specific imports there).
 *
 * @author Mark Gottschling on May 11, 2021
 */
public class PlayerVaultsHandler implements IPlayerVaultsHandler, ValueIOSerializable {

    private final PlayerVaultData data = new PlayerVaultData();

    @Override
    public void serialize(ValueOutput output) {
        CompoundTag tag = data.save();
        output.putInt(PlayerVaultData.COUNT, data.getCount());
        output.putInt(PlayerVaultData.VAULT_TIER, data.getVaultTier());
        ValueOutput.TypedOutputList<CompoundTag> locations = output.list(PlayerVaultData.LOCATIONS, CompoundTag.CODEC);
        tag.getListOrEmpty(PlayerVaultData.LOCATIONS).compoundStream().forEach(locations::add);
    }

    @Override
    public void deserialize(ValueInput input) {
        CompoundTag tag = new CompoundTag();
        input.getInt(PlayerVaultData.COUNT).ifPresent(count -> tag.putInt(PlayerVaultData.COUNT, count));
        input.getInt(PlayerVaultData.VAULT_TIER).ifPresent(tier -> tag.putInt(PlayerVaultData.VAULT_TIER, tier));
        ListTag locations = new ListTag();
        input.listOrEmpty(PlayerVaultData.LOCATIONS, CompoundTag.CODEC).forEach(locations::add);
        tag.put(PlayerVaultData.LOCATIONS, locations);
        data.load(tag);
    }

    @Override
    public int getCount() { return data.getCount(); }

    @Override
    public void setCount(int size) { data.setCount(size); }

    @Override
    public List<DimensionCoords> getLocations() { return data.getLocations(); }

    @Override
    public void setLocations(List<DimensionCoords> locations) { data.setLocations(locations); }

    @Override
    public int getVaultTier() { return data.getVaultTier(); }

    @Override
    public void setVaultTier(int tier) { data.setVaultTier(tier); }
}
