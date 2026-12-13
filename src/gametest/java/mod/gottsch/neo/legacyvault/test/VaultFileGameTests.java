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
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import mod.gottsch.neo.legacyvault.core.capability.ModAttachments;
import mod.gottsch.neo.legacyvault.core.config.Config.ServerConfig;
import mod.gottsch.neo.legacyvault.core.crypto.MasterSecretManager;
import mod.gottsch.neo.legacyvault.core.inventory.VaultContainerMenu;
import mod.gottsch.neo.legacyvault.core.item.ModItems;
import mod.gottsch.neo.legacyvault.core.network.VaultCountMessageToClient;
import mod.gottsch.neo.legacyvault.core.persistence.VaultPersistenceManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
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
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Vault files in a real server: saving, loading, and above all never overwriting a file that could not
 * be read. Run with {@code ./gradlew runGameTestServer}.
 *
 * <p>Each test logs in its own new players and deletes their vault files afterwards.
 *
 * @author Mark Gottschling on 12/12/2026
 */
@EventBusSubscriber(modid = LegacyVault.MOD_ID)
public final class VaultFileGameTests {

    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();
    private static int players;

    static {
        TESTS.put("plain_vault_survives_relog", VaultFileGameTests::plainVaultSurvivesRelog);
        TESTS.put("encrypted_vault_survives_relog", VaultFileGameTests::encryptedVaultSurvivesRelog);
        TESTS.put("menu_saves_on_close", VaultFileGameTests::menuSavesOnClose);
        TESTS.put("damaged_file_survives_relog", VaultFileGameTests::damagedFileSurvivesRelog);
        TESTS.put("damaged_encrypted_file_survives_relog", VaultFileGameTests::damagedEncryptedFileSurvivesRelog);
        TESTS.put("damaged_vault_stays_shut", VaultFileGameTests::damagedVaultStaysShut);
        TESTS.put("missing_secret", VaultFileGameTests::missingSecret);
        TESTS.put("different_secret", VaultFileGameTests::differentSecret);
        TESTS.put("secret_deleted_while_running", VaultFileGameTests::secretDeletedWhileRunning);
        TESTS.put("damaged_secret_still_saves", VaultFileGameTests::damagedSecretStillSaves);
        TESTS.put("commands_leave_a_damaged_file_alone", VaultFileGameTests::commandsLeaveADamagedFileAlone);
        TESTS.put("commands_on_healthy_vaults", VaultFileGameTests::commandsOnHealthyVaults);
        TESTS.put("reload_while_open_loses_nothing", VaultFileGameTests::reloadWhileOpenLosesNothing);
    }

