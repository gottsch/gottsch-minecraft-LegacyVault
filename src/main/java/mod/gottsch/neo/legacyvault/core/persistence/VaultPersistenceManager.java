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
package mod.gottsch.neo.legacyvault.core.persistence;

import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.util.ProblemReporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.capability.IPlayerVaultsHandler;
import mod.gottsch.neo.legacyvault.core.capability.ModAttachments;
import mod.gottsch.neo.legacyvault.core.config.Config;
import mod.gottsch.neo.legacyvault.core.config.Config.ServerConfig;
import mod.gottsch.neo.legacyvault.core.crypto.MasterSecretManager;
import mod.gottsch.neo.legacyvault.core.crypto.VaultCrypto;
import mod.gottsch.neo.legacyvault.core.enums.GameType;
import mod.gottsch.neo.legacyvault.core.util.LangUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;

import javax.crypto.SecretKey;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Mark Gottschling on 2/16/2025
 */
public class VaultPersistenceManager {
    // the game's problem reports take an slf4j logger
    private static final Logger PROBLEM_LOGGER = LoggerFactory.getLogger(LegacyVault.MOD_ID);


    /** NBT key for the player's current vault tier inside the persisted file. */
    public static final String VAULT_TIER_KEY = "vaultTier";
    /** NBT key for the per-world tier map (used when resetTierPerWorld is enabled). */
    public static final String PER_WORLD_TIERS_KEY = "perWorldTiers";

    private static final Map<String, NonNullList<ItemStack>> REGISTRY = new ConcurrentHashMap<>();
    /** Caches the perWorldTiers compound per player key so it survives save/load cycles. */
    private static final Map<String, CompoundTag> WORLD_TIERS_CACHE = new ConcurrentHashMap<>();

    public static void clear() {
        REGISTRY.clear();
        WORLD_TIERS_CACHE.clear();
    }

    public static void remove(String key) {
        REGISTRY.remove(key);
        WORLD_TIERS_CACHE.remove(key);
    }

    public static Optional<NonNullList<ItemStack>> get(Player player) {
        return get(generateKey(player));
    }

    public static Optional<NonNullList<ItemStack>> get(String key) {
        return Optional.ofNullable(REGISTRY.get(key));
    }

    public static String generateKey(Player player) {
        return player.getStringUUID() + "_" + LegacyVault.MC_VERSION + "_" + (LegacyVault.instance.isHardCore() ? GameType.HARDCORE.getValue() : GameType.NORMAL.getValue());
    }

    public static boolean hasVaultFile(Player player) {
        String key = generateKey(player);
        Path filePath = vaultDirectory().resolve(key);
        return Files.exists(filePath) && !Files.isDirectory(filePath);
    }

    /** Stable world key: level name + overworld seed. */
    private static String generateWorldKey(MinecraftServer server) {
        return server.getWorldData().getLevelName() + "_" + server.overworld().getSeed();
    }

    /*
     * Loads the player's vault inventory AND tier from disk.
     * Tier is applied to the player's capability so it persists cross-world (the
     * vault file is the source of truth; the capability is just a session cache).
     *
     * Tier resolution:
     *  - file present, has VaultTier tag       → use that value
     *  - file present, no VaultTier tag (legacy) → use maxTier
     *  - no file (new player)                  → use startingTier
     *
     * A vault is only registered once its file has been read. If the file exists but cannot be read
     * (damaged, or encrypted with a secret that is missing or different), nothing is registered, so the
     * vault cannot be opened and save() has nothing to write over the file with.
     *
     * Returns false if the file could not be read.
     */
    public static boolean load(Player player) {
        String key = generateKey(player);
        int targetSize = ServerConfig.PERSONAL.maxTier.get() * 9;
        Path filePath = vaultDirectory().resolve(key);

        int resolvedTier = ServerConfig.PERSONAL.startingTier.get();  // default for new player
        // only a file that is known not to exist means a new player; one that cannot be checked is unreadable
        if (Files.notExists(filePath)) {
            REGISTRY.computeIfAbsent(key, k -> NonNullList.withSize(targetSize, ItemStack.EMPTY));
        } else {
            // whatever is in memory no longer counts; it comes back below if the file can be read
            remove(key);
            try {
                CompoundTag compound = readVaultFile(filePath, player.getStringUUID());
                // legacy file may have up to MAX_INVENTORY_SIZE slots; load into a full buffer
                // so ContainerHelper doesn't silently drop items beyond targetSize
                NonNullList<ItemStack> buffer = NonNullList.withSize(Math.max(Config.General.MAX_INVENTORY_SIZE, targetSize), ItemStack.EMPTY);
                loadItems(compound, buffer, player);
                for (int i = targetSize; i < buffer.size(); i++) {
                    if (!buffer.get(i).isEmpty()) {
                        LegacyVault.LOGGER.warn("legacy vault load: item '{}' in slot {} exceeds current maxTier slots ({}); item cannot be recovered",
                                buffer.get(i).getHoverName().getString(), i, targetSize);
                    }
                }
                NonNullList<ItemStack> persistedInventory = NonNullList.withSize(targetSize, ItemStack.EMPTY);
                for (int i = 0; i < targetSize; i++) {
                    persistedInventory.set(i, buffer.get(i));
                }

                // always cache perWorldTiers so they survive a config toggle
                if (compound.contains(PER_WORLD_TIERS_KEY)) {
                    WORLD_TIERS_CACHE.put(key, compound.getCompoundOrEmpty(PER_WORLD_TIERS_KEY).copy());
                }

                if (compound.contains(VAULT_TIER_KEY)) {
                    if (ServerConfig.PERSONAL.resetTierPerWorld.get()) {
                        MinecraftServer server = player.level().getServer();
                        if (server != null) {
                            CompoundTag perWorld = WORLD_TIERS_CACHE.getOrDefault(key, new CompoundTag());
                            String worldKey = generateWorldKey(server);
                            resolvedTier = perWorld.contains(worldKey)
                                    ? perWorld.getIntOr(worldKey, ServerConfig.PERSONAL.startingTier.get())
                                    : ServerConfig.PERSONAL.startingTier.get();
                        }
                    } else {
                        resolvedTier = compound.getIntOr(VAULT_TIER_KEY, resolvedTier);
                    }
                } else {
                    // legacy file (pre-upgrade system) → max tier regardless of per-world setting
                    resolvedTier = ServerConfig.PERSONAL.maxTier.get();
                }
                REGISTRY.put(key, persistedInventory);
            } catch (Exception e) {
                LegacyVault.LOGGER.error("the vault file of player {} could not be read. The vault is locked and the file will not be changed -> {}",
                        player.getScoreboardName(), filePath, e);
                return false;
            }
        }

        // push resolved tier into the player's capability (session cache)
        final int finalTier = resolvedTier;
        ModAttachments.getPlayerVaults(player)
                .ifPresent(cap -> cap.setVaultTier(finalTier));
        return true;
    }

