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
package mod.gottsch.neo.legacyvault.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import mod.gottsch.neo.gottschcore.spatial.DimensionCoords;
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.block.ILegacyVaultBlock;
import mod.gottsch.neo.legacyvault.core.block.ModBlocks;
import mod.gottsch.neo.legacyvault.core.block.entity.AbstractVaultBlockEntity;
import mod.gottsch.neo.legacyvault.core.capability.IPlayerVaultsHandler;
import mod.gottsch.neo.legacyvault.core.capability.ModAttachments;
import mod.gottsch.neo.legacyvault.core.capability.PlayerVaultsHandler;
import mod.gottsch.neo.legacyvault.core.config.Config.ServerConfig;
import mod.gottsch.neo.legacyvault.core.inventory.CommunityVaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.inventory.PersonalVaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.inventory.VaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.inventory.VaultSlot;
import mod.gottsch.neo.legacyvault.core.item.ModItems;
import mod.gottsch.neo.legacyvault.core.network.VaultCountMessageToClient;
import mod.gottsch.neo.legacyvault.core.persistence.VaultPersistenceManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Vaults in a real server: placing, opening, storing, saving and breaking them. Run with
 * {@code ./gradlew runGameTestServer}.
 *
 * <p>Each test logs in its own new player, so each has its own vault file, which is deleted afterwards.
 *
 * @author Mark Gottschling on 12/12/2026
 */
@EventBusSubscriber(modid = LegacyVault.MOD_ID)
public final class VaultGameTests {

    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final int VAULT = 36; // the menu holds the player's 36 slots first
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();

