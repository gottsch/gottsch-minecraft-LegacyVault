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
package mod.gottsch.neo.legacyvault.core.block.entity;

import mod.gottsch.neo.legacyvault.core.block.PersonalVaultBlock;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Created by Mark Gottschling on 2/18/2025
 */
public class AbstractVaultBlockEntity extends BlockEntity implements IVaultBlockEntity {

    private static final String FACING_TAG ="facing";
    private static final String OWNER_UUID_TAG = "ownerUuid";

    /** The FACING index value of the VaultBlock*/
    private Direction facing;
    private String ownerUuid;

    /*
     * The custom name of this block entity
     */
    private Component name;

    /*
     * Server updated properties
     */
    /** The number of players currently using this chest */
    public int openCount;
    /** Server sync counter (once per 20 ticks) */
    public int ticksSinceSync;

    /*
     * Client updated variables — shared by all vault types with a simple lid animation.
     * ClassicVaultBlockEntity overrides tickClient() for its more complex handle/bolt sequence.
     */
    /** The current angle of the lid (between 0 and 1) */
    protected float lidAngle;
    /** The angle of the lid last tick */
    protected float prevLidAngle;

    /*
     * The Vault block entity does NOT contain an IItemHandler as it will never hold
     * any real inventory. The inventory is pulled from the registry/file system per player and
     * the changes in the client container screen do not need to be reflected to the
     * back end entity.
     */

    public AbstractVaultBlockEntity(BlockEntityType<?> entityType, BlockPos blockPos, BlockState state) {
        super(entityType, blockPos, state);
    }

    /**
     *
     * @param sound
     */
    void playSound(SoundEvent sound) {
        double d0 = (double)getBlockPos().getX() + 0.5D;
        double d1 = (double)getBlockPos().getY() + 0.5D;
        double d2 = (double)getBlockPos().getZ() + 0.5D;
//		level.playSound(player, d0, d1, d2, sound, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
        level.playLocalSound(d0, d1, d2, sound, SoundSource.BLOCKS, 1.0F, 1.0F, false);
    }

    /**
     * what happens per tick in this entity on the server
     */
    public void tickServer() {
    }

    /**
     * Default lid animation — open when players are present, close when empty.
     * ClassicVaultBlockEntity overrides this with its handle/bolt sequence.
     */
    public void tickClient() {
        this.prevLidAngle = this.lidAngle;
        if (this.openCount > 0 && this.lidAngle == 0.0F) {
            this.playSound(SoundEvents.CHEST_OPEN);
        }

        if (this.openCount == 0 && this.lidAngle > 0.0F || this.openCount > 0 && this.lidAngle < 1.0F) {
            float prevAngle = this.lidAngle;

            if (this.openCount > 0) {
                this.lidAngle += 0.1F;
            } else {
                this.lidAngle -= 0.1F;
            }

            if (this.lidAngle > 1.0F) {
                this.lidAngle = 1.0F;
            }
            if (this.lidAngle < 0.5F && prevAngle >= 0.5F) {
                this.playSound(SoundEvents.CHEST_CLOSE);
            }
            if (this.lidAngle < 0.0F) {
                this.lidAngle = 0.0F;
            }
        }
    }

    public float getLidAngle() {
        return lidAngle;
    }

    public void setLidAngle(float lidAngle) {
        this.lidAngle = lidAngle;
    }

    public float getPrevLidAngle() {
        return prevLidAngle;
    }

    public void setPrevLidAngle(float prevLidAngle) {
        this.prevLidAngle = prevLidAngle;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        input.getInt(FACING_TAG).ifPresent(index -> this.setFacing(index.intValue()));
        input.getString(OWNER_UUID_TAG).ifPresent(this::setOwnerUuid);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (getFacing() != null) {
            output.putInt(FACING_TAG, getFacing().get3DDataValue());
        }
        if (getOwnerUuid() != null) {
            output.putString(OWNER_UUID_TAG, getOwnerUuid());
        }
    }

    /**
     * Runs on the server while the removed block's entity is still there, however the block was removed.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && state.getBlock() instanceof PersonalVaultBlock) {
            PersonalVaultBlock.releaseVault(level, pos, this);
        }
    }

    // The getUpdateTag()/handleUpdateTag() pair is called whenever the client receives a new chunk
    // it hasn't seen before. i.e. the chunk is loaded

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }


    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }


    public Direction getFacing() {
        return facing;
    }

    @Override
    public void setFacing(Direction facing) {
        this.facing = facing;
    }

    @Override
    public void setFacing(int facingIndex) {
        this.facing = Direction.from3DDataValue(facingIndex);
    }

    @Override
    public String getOwnerUuid() {
        return ownerUuid;
    }

    @Override
    public void setOwnerUuid(String ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    @Override
    public Component getCustomName() {
        return this.name;
    }

    @Override
    public void setCustomName(Component name) {
        this.name = name;
    }
}