    /**
     * Whether the player's vault can be used. If its file could not be read before, tries again, so a
     * restored file works straight away; if it still cannot be read, tells the player and returns false.
     */
    public static boolean ensureLoaded(Player player) {
        if (get(player).isPresent() || load(player)) {
            return true;
        }
        sendUnreadable(player);
        return false;
    }

    /** Tells the player that their vault is locked, and which file is the problem. */
    public static void sendUnreadable(Player player) {
        player.sendSystemMessage(Component.translatable(LangUtil.chat("vault.unreadable"), displayPath(generateKey(player)))
                .withStyle(ChatFormatting.RED));
    }

    private static Path vaultDirectory() {
        return Paths.get(FMLPaths.CONFIGDIR.get().toString(), LegacyVault.MOD_ID).toAbsolutePath();
    }

    /** Where a file of this mod is, as shown to players: {@code config/legacyvault/<fileName>}. */
    public static String displayPath(String fileName) {
        return "config/" + LegacyVault.MOD_ID + "/" + fileName;
    }

    /*
     *
     */
    public static void save(Player player) {
        // generate key
        String key = generateKey(player);

        // get the NonNullList inventory from registry
        Optional<NonNullList<ItemStack>> optionalInventory = get(key);

        if (optionalInventory.isPresent()) {
            NonNullList<ItemStack> persistedInventory = optionalInventory.get();
            CompoundTag compound = new CompoundTag();
            // copy items list to nbt
            saveItems(compound, persistedInventory, player);
            // record the item format version; 26.1 never reads other versions' files (MC_VERSION is in the key),
            // but this lets a future import/upgrade run the vanilla DataFixers
            NbtUtils.addCurrentDataVersion(compound);

            // tier — pulled from the session capability cache
            int tier = ModAttachments.getPlayerVaults(player)
                    .map(IPlayerVaultsHandler::getVaultTier)
                    .orElse(ServerConfig.PERSONAL.startingTier.get());

            if (ServerConfig.PERSONAL.resetTierPerWorld.get()) {
                MinecraftServer server = player.level().getServer();
                if (server != null) {
                    String worldKey = generateWorldKey(server);
                    CompoundTag perWorld = WORLD_TIERS_CACHE.getOrDefault(key, new CompoundTag());
                    perWorld.putInt(worldKey, tier);
                    WORLD_TIERS_CACHE.put(key, perWorld);
                    compound.put(PER_WORLD_TIERS_KEY, perWorld);
                    // global tier = best across all worlds so toggling off doesn't lose progress
                    int globalTier = perWorld.keySet().stream()
                            .mapToInt(world -> perWorld.getIntOr(world, 0))
                            .max()
                            .orElse(tier);
                    compound.putInt(VAULT_TIER_KEY, globalTier);
                } else {
                    compound.putInt(VAULT_TIER_KEY, tier);
                }
            } else {
                compound.putInt(VAULT_TIER_KEY, tier);
                // preserve any cached perWorldTiers so they survive a config toggle
                CompoundTag cached = WORLD_TIERS_CACHE.get(key);
                if (cached != null && !cached.isEmpty()) {
                    compound.put(PER_WORLD_TIERS_KEY, cached);
                }
            }

            // write to a temp file first, then atomically rename to prevent corruption on crash
            Path dbDir = vaultDirectory();
            Path dbPath = dbDir.resolve(key);
            Path tempPath = dbDir.resolve(key + ".tmp");
            Path lockPath = dbDir.resolve(key + ".lock");
            try {
                Files.createDirectories(dbDir);
                try (FileChannel lockChannel = FileChannel.open(lockPath,
                             StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                     FileLock ignored = lockChannel.lock()) {
                    writeVaultFile(compound, tempPath, player.getStringUUID());
                    try {
                        Files.move(tempPath, dbPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException e) {
                        Files.move(tempPath, dbPath, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } catch (Exception e) {
                LegacyVault.LOGGER.error("an error occurred attempting to save vault inventory to persistence -> {}", key, e);
            }
        }
    }

    /**
     * Items that can't be read, such as those of a removed mod, are left out and logged.
     */
    private static void loadItems(CompoundTag compound, NonNullList<ItemStack> inventory, Player player) {
        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(PROBLEM_LOGGER)) {
            ContainerHelper.loadAllItems(TagValueInput.create(problems, player.registryAccess(), compound), inventory);
        }
    }

    private static void saveItems(CompoundTag compound, NonNullList<ItemStack> inventory, Player player) {
        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(PROBLEM_LOGGER)) {
            TagValueOutput output = TagValueOutput.createWithContext(problems, player.registryAccess());
            ContainerHelper.saveAllItems(output, inventory);
            compound.merge(output.buildResult());
        }
    }

    /**
     * Reads a vault file, transparently handling both legacy GZipped NBT
     * (first byte 0x1F) and encrypted blobs (first byte = {@link VaultCrypto#VERSION_BYTE}).
     * The config encryptVaultData flag only controls writes -- reads always honor
     * whatever format is on disk so toggling the option is non-destructive.
     */
    private static CompoundTag readVaultFile(Path filePath, String playerUUID) throws Exception {
        byte[] fileBytes = Files.readAllBytes(filePath);
        if (fileBytes.length == 0) {
            return new CompoundTag();
        }
        if (fileBytes[0] == VaultCrypto.VERSION_BYTE) {
            byte[] secret = MasterSecretManager.getSecretIfExists();
            if (secret == null) {
                throw new IOException("vault file is encrypted but master secret is missing at config/" + LegacyVault.MOD_ID + "/" + MasterSecretManager.SECRET_FILENAME + " -- restore the secret file or the vault cannot be read");
            }
            SecretKey key = VaultCrypto.deriveKey(secret, playerUUID);
            byte[] gzippedNbt;
            try {
                gzippedNbt = VaultCrypto.decrypt(fileBytes, key);
            } catch (GeneralSecurityException e) {
                throw new IOException("vault file could not be decrypted: it is damaged, or it was encrypted with another master secret than "
                        + displayPath(MasterSecretManager.SECRET_FILENAME) + " -- after replacing the secret file, restart the game or server", e);
            }
            try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(gzippedNbt))) {
                return NbtIo.readCompressed(dis, NbtAccounter.unlimitedHeap());
            }
        }
        // legacy plaintext (GZipped NBT)
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(fileBytes))) {
            return NbtIo.readCompressed(dis, NbtAccounter.unlimitedHeap());
        }
    }

    /**
     * Writes a vault file. If encryptVaultData is enabled, gzips the NBT, encrypts the
     * compressed bytes with AES-256-GCM, and writes the encrypted blob. Otherwise writes
     * gzipped NBT directly (legacy format).
     *
     * <p>If the master secret is missing or damaged, the vault is written unencrypted: failing the save
     * would lose the player's items, and a new secret would get in the way of restoring the old one.
     */
    private static void writeVaultFile(CompoundTag compound, Path tempPath, String playerUUID) throws Exception {
        byte[] secret = null;
        if (ServerConfig.GENERAL.encryptVaultData.get()) {
            try {
                secret = MasterSecretManager.getOrCreateSecret();
            } catch (IOException e) {
                LegacyVault.LOGGER.error("vault encryption is on but there is no usable master secret; saving this vault unencrypted -> {}", tempPath.getFileName(), e);
            }
        }
        if (secret != null) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                NbtIo.writeCompressed(compound, dos);
            }
            SecretKey key = VaultCrypto.deriveKey(secret, playerUUID);
            byte[] blob = VaultCrypto.encrypt(baos.toByteArray(), key);
            Files.write(tempPath, blob);
        } else {
            try (DataOutputStream dos = new DataOutputStream(new FileOutputStream(tempPath.toFile()))) {
                NbtIo.writeCompressed(compound, dos);
            }
        }
    }
}