    static {
        TESTS.put("items_survive_a_reload", h -> withPlayer(h, player -> reload(h, player)));
        TESTS.put("items_survive_a_reload_encrypted", h -> {
            boolean before = ServerConfig.GENERAL.encryptVaultData.get();
            ServerConfig.GENERAL.encryptVaultData.set(true);
            try {
                withPlayer(h, player -> {
                    reload(h, player);
                    try {
                        check(h, Files.readAllBytes(vaultFile(player))[0] == 1, "the vault file should be encrypted");
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                });
            } finally {
                ServerConfig.GENERAL.encryptVaultData.set(before);
            }
        });
        TESTS.put("records_survive_a_reload", h -> withPlayer(h, player -> records(h, player)));
        TESTS.put("records_from_1_21_1", h -> withPlayer(h, player -> oldRecords(h, player)));
        TESTS.put("place_and_remove_rustic", h -> withPlayer(h, player -> placeAndRemove(h, player, ModItems.RUSTIC_VAULT.toStack())));
        TESTS.put("place_and_remove_classic", h -> withPlayer(h, player -> placeAndRemove(h, player, ModItems.CLASSIC_VAULT.toStack())));
        TESTS.put("vault_limit", h -> withPlayer(h, player -> limit(h, player)));
        TESTS.put("menu_stores_items", h -> withPlayer(h, player -> menu(h, player, false)));
        TESTS.put("community_menu_stores_items", h -> withPlayer(h, player -> menu(h, player, true)));
        TESTS.put("only_the_owner_opens_it", h -> withPlayer(h, owner -> withPlayer(h, other -> {
            place(h, owner, ModItems.RUSTIC_VAULT.toStack());
            h.useBlock(POS, other);
            check(h, !(other.containerMenu instanceof VaultContainerMenu), "another player opened the vault");
            h.useBlock(POS, owner);
            check(h, owner.containerMenu instanceof VaultContainerMenu, "the owner could not open the vault");
        })));
        TESTS.put("upgrade", h -> withPlayer(h, player -> upgrade(h, player)));
        TESTS.put("locked_slots", h -> withPlayer(h, player -> locked(h, player)));
        TESTS.put("max_slot_stack_size", h -> {
            int before = ServerConfig.GENERAL.maxSlotStackSize.get();
            ServerConfig.GENERAL.maxSlotStackSize.set(16);
            try {
                withPlayer(h, player -> stackSize(h, player));
            } finally {
                ServerConfig.GENERAL.maxSlotStackSize.set(before);
            }
        });
        TESTS.put("sort", h -> withPlayer(h, player -> sort(h, player)));
        TESTS.put("containers_are_refused", VaultGameTests::refused);
        TESTS.put("only_the_normal_recipes_load", VaultGameTests::recipes);
        TESTS.put("upgrades_in_loot", VaultGameTests::loot);
        TESTS.put("vaults_drop_themselves", VaultGameTests::drops);
    }

    private VaultGameTests() {}

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> TESTS.forEach((name, test) -> registry.register(id(name), helper -> {
            test.accept(helper);
            helper.succeed();
        })));
    }

    @SubscribeEvent
    public static void onRegisterTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(id("default"));
        TESTS.keySet().forEach(name -> event.registerTest(id(name), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, id(name)),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 5, true, Rotation.NONE, false, 1, 1, true, 4))));
    }

    // -------------------------------------------------------------------------
    // Tests
    // -------------------------------------------------------------------------

    private static void reload(GameTestHelper h, ServerPlayer player) {
        ItemStack sword = sword(h);
        NonNullList<ItemStack> items = vault(player);
        items.set(0, sword.copy());
        items.set(4, new ItemStack(Items.DIAMOND, 64));
        items.set(89, new ItemStack(Items.DIRT, 3));
        ModAttachments.getPlayerVaults(player).orElseThrow().setVaultTier(7);

        logOutAndIn(player);

        NonNullList<ItemStack> loaded = vault(player);
        check(h, loaded != items, "the vault was not read back from its file");
        same(h, sword, loaded.get(0));
        same(h, new ItemStack(Items.DIAMOND, 64), loaded.get(4));
        same(h, new ItemStack(Items.DIRT, 3), loaded.get(89));
        check(h, loaded.stream().filter(s -> !s.isEmpty()).count() == 3, "extra items appeared");
        h.assertValueEqual(records(player).getVaultTier(), 7, "vault tier");
        check(h, vaultFile(player).getFileName().toString().contains("_26.1_"), "vaults are kept apart per Minecraft version");
    }

    private static void records(GameTestHelper h, ServerPlayer player) {
        PlayerVaultsHandler records = new PlayerVaultsHandler();
        records.setCount(2);
        records.setVaultTier(4);
        records.getLocations().add(DimensionCoords.of(h.getLevel().dimension(), new BlockPos(1, -60, 3)));
        records.getLocations().add(DimensionCoords.of(h.getLevel().dimension(), new BlockPos(-5, 70, 9)));
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        records.serialize(output);
        PlayerVaultsHandler loaded = read(player, output.buildResult());
        h.assertValueEqual(loaded.getCount(), 2, "count");
        h.assertValueEqual(loaded.getVaultTier(), 4, "tier");
        h.assertValueEqual(loaded.getLocations(), records.getLocations(), "locations");
    }

    /** The layout 1.21.1 saved with the player. */
    private static void oldRecords(GameTestHelper h, ServerPlayer player) {
        CompoundTag location = new CompoundTag();
        location.putInt("x", 10);
        location.putInt("y", 64);
        location.putInt("z", -20);
        location.putString("dimension", "minecraft:the_nether");
        ListTag locations = new ListTag();
        locations.add(location);
        CompoundTag tag = new CompoundTag();
        tag.putInt("count", 1);
        tag.putInt("vaultTier", 3);
        tag.put("locations", locations);
        PlayerVaultsHandler loaded = read(player, tag);
        h.assertValueEqual(loaded.getCount(), 1, "count");
        h.assertValueEqual(loaded.getVaultTier(), 3, "tier");
        h.assertValueEqual(loaded.getLocations().getFirst().toShortString(), "minecraft:the_nether 10 64 -20", "location");
    }

    private static void placeAndRemove(GameTestHelper h, ServerPlayer player, ItemStack item) {
        place(h, player, item);
        h.assertValueEqual(records(player).getCount(), 1, "count after placing");
        h.assertValueEqual(records(player).getLocations(), List.of(DimensionCoords.of(h.getLevel().dimension(), h.absolutePos(POS))), "locations after placing");

        AbstractVaultBlockEntity vault = h.getBlockEntity(POS, AbstractVaultBlockEntity.class);
        h.assertValueEqual(vault.getOwnerUuid(), player.getStringUUID(), "owner");
        AbstractVaultBlockEntity copy = (AbstractVaultBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                vault.getBlockPos(), vault.getBlockState(), vault.saveWithFullMetadata(player.registryAccess()), player.registryAccess());
        h.assertValueEqual(copy.getOwnerUuid(), player.getStringUUID(), "saved owner");
        h.assertValueEqual(copy.getFacing(), vault.getBlockState().getValue(ILegacyVaultBlock.FACING), "saved facing");

        // turning the block keeps the vault
        h.getLevel().setBlockAndUpdate(h.absolutePos(POS), vault.getBlockState().setValue(ILegacyVaultBlock.FACING, Direction.WEST));
        h.assertValueEqual(records(player).getCount(), 1, "count after turning");

        // replaced by another block, as a command would
        h.setBlock(POS, Blocks.STONE);
        h.assertValueEqual(records(player).getCount(), 0, "count after removing");
        check(h, records(player).getLocations().isEmpty(), "the location is still recorded");
    }

    private static void limit(GameTestHelper h, ServerPlayer player) {
        records(player).setCount(ServerConfig.PERSONAL.vaultsPerPlayer.get());
        useItem(h, player, ModItems.RUSTIC_VAULT.toStack());
        h.assertBlockPresent(Blocks.AIR, POS);
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "vault items left");
    }

    private static void menu(GameTestHelper h, ServerPlayer player, boolean community) {
        if (community) {
            h.setBlock(POS, ModBlocks.COMMUNITY_VAULT.get());
        } else {
            place(h, player, ModItems.RUSTIC_VAULT.toStack());
        }
        player.getInventory().clearContent();
        ItemStack sword = sword(h);
        player.getInventory().setItem(0, sword.copy());
        player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 64));
        player.getInventory().setItem(2, new ItemStack(Items.SHULKER_BOX));

        h.useBlock(POS, player);
        check(h, community ? player.containerMenu instanceof CommunityVaultContainerMenu : player.containerMenu instanceof PersonalVaultContainerMenu, "the vault did not open");
        check(h, player.containerMenu.stillValid(player), "the vault closes straight away");
        for (int slot = 0; slot < 3; slot++) {
            player.containerMenu.quickMoveStack(player, slot);
        }
        check(h, player.getInventory().getItem(0).isEmpty() && player.getInventory().getItem(1).isEmpty(), "items did not move into the vault");
        check(h, player.getInventory().getItem(2).is(Items.SHULKER_BOX), "a shulker box went into the vault");
        player.closeContainer();
        same(h, sword, vault(player).get(0));
        same(h, new ItemStack(Items.DIAMOND, 64), vault(player).get(1));

        // and back out again, after a new login
        logOutAndIn(player);
        h.useBlock(POS, player);
        player.containerMenu.quickMoveStack(player, VAULT);
        player.containerMenu.quickMoveStack(player, VAULT + 1);
        player.closeContainer();
        same(h, sword, player.getInventory().getItem(0));
        same(h, new ItemStack(Items.DIAMOND, 64), player.getInventory().getItem(1));
        check(h, vault(player).stream().allMatch(ItemStack::isEmpty), "taken items are still in the vault");
    }

    private static void upgrade(GameTestHelper h, ServerPlayer player) {
        place(h, player, ModItems.RUSTIC_VAULT.toStack());
        int tier = records(player).getVaultTier();
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.VAULT_UPGRADE.toStack(2));
        h.useBlock(POS, player);
        h.assertValueEqual(records(player).getVaultTier(), tier + 1, "tier");
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "upgrades left");
        check(h, !(player.containerMenu instanceof VaultContainerMenu), "upgrading also opened the vault");
    }

    private static void locked(GameTestHelper h, ServerPlayer player) {
        place(h, player, ModItems.RUSTIC_VAULT.toStack());
        player.getInventory().clearContent();
        for (int slot = 0; slot < 10; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIAMOND_PICKAXE));
        }
        h.useBlock(POS, player);
        for (int slot = 0; slot < 10; slot++) {
            player.containerMenu.quickMoveStack(player, slot);
        }
        player.closeContainer();
        h.assertValueEqual(vault(player).stream().filter(s -> !s.isEmpty()).count(), 9L, "items in a tier 1 vault");
        check(h, player.getInventory().getItem(9).is(Items.DIAMOND_PICKAXE), "the tenth item should stay behind");
    }

    private static void stackSize(GameTestHelper h, ServerPlayer player) {
        place(h, player, ModItems.RUSTIC_VAULT.toStack());
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 40));
        h.useBlock(POS, player);
        player.containerMenu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        player.closeContainer();
        same(h, new ItemStack(Items.DIAMOND, 16), vault(player).get(0));
        same(h, new ItemStack(Items.DIAMOND, 16), vault(player).get(1));
        same(h, new ItemStack(Items.DIAMOND, 8), vault(player).get(2));
    }

    private static void sort(GameTestHelper h, ServerPlayer player) {
        place(h, player, ModItems.RUSTIC_VAULT.toStack());
        vault(player).set(2, new ItemStack(Items.STONE, 5));
        vault(player).set(5, new ItemStack(Items.APPLE, 2));
        h.useBlock(POS, player);
        ((PersonalVaultContainerMenu) player.containerMenu).sortInventory(player);
        player.closeContainer();
        same(h, new ItemStack(Items.APPLE, 2), vault(player).get(0));
        same(h, new ItemStack(Items.STONE, 5), vault(player).get(1));
        check(h, vault(player).get(2).isEmpty() && vault(player).get(5).isEmpty(), "the old slots were not emptied");
    }

    private static void refused(GameTestHelper h) {
        check(h, VaultSlot.isAllowed(new ItemStack(Items.DIAMOND)), "diamonds should be allowed");
        check(h, VaultSlot.isAllowed(new ItemStack(Items.BUNDLE)), "an empty bundle should be allowed");
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DIAMOND)))));
        ItemStack barrel = new ItemStack(Items.BARREL);
        barrel.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        for (ItemStack stack : List.of(bundle, barrel, new ItemStack(Items.SHULKER_BOX), new ItemStack(Items.RED_SHULKER_BOX), ModItems.RUSTIC_VAULT.toStack(), ModItems.COMMUNITY_VAULT.toStack())) {
            check(h, !VaultSlot.isAllowed(stack), stack + " should be refused");
        }
    }

    private static void recipes(GameTestHelper h) {
        for (String vault : List.of("rustic_vault", "classic_vault")) {
            check(h, hasRecipe(h, vault), vault + " has no recipe");
            check(h, !hasRecipe(h, vault + "_easy"), vault + "_easy should be off");
            check(h, !hasRecipe(h, vault + "_hard"), vault + "_hard should be off");
        }
        check(h, hasRecipe(h, "vault_contract"), "the contract has no recipe");
    }

    private static void loot(GameTestHelper h) {
        double before = ServerConfig.GENERAL.vaultUpgradeLootChance.get();
        ServerConfig.GENERAL.vaultUpgradeLootChance.set(1.0);
        try {
            LootParams params = new LootParams.Builder(h.getLevel())
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(POS))).create(LootContextParamSets.CHEST);
            check(h, h.getLevel().getServer().reloadableRegistries().getLootTable(BuiltInLootTables.SIMPLE_DUNGEON).getRandomItems(params).stream()
                    .anyMatch(s -> s.is(ModItems.VAULT_UPGRADE.get())), "no vault upgrade in dungeon loot");
            check(h, h.getLevel().getServer().reloadableRegistries().getLootTable(BuiltInLootTables.VILLAGE_PLAINS_HOUSE).getRandomItems(params).stream()
                    .noneMatch(s -> s.is(ModItems.VAULT_UPGRADE.get())), "a vault upgrade in village loot");
        } finally {
            ServerConfig.GENERAL.vaultUpgradeLootChance.set(before);
        }
    }

    private static void drops(GameTestHelper h) {
        for (Block vault : List.of(ModBlocks.RUSTIC_VAULT.get(), ModBlocks.CLASSIC_VAULT.get())) {
            List<ItemStack> drops = Block.getDrops(vault.defaultBlockState(), h.getLevel(), h.absolutePos(POS), null);
            check(h, drops.size() == 1 && drops.getFirst().is(vault.asItem()), vault + " dropped " + drops);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------


    private static void withPlayer(GameTestHelper h, Consumer<ServerPlayer> test) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "vault-tester"), false);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // what a real client would have said it can receive
        ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY)
                .addAll(List.of(VaultCountMessageToClient.TYPE.id(), AdvancedOpenScreenPayload.TYPE.id()));
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(Vec3.atCenterOf(h.absolutePos(POS.south(2))));
        try {
            test.accept(player);
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
            VaultPersistenceManager.remove(VaultPersistenceManager.generateKey(player));
            try {
                Files.deleteIfExists(vaultFile(player));
                Files.deleteIfExists(vaultFile(player).resolveSibling(vaultFile(player).getFileName() + ".lock"));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    /** Saves the vault, forgets it, and reads it back, as leaving and joining again does. */
    private static void logOutAndIn(ServerPlayer player) {
        VaultPersistenceManager.save(player);
        VaultPersistenceManager.remove(VaultPersistenceManager.generateKey(player));
        records(player).setVaultTier(0);
        VaultPersistenceManager.load(player);
    }

    private static void place(GameTestHelper h, ServerPlayer player, ItemStack item) {
        useItem(h, player, item);
        h.assertBlockPresent(Block.byItem(item.getItem()), POS);
        check(h, player.getMainHandItem().isEmpty(), "the placed vault is still in the player's hand");
    }

    private static void useItem(GameTestHelper h, ServerPlayer player, ItemStack item) {
        h.setBlock(POS.below(), Blocks.STONE);
        // the test area is walled in, and a vault only opens with its front clear
        h.setBlock(POS.north(), Blocks.AIR);
        player.setItemInHand(InteractionHand.MAIN_HAND, item.copy());
        BlockPos below = h.absolutePos(POS.below());
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false)));
    }

    private static ItemStack sword(GameTestHelper h) {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(17);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Heirloom"));
        sword.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
        return sword;
    }

    private static PlayerVaultsHandler read(Player player, CompoundTag tag) {
        PlayerVaultsHandler records = new PlayerVaultsHandler();
        records.deserialize(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), tag));
        return records;
    }

    private static boolean hasRecipe(GameTestHelper h, String name) {
        return h.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, id(name))).isPresent();
    }

    private static NonNullList<ItemStack> vault(Player player) {
        return VaultPersistenceManager.get(player).orElseThrow();
    }

    private static IPlayerVaultsHandler records(Player player) {
        return ModAttachments.getPlayerVaults(player).orElseThrow();
    }

    private static Path vaultFile(Player player) {
        return FMLPaths.CONFIGDIR.get().resolve(LegacyVault.MOD_ID).resolve(VaultPersistenceManager.generateKey(player));
    }

    private static void same(GameTestHelper h, ItemStack expected, ItemStack actual) {
        check(h, ItemStack.matches(expected, actual), "expected " + expected + " but found " + actual);
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        h.assertTrue(condition, Component.literal(message));
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, name);
    }
}