    private VaultFileGameTests() {}

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> TESTS.forEach((name, test) -> registry.register(id(name), test)));
    }

    @SubscribeEvent
    public static void onRegisterTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(id("vault_files"));
        TESTS.keySet().forEach(name -> event.registerTest(id(name), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, id(name)),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 5, true, Rotation.NONE, false, 1, 1, true, 4))));
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(LegacyVault.MOD_ID, name);
    }

    private static void plainVaultSurvivesRelog(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.relog(a);
            t.holds(a, Items.DIAMOND, 64);
            t.check(Files.readAllBytes(a.file())[0] == 0x1F, "the file should not be encrypted");
        });
    }

    private static void encryptedVaultSurvivesRelog(GameTestHelper h) {
        run(h, true, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.relog(a);
            t.holds(a, Items.DIAMOND, 64);
            t.check(Files.readAllBytes(a.file())[0] == 1, "the file should be encrypted");
        });
    }

    private static void menuSavesOnClose(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            t.placeVault(a);
            a.player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 12));
            h.useBlock(POS, a.player);
            a.player.containerMenu.quickMoveStack(a.player, 0);
            a.player.closeContainer();
            t.forget(a);
            VaultPersistenceManager.load(a.player);
            t.holds(a, Items.EMERALD, 12);
        });
    }

    private static void damagedFileSurvivesRelog(GameTestHelper h) {
        run(h, false, t -> damagedRelog(t));
    }

    private static void damagedEncryptedFileSurvivesRelog(GameTestHelper h) {
        run(h, true, t -> damagedRelog(t));
    }

    private static void damagedRelog(Run t) throws Exception {
        Tester a = t.join();
        t.put(a, Items.DIAMOND, 64);
        t.leave(a);
        byte[] good = Files.readAllBytes(a.file());
        byte[] bad = t.damage(a);
        t.enter(a);
        t.leave(a);
        t.unchanged(a, bad);
        // putting the good file back is all it takes
        t.enter(a);
        Files.write(a.file(), good);
        t.command("legacyvault reload " + a.name());
        t.holds(a, Items.DIAMOND, 64);
        t.relog(a);
        t.holds(a, Items.DIAMOND, 64);
    }

    private static void damagedVaultStaysShut(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            t.placeVault(a);
            t.put(a, Items.DIAMOND, 64);
            t.leave(a);
            byte[] good = Files.readAllBytes(a.file());
            byte[] bad = t.damage(a);
            t.enter(a);

            // using the vault neither opens it nor takes the player's items
            a.player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 12));
            h.useBlock(POS, a.player);
            if (a.player.containerMenu instanceof VaultContainerMenu) {
                a.player.containerMenu.quickMoveStack(a.player, 0);
                a.player.closeContainer();
            }
            t.unchanged(a, bad);
            t.check(a.player.getInventory().getItem(0).is(Items.EMERALD), "the player's item is gone");

            // an upgrade is not used up
            a.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.VAULT_UPGRADE.get(), 2));
            h.useBlock(POS, a.player);
            t.unchanged(a, bad);
            t.check(a.player.getMainHandItem().getCount() == 2, "a vault upgrade was used up");
            a.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // the vault opens again as soon as the file is readable
            Files.write(a.file(), good);
            h.useBlock(POS, a.player);
            t.check(a.player.containerMenu instanceof VaultContainerMenu, "the repaired vault did not open");
            a.player.closeContainer();
            t.holds(a, Items.DIAMOND, 64);
        });
    }

    private static void missingSecret(GameTestHelper h) {
        run(h, true, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.leave(a);
            byte[] vault = Files.readAllBytes(a.file());
            byte[] secret = Files.readAllBytes(t.secret());
            Files.delete(t.secret());
            t.restart();

            t.enter(a);
            t.leave(a);
            t.unchanged(a, vault);

            // somebody else's save must not create a new secret in place of the missing one, or lose items
            Tester b = t.join();
            t.put(b, Items.EMERALD, 12);
            t.relog(b);
            t.holds(b, Items.EMERALD, 12);
            t.check(!Files.exists(t.secret()), "a new secret was created while an encrypted vault exists");

            // with the secret back, both vaults load
            Files.write(t.secret(), secret);
            t.restart();
            t.enter(a);
            t.holds(a, Items.DIAMOND, 64);
            t.relog(b);
            t.holds(b, Items.EMERALD, 12);
        });
    }

    private static void differentSecret(GameTestHelper h) {
        run(h, true, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.leave(a);
            byte[] vault = Files.readAllBytes(a.file());
            byte[] secret = Files.readAllBytes(t.secret());
            byte[] other = secret.clone();
            other[0]++;
            Files.write(t.secret(), other);
            t.restart();
            t.enter(a);
            t.leave(a);
            t.unchanged(a, vault);

            Files.write(t.secret(), secret);
            t.restart();
            t.enter(a);
            t.holds(a, Items.DIAMOND, 64);
        });
    }

    private static void secretDeletedWhileRunning(GameTestHelper h) {
        run(h, true, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.relog(a);
            byte[] secret = Files.readAllBytes(t.secret());
            Files.delete(t.secret());
            t.relog(a);
            t.check(Files.exists(t.secret()) && Arrays.equals(secret, Files.readAllBytes(t.secret())), "the secret in use was not written back");
        });
    }

    private static void damagedSecretStillSaves(GameTestHelper h) {
        run(h, true, t -> {
            Files.write(t.secret(), new byte[5]);
            t.restart();
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.relog(a);
            t.holds(a, Items.DIAMOND, 64);
            t.check(Files.size(t.secret()) == 5, "the damaged secret was overwritten");
        });
    }

    private static void commandsLeaveADamagedFileAlone(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.leave(a);
            byte[] bad = t.damage(a);
            t.enter(a);
            Tester b = t.join();
            t.put(b, Items.EMERALD, 12);

            t.command("legacyvault reload " + a.name());
            VaultPersistenceManager.save(a.player);
            t.unchanged(a, bad);
            t.command("legacyvault clear " + a.name() + " confirm");
            t.unchanged(a, bad);
            t.command("legacyvault transfer " + b.name() + " " + a.name());
            t.unchanged(a, bad);
            t.holds(b, Items.EMERALD, 12);
            t.command("legacyvault transfer " + a.name() + " " + b.name());
            t.unchanged(a, bad);
            t.holds(b, Items.EMERALD, 12);
            t.command("legacyvault inspect " + a.name());

            // moving the file away starts a new vault
            Files.delete(a.file());
            t.command("legacyvault reload " + a.name());
            t.command("legacyvault transfer " + b.name() + " " + a.name());
            t.holds(a, Items.EMERALD, 12);
        });
    }

    private static void commandsOnHealthyVaults(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            Tester b = t.join();
            t.put(a, Items.DIAMOND, 64);
            t.command("legacyvault transfer " + a.name() + " " + b.name());
            t.relog(a);
            t.relog(b);
            t.check(t.vault(a).stream().allMatch(ItemStack::isEmpty), "the source vault was not emptied");
            t.holds(b, Items.DIAMOND, 64);

            // an unsaved change is dropped by a reload
            t.put(b, Items.DIRT, 1);
            t.command("legacyvault reload " + b.name());
            t.holds(b, Items.DIAMOND, 64);

            t.command("legacyvault clear " + b.name() + " confirm");
            t.relog(b);
            t.check(t.vault(b).stream().allMatch(ItemStack::isEmpty), "the vault was not cleared");
        });
    }

    private static void reloadWhileOpenLosesNothing(GameTestHelper h) {
        run(h, false, t -> {
            Tester a = t.join();
            t.placeVault(a);
            VaultPersistenceManager.save(a.player);
            t.damage(a);
            a.player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 12));
            h.useBlock(POS, a.player);
            a.player.containerMenu.quickMoveStack(a.player, 0);
            t.command("legacyvault reload " + a.name());
            a.player.closeContainer();
            t.holds(a, Items.EMERALD, 12);
        });
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    @FunctionalInterface
    private interface Body {
        void accept(Run run) throws Exception;
    }

    private static void run(GameTestHelper h, boolean encrypt, Body body) {
        boolean before = ServerConfig.GENERAL.encryptVaultData.get();
        ServerConfig.GENERAL.encryptVaultData.set(encrypt);
        Run run = new Run(h);
        try {
            run.restart();
            Files.deleteIfExists(run.secret());
            body.accept(run);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            run.cleanUp();
            ServerConfig.GENERAL.encryptVaultData.set(before);
        }
        h.succeed();
    }

    private static final class Tester {
        private final GameProfile profile = new GameProfile(UUID.randomUUID(), "tester" + players++);
        private ServerPlayer player;
        private String key;
        private boolean online;

        private String name() {
            return profile.name();
        }

        private Path file() {
            return dir().resolve(key);
        }
    }

    private static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve(LegacyVault.MOD_ID);
    }

    private static final class Run {
        private final GameTestHelper h;
        private final List<Tester> testers = new java.util.ArrayList<>();

        private Run(GameTestHelper h) {
            this.h = h;
        }

        private MinecraftServer server() {
            return h.getLevel().getServer();
        }

        private Path secret() throws IOException {
            return Files.createDirectories(dir()).resolve(MasterSecretManager.SECRET_FILENAME);
        }

        private Tester join() {
            Tester t = new Tester();
            testers.add(t);
            enter(t);
            return t;
        }

        /** A real login, with its login event. */
        private void enter(Tester t) {
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(t.profile, false);
            t.player = new ServerPlayer(server(), h.getLevel(), t.profile, cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            // what a real client would have said it can receive
            ChannelAttributes.getOrCreateCommonChannels(connection, ConnectionProtocol.PLAY)
                    .addAll(List.of(VaultCountMessageToClient.TYPE.id(), AdvancedOpenScreenPayload.TYPE.id()));
            server().getPlayerList().placeNewPlayer(connection, t.player, cookie);
            t.online = true;
            t.key = VaultPersistenceManager.generateKey(t.player);
            t.player.setGameMode(GameType.SURVIVAL);
            t.player.snapTo(Vec3.atCenterOf(h.absolutePos(POS.south(1))));
        }

        /** A real logout, with its logout event; then forgets the vault, as a stopped server does. */
        private void leave(Tester t) {
            server().getPlayerList().remove(t.player);
            t.online = false;
            forget(t);
        }

        private void relog(Tester t) {
            leave(t);
            enter(t);
        }

        private void forget(Tester t) {
            VaultPersistenceManager.remove(t.key);
        }

        /** The secret is kept in memory until the server stops. */
        private void restart() throws ReflectiveOperationException {
            Field cached = MasterSecretManager.class.getDeclaredField("cachedSecret");
            cached.setAccessible(true);
            cached.set(null, null);
        }

        private byte[] damage(Tester t) throws IOException {
            byte[] bytes = Files.readAllBytes(t.file());
            byte[] bad = Arrays.copyOf(bytes, bytes.length / 2);
            Files.write(t.file(), bad);
            return bad;
        }

        private void unchanged(Tester t, byte[] expected) throws IOException {
            check(Files.exists(t.file()), "the vault file is gone");
            byte[] actual = Files.readAllBytes(t.file());
            check(Arrays.equals(expected, actual), "the unreadable vault file was overwritten: "
                    + expected.length + " bytes became " + actual.length);
        }

        private NonNullList<ItemStack> vault(Tester t) {
            return VaultPersistenceManager.get(t.player).orElseThrow(() -> new IllegalStateException("no vault loaded"));
        }

        private void put(Tester t, Item item, int count) {
            vault(t).set(3, new ItemStack(item, count));
        }

        private void holds(Tester t, Item item, int count) {
            Predicate<ItemStack> match = s -> s.is(item) && s.getCount() == count;
            List<ItemStack> found = vault(t).stream().filter(s -> !s.isEmpty()).toList();
            check(found.size() == 1 && match.test(found.get(0)), "expected " + count + " " + item + " in the vault but found " + found);
        }

        private void command(String command) {
            server().getCommands().performPrefixedCommand(server().createCommandSourceStack(), command);
        }

        private void placeVault(Tester t) {
            h.setBlock(POS.below(), Blocks.STONE);
            h.setBlock(POS.north(), Blocks.AIR);
            h.setBlock(POS.south(), Blocks.AIR);
            t.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.RUSTIC_VAULT.get()));
            BlockPos below = h.absolutePos(POS.below());
            t.player.getMainHandItem().useOn(new UseOnContext(t.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false)));
            check(ModAttachments.getPlayerVaults(t.player).orElseThrow().getCount() == 1, "the vault was not placed");
        }

        private void check(boolean condition, String message) {
            h.assertTrue(condition, Component.literal(message));
        }

        private void cleanUp() {
            try {
                for (Tester t : testers) {
                    if (t.online) {
                        leave(t);
                    }
                    forget(t);
                    Files.deleteIfExists(t.file());
                    Files.deleteIfExists(dir().resolve(t.key + ".lock"));
                    Files.deleteIfExists(dir().resolve(t.key + ".tmp"));
                }
                Files.deleteIfExists(secret());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
