package net.fodoth.skina.goldenparadigm.gametest;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.PlayerTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStatus;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStructureProblem;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPMatchedRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.config.GPClientConfig;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.impl.common.host.GPAccidentNoticeStore;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 主机摆放者记录与跳电事故通知/详情测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPHostPowerTripGameTests {

    private GPHostPowerTripGameTests() {
    }

    private static final class CapturingPlayer extends ServerPlayer {
        final List<Component> messages = new ArrayList<>();

        CapturingPlayer(ServerLevel level, UUID uuid) {
            super(level.getServer(), level,
                    new GameProfile(uuid, "test-owner"), ClientInformation.createDefault());
        }

        @Override
        public void sendSystemMessage(Component message) {
            this.messages.add(message);
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            this.messages.add(message);
        }

        @Override
        protected int getPermissionLevel() {
            return 4;
        }
    }

    private static final ResourceLocation SHELL_FACTORY_STRUCTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "shell_factory");
    private static final BlockPos SHELL_FACTORY_MASTER_RELATIVE = new BlockPos(2, 1, 2);

    private static BlockPos testPos(GameTestHelper helper) {
        return helper.absolutePos(new BlockPos(1, 1, 1));
    }

    private static BlockPos buildShellFactoryStructure(GameTestHelper helper, ServerLevel level,
                                                       List<BlockPos> casingCells) {
        BlockPos master = helper.absolutePos(SHELL_FACTORY_MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(SHELL_FACTORY_STRUCTURE);
        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        GPStructureMaster masterCell = pattern.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(master, forwards, Direction.UP,
                false, masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, Direction.UP,
                            false, pattern.height(), pattern.depth(), column, layer, row);
                    BlockState state = pattern.isWildcard(symbol)
                            ? Blocks.AIR.defaultBlockState()
                            : GPStructureBuilder.stateFor(
                                    pattern, symbol, Direction.NORTH, false);
                    if (state != null) {
                        level.setBlock(pos, state, 3);
                    }
                    if (symbol == 'x') {
                        casingCells.add(pos);
                    }
                }
            }
        }
        return master;
    }

    private static boolean seedActiveIronRecipe(GameTestHelper helper, ServerLevel level,
                                                 AbstractGPHostBE host) {
        RecipeHolder<GPRecipe> holder = level.getRecipeManager()
                .getAllRecipesFor(GPRecipeTypes.SHELL_FACTORY.get()).stream()
                .filter(candidate -> candidate.id().getPath()
                        .endsWith("iron_ingot_to_iron_casing"))
                .findFirst().orElse(null);
        if (holder == null) {
            return false;
        }
        GPRecipe recipe = holder.value();
        try {
            setField(host, "activeRecipe", GPMatchedRecipe.of(recipe));
            setField(host, "runCopies", 3);
            setField(host, "runCost", BigInteger.valueOf(recipe.getEnergyPerTick())
                    .multiply(BigInteger.valueOf(3)));
            setField(host, "activeOverclock", 0);
            setField(host, "rolledInputs", null);
            setField(host, "rolledByExpectation", false);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot seed active recipe", error);
        }
        return true;
    }

    private static AbstractGPHostBE placeHost(ServerLevel level, BlockPos pos) {
        Block block = GPBlocks.SHELL_FACTORY.get();
        level.setBlock(pos, block.defaultBlockState(), 3);
        return (AbstractGPHostBE) level.getBlockEntity(pos);
    }

    private static void setField(Object target, String name, Object value)
            throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException missing) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void invokeTripBreaker(AbstractGPHostBE host) {
        try {
            Method trip = AbstractGPHostBE.class.getDeclaredMethod("tripBreaker");
            trip.setAccessible(true);
            trip.invoke(host);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot invoke tripBreaker", error);
        }
    }

    private static String goldParts(Component line) {
        StringBuilder text = new StringBuilder();
        for (Component part : line.toFlatList()) {
            if (TextColor.fromLegacyFormat(ChatFormatting.GOLD)
                    .equals(part.getStyle().getColor())) {
                text.append(part.getString());
            }
        }
        return text.toString();
    }

    private static String clickCommand(Component message, String prefix) {
        for (Component part : message.toFlatList()) {
            ClickEvent click = part.getStyle().getClickEvent();
            if (click != null && click.getValue().startsWith(prefix)) {
                return click.getValue();
            }
        }
        return null;
    }

    private static UUID showDetailsId(Component message) {
        String command = clickCommand(message, "/goldenparadigm power_trip_details ");
        if (command == null) {
            return null;
        }
        return UUID.fromString(command.substring(
                "/goldenparadigm power_trip_details ".length()));
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void recordsPlacerAndPersistsIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        Block block = GPBlocks.SHELL_FACTORY.get();
        level.setBlock(pos, block.defaultBlockState(), 3);
        Player placer = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        block.setPlacedBy(level, pos, level.getBlockState(pos), placer, new ItemStack(block));
        AbstractGPHostBE host = (AbstractGPHostBE) level.getBlockEntity(pos);
        helper.assertTrue(host != null && host.placerUuid() != null
                        && host.placerUuid().equals(placer.getUUID()),
                "host should record the player who placed it");

        CompoundTag saved = host.saveWithId(level.registryAccess());
        BlockState state = level.getBlockState(pos);
        BlockEntity loaded = BlockEntity.loadStatic(pos, state, saved, level.registryAccess());
        helper.assertTrue(loaded instanceof AbstractGPHostBE reloaded
                        && placer.getUUID().equals(reloaded.placerUuid()),
                "placer UUID should survive NBT save/load");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void powerTripDetailsFormatAndLoginFlush(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        AbstractGPHostBE host = placeHost(level, pos);
        UUID owner = UUID.randomUUID();
        host.setPlacerUuid(owner);
        host.setCustomName(Component.literal("Gold Furnace"));
        invokeTripBreaker(host);

        GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
        helper.assertTrue(store.pendingCount(owner) == 1,
                "offline owner should have one pending trip notice, got "
                        + store.pendingCount(owner));
        helper.assertTrue(!host.isRunning(), "power trip should switch the host off");
        CompoundTag persisted = store.save(new CompoundTag(), level.registryAccess());
        helper.assertTrue(persisted.getList("Players", Tag.TAG_COMPOUND).size() >= 1
                        && persisted.getList("Details", Tag.TAG_COMPOUND).size() >= 1,
                "pending notices and details should serialize into SavedData");

        GPRecipeStack iron = GPRecipeStack.item(new ItemStack(Items.IRON_INGOT, 8));
        GPRecipeStack water = new GPRecipeStack(GPRecipeStackKind.FLUID,
                BuiltInRegistries.FLUID.getKey(Fluids.WATER), 1000L, null);
        GPRecipeStack redstone = new GPRecipeStack(GPRecipeStackKind.CHEMICAL,
                ResourceLocation.fromNamespaceAndPath("mekanism", "redstone"), 64L, null);
        GPRecipeStack magic = GPRecipeStack.essentia("praecantatio", 15);
        GPAccidentNoticeStore.AccidentDetail sample = new GPAccidentNoticeStore.AccidentDetail(
                "goldenparadigm:test/mixed", 2, "64 FE/t", "1,024 FE",
                List.of(iron, water, redstone, magic));
        UUID registered = GPAccidentNoticeStore.registerDetail(level, owner, sample);
        helper.assertTrue(registered != null, "registerDetail should return an id");

        CapturingPlayer player = new CapturingPlayer(level, owner);
        GPAccidentNoticeStore.queueOffline(level, owner,
                Component.literal("Online Furnace"), pos,
                level.dimension().location(), System.currentTimeMillis() - 300_000L,
                registered);
        helper.assertTrue(store.pendingCount(owner) == 2,
                "queued notice should be pending before login");
        GPAccidentNoticeStore.sendPending(player);
        helper.assertTrue(store.pendingCount(owner) == 0,
                "login flush should remove pending notices");
        helper.assertTrue(player.messages.size() == 2,
                "login flush should send both queued notices, got "
                        + player.messages.size());
        Component lastNotice = player.messages.get(1);
        UUID showDetails = showDetailsId(lastNotice);
        helper.assertTrue(showDetails != null && showDetails.equals(registered),
                "show-details click should reference the registered detail id");

        int beforeDetails = player.messages.size();
        helper.assertTrue(GPAccidentNoticeStore.sendDetails(player, registered),
                "owner should be able to open details");
        helper.assertTrue(player.messages.size() == beforeDetails + 5,
                "details should be sent as five lines");
        List<Component> lines = player.messages.subList(beforeDetails, beforeDetails + 5);
        helper.assertTrue(goldParts(lines.get(0)).equals("goldenparadigm:test/mixed"),
                "detail line 1 should show recipe id");
        helper.assertTrue(goldParts(lines.get(1)).equals("2"),
                "detail line 2 should show copies");
        helper.assertTrue(goldParts(lines.get(2)).equals("64 FE/t"),
                "detail line 3 should show formatted power");
        helper.assertTrue(goldParts(lines.get(3)).equals("1,024 FE"),
                "detail line 4 should show formatted energy");
        String inputs = goldParts(lines.get(4));
        helper.assertTrue(inputs.contains("8") && inputs.contains("1,000 mB")
                        && inputs.contains("64") && inputs.contains("15"),
                "detail line 5 should list lost item/fluid/chemical/essentia, got " + inputs);
        String inputsJson = Component.Serializer.toJson(lines.get(4), level.registryAccess());
        helper.assertTrue(inputsJson.contains(
                        "goldenparadigm.host.power_trip.details.chemical")
                        && inputsJson.contains(
                        "goldenparadigm.host.power_trip.details.essentia"),
                "chemical and essentia entries should use their labeled formatting");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void powerTripCapturesActiveRecipeDetail(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        AbstractGPHostBE host = placeHost(level, pos);
        UUID owner = UUID.randomUUID();
        host.setPlacerUuid(owner);
        host.setCustomName(Component.literal("Captured Furnace"));

        RecipeHolder<GPRecipe> holder = level.getRecipeManager()
                .getAllRecipesFor(GPRecipeTypes.SHELL_FACTORY.get()).stream()
                .filter(candidate -> candidate.id().getPath()
                        .endsWith("iron_ingot_to_iron_casing"))
                .findFirst().orElse(null);
        helper.assertTrue(holder != null, "iron casing recipe should be loaded");
        GPRecipe recipe = holder.value();
        try {
            setField(host, "activeRecipe", GPMatchedRecipe.of(recipe));
            setField(host, "runCopies", 3);
            setField(host, "runCost", BigInteger.valueOf(recipe.getEnergyPerTick())
                    .multiply(BigInteger.valueOf(3)));
            setField(host, "activeOverclock", 0);
            setField(host, "rolledInputs", null);
            setField(host, "rolledByExpectation", false);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot seed active recipe", error);
        }
        invokeTripBreaker(host);

        CapturingPlayer player = new CapturingPlayer(level, owner);
        GPAccidentNoticeStore.sendPending(player);
        helper.assertTrue(player.messages.size() == 1,
                "offline trip notice should flush on login");
        UUID detailId = showDetailsId(player.messages.get(0));
        helper.assertTrue(detailId != null, "trip message should link details");
        int beforeDetails = player.messages.size();
        helper.assertTrue(GPAccidentNoticeStore.sendDetails(player, detailId),
                "owner should open captured details");
        List<Component> lines = player.messages.subList(beforeDetails, beforeDetails + 5);
        helper.assertTrue(goldParts(lines.get(0)).equals(holder.id().toString()),
                "captured detail should use the active recipe id");
        helper.assertTrue(goldParts(lines.get(1)).equals("3"),
                "captured detail should use run copies");
        helper.assertTrue(goldParts(lines.get(2)).equals("96 FE/t"),
                "three parallel copies should require 96 FE/t, got "
                        + goldParts(lines.get(2)));
        helper.assertTrue(goldParts(lines.get(3)).equals("1,536 FE"),
                "recipe total energy x copies should be 1,536 FE, got "
                        + goldParts(lines.get(3)));
        helper.assertTrue(goldParts(lines.get(4)).contains("24"),
                "lost input should be 8 iron x 3 copies, got " + goldParts(lines.get(4)));

        CapturingPlayer stranger = new CapturingPlayer(level, UUID.randomUUID());
        helper.assertTrue(!GPAccidentNoticeStore.sendDetails(stranger, detailId)
                        && stranger.messages.isEmpty(),
                "details should only be sent to the placer");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ownedHostNotifiesFTBTeamMembers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        UUID ownerId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        TeamManagerImpl manager = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        PlayerTeam personal = new PlayerTeam(manager, ownerId);
        personal.setPlayerName("test-owner");
        PartyTeam party = new PartyTeam(manager, UUID.randomUUID());
        party.addMember(ownerId, TeamRank.OWNER);
        party.addMember(teammateId, TeamRank.MEMBER);
        personal.setEffectiveTeam(party);
        Map<UUID, PlayerTeam> knownPlayers;
        try {
            Field field = TeamManagerImpl.class.getDeclaredField("knownPlayers");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, PlayerTeam> map = (Map<UUID, PlayerTeam>) field.get(manager);
            knownPlayers = map;
            knownPlayers.put(ownerId, personal);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot register FTB Teams test player", error);
        }
        try {
            AbstractGPHostBE host = placeHost(level, pos);
            host.setPlacerUuid(ownerId);
            host.setCustomName(Component.literal("Team Furnace"));
            invokeTripBreaker(host);

            GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
            helper.assertTrue(store.pendingCount(ownerId) == 1,
                    "owner should still receive the trip notice");
            helper.assertTrue(store.pendingCount(teammateId) == 1,
                    "other FTB Teams members should receive the trip notice");
            helper.assertTrue(store.pendingCount(strangerId) == 0,
                    "players outside the team should not receive the trip notice");

            CapturingPlayer ownerLogin = new CapturingPlayer(level, ownerId);
            GPAccidentNoticeStore.sendPending(ownerLogin);
            CapturingPlayer teammateLogin = new CapturingPlayer(level, teammateId);
            GPAccidentNoticeStore.sendPending(teammateLogin);
            helper.assertTrue(ownerLogin.messages.size() == 1
                            && teammateLogin.messages.size() == 1,
                    "owner and teammate should both receive the queued notice on login");
            UUID ownerDetail = showDetailsId(ownerLogin.messages.get(0));
            UUID teammateDetail = showDetailsId(teammateLogin.messages.get(0));
            helper.assertTrue(ownerDetail != null && teammateDetail != null
                            && !ownerDetail.equals(teammateDetail),
                    "each recipient should get their own details link");
            helper.assertTrue(GPAccidentNoticeStore.sendDetails(ownerLogin, ownerDetail),
                    "owner should open their own details");
            helper.assertTrue(GPAccidentNoticeStore.sendDetails(
                            teammateLogin, teammateDetail),
                    "teammate should open their own details");
            helper.assertTrue(!GPAccidentNoticeStore.sendDetails(
                            teammateLogin, ownerDetail),
                    "teammate should not open another recipient's details");
        } finally {
            knownPlayers.remove(ownerId);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ownerlessHostNotifiesNearestPlayerWithin64(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        AbstractGPHostBE host = placeHost(level, pos);
        host.setCustomName(Component.literal("Ownerless"));
        helper.assertTrue(host.placerUuid() == null, "freshly placed host has no owner");

        CapturingPlayer near = new CapturingPlayer(level, UUID.randomUUID());
        CapturingPlayer medium = new CapturingPlayer(level, UUID.randomUUID());
        CapturingPlayer far = new CapturingPlayer(level, UUID.randomUUID());
        near.setPos(pos.getX() + 5.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        medium.setPos(pos.getX() + 63.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        far.setPos(pos.getX() + 65.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        List<ServerPlayer> players;
        try {
            Field field = ServerLevel.class.getDeclaredField("players");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<ServerPlayer> list = (List<ServerPlayer>) field.get(level);
            players = list;
            players.add(near);
            players.add(medium);
            players.add(far);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot access ServerLevel players", error);
        }
        try {
            invokeTripBreaker(host);
            helper.assertTrue(near.messages.size() == 1,
                    "nearest player within 64 blocks should receive the message");
            helper.assertTrue(medium.messages.isEmpty() && far.messages.isEmpty(),
                    "only the nearest player should receive the message");
            UUID detailId = showDetailsId(near.messages.get(0));
            helper.assertTrue(detailId != null,
                    "ownerless fallback message should still link details");
            helper.assertTrue(GPAccidentNoticeStore.sendDetails(near, detailId),
                    "nearest player should own the fallback details");
            helper.assertTrue(!GPAccidentNoticeStore.sendDetails(medium, detailId),
                    "non-recipient should not open fallback details");
        } finally {
            players.remove(near);
            players.remove(medium);
            players.remove(far);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ownerlessHostRetriesEveryTenSecondsUntilPlayerNearby(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        AbstractGPHostBE host = placeHost(level, pos);
        host.setCustomName(Component.literal("Waiting Furnace"));
        long baseTick = level.getServer().overworld().getGameTime();
        invokeTripBreaker(host);

        GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
        helper.assertTrue(store.ownerlessPendingCount() == 1,
                "ownerless accident with no nearby player should queue one retry notice");
        CompoundTag persisted = store.save(new CompoundTag(), level.registryAccess());
        helper.assertTrue(persisted.getList("Ownerless", Tag.TAG_COMPOUND).size() == 1,
                "retry notice should serialize into SavedData");

        long retryTicks = GPMultiblockConfig.ownerlessAccidentRetryTicks();
        GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + retryTicks);
        helper.assertTrue(store.ownerlessPendingCount() == 1,
                "failed retry should keep the notice pending");
        GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + retryTicks * 2L - 1L);

        CapturingPlayer near = new CapturingPlayer(level, UUID.randomUUID());
        near.setPos(pos.getX() + 5.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        List<ServerPlayer> players;
        try {
            Field field = ServerLevel.class.getDeclaredField("players");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<ServerPlayer> list = (List<ServerPlayer>) field.get(level);
            players = list;
            players.add(near);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot access ServerLevel players", error);
        }
        try {
            GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + retryTicks * 2L - 1L);
            helper.assertTrue(near.messages.isEmpty() && store.ownerlessPendingCount() == 1,
                    "player arriving before next retry should wait for the retry point");
            GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + retryTicks * 2L);
            helper.assertTrue(near.messages.size() == 1 && store.ownerlessPendingCount() == 0,
                    "notice should be sent at the next retry once a player is nearby");
            UUID detailId = showDetailsId(near.messages.get(0));
            helper.assertTrue(detailId != null
                            && GPAccidentNoticeStore.sendDetails(near, detailId),
                    "fallback recipient should receive the clickable details");
        } finally {
            players.remove(near);
        }
        helper.assertTrue(GPMultiblockConfig.ownerlessAccidentMessages(),
                "ownerless accident messages should default enabled");
        helper.assertTrue(GPMultiblockConfig.ownerlessAccidentRetrySeconds() == 10
                        && GPMultiblockConfig.ownerlessAccidentRadius() == 64
                        && GPClientConfig.receiveMachineAccidentMessages(),
                "accident notification config defaults should be 10s / 64 blocks / receive enabled");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void accidentConfigValuesDriveBehavior(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        boolean originalMessages = GPMultiblockConfig.OWNERLESS_ACCIDENT_MESSAGES.get();
        int originalRadius = GPMultiblockConfig.OWNERLESS_ACCIDENT_RADIUS.get();
        int originalRetry = GPMultiblockConfig.OWNERLESS_ACCIDENT_RETRY_SECONDS.get();
        GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
        CapturingPlayer near = null;
        List<ServerPlayer> players = null;
        try {
            GPMultiblockConfig.OWNERLESS_ACCIDENT_MESSAGES.set(false);
            AbstractGPHostBE disabledHost = placeHost(level, pos);
            int beforeDisabled = store.ownerlessPendingCount();
            invokeTripBreaker(disabledHost);
            helper.assertTrue(store.ownerlessPendingCount() == beforeDisabled,
                    "disabled ownerless config must not queue or send accident messages");

            level.removeBlock(pos, false);
            GPMultiblockConfig.OWNERLESS_ACCIDENT_MESSAGES.set(true);
            GPMultiblockConfig.OWNERLESS_ACCIDENT_RADIUS.set(10);
            GPMultiblockConfig.OWNERLESS_ACCIDENT_RETRY_SECONDS.set(2);
            AbstractGPHostBE host = placeHost(level, pos);
            long baseTick = level.getServer().overworld().getGameTime();
            int beforeEnabled = store.ownerlessPendingCount();
            invokeTripBreaker(host);
            helper.assertTrue(store.ownerlessPendingCount() == beforeEnabled + 1,
                    "enabled config should queue an ownerless retry notice");

            near = new CapturingPlayer(level, UUID.randomUUID());
            near.setPos(pos.getX() + 5.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            Field field = ServerLevel.class.getDeclaredField("players");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<ServerPlayer> list = (List<ServerPlayer>) field.get(level);
            players = list;
            players.add(near);
            GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + 39L);
            helper.assertTrue(near.messages.isEmpty(),
                    "configured 2s retry interval should not fire at 39 ticks");
            GPAccidentNoticeStore.retryOwnerless(level.getServer(), baseTick + 40L);
            helper.assertTrue(near.messages.size() == 1,
                    "configured 2s retry interval and 10 block radius should deliver at 40 ticks");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot access ServerLevel players", error);
        } finally {
            if (players != null && near != null) {
                players.remove(near);
            }
            GPMultiblockConfig.OWNERLESS_ACCIDENT_MESSAGES.set(originalMessages);
            GPMultiblockConfig.OWNERLESS_ACCIDENT_RADIUS.set(originalRadius);
            GPMultiblockConfig.OWNERLESS_ACCIDENT_RETRY_SECONDS.set(originalRetry);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void structureFailureSendsAccidentWithStructureDiagnostic(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> casingCells = new ArrayList<>();
        BlockPos master = buildShellFactoryStructure(helper, level, casingCells);
        UUID owner = UUID.randomUUID();
        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE host = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(host != null, "structure controller should exist");
            host.setPlacerUuid(owner);
            host.setCustomName(Component.literal("Broken Shell Factory"));
            helper.assertTrue(host.formStructure(null), "shell factory structure should form");
            helper.assertTrue(seedActiveIronRecipe(helper, level, host),
                    "iron casing recipe should be loaded");
            helper.assertTrue(!casingCells.isEmpty(), "structure should contain casing cells");
            BlockPos broken = casingCells.getFirst();
            level.setBlock(broken, Blocks.AIR.defaultBlockState(), 3);
            host.refreshStructure();
            helper.assertTrue(host.getStatus() == GPHostStatus.BROKEN_STRUCTURE,
                    "structure self-check failure should stop the working recipe");
            helper.assertTrue(host.structureProblem().kind()
                            == GPHostStructureProblem.Kind.EXPECTED_BLOCK
                            && broken.equals(host.structureProblem().pos()),
                    "structure failure should diagnose the broken block, got "
                            + host.structureProblem());

            GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
            helper.assertTrue(store.pendingCount(owner) == 1,
                    "offline owner should receive a structure failure notice");
            CompoundTag persisted = store.save(new CompoundTag(), level.registryAccess());
            helper.assertTrue(persisted.toString().contains("StructureLine")
                            && persisted.toString().contains("STRUCTURE_FAILURE"),
                    "structure failure kind and diagnostic line should persist");

            CapturingPlayer player = new CapturingPlayer(level, owner);
            GPAccidentNoticeStore.sendPending(player);
            helper.assertTrue(player.messages.size() == 1,
                    "structure failure notice should be delivered while still broken");
            String messageJson = Component.Serializer.toJson(
                    player.messages.get(0), level.registryAccess());
            helper.assertTrue(messageJson.contains(
                            "message.goldenparadigm.host.power_trip.structure_failure"),
                    "message should label the accident as structure failure");
            UUID detailId = showDetailsId(player.messages.get(0));
            helper.assertTrue(detailId != null, "structure failure should link details");
            int before = player.messages.size();
            helper.assertTrue(GPAccidentNoticeStore.sendDetails(player, detailId),
                    "recipient should open structure failure details");
            List<Component> lines = player.messages.subList(before, player.messages.size());
            helper.assertTrue(lines.size() == 6,
                    "structure failure details should add one diagnostic line, got "
                            + lines.size());
            Component expectedLine = host.structureProblem().describe();
            String firstLineJson = Component.Serializer.toJson(
                    lines.get(0), level.registryAccess());
            helper.assertTrue(lines.get(0).getString().equals(expectedLine.getString())
                            && firstLineJson.contains(
                                    "gui.goldenparadigm.chemical_reactor.status.expected_block"),
                    "first detail line should match the host GUI structure diagnosis, got "
                            + firstLineJson);
            helper.assertTrue(goldParts(lines.get(1)).equals(
                            "goldenparadigm:shell_factory/iron_ingot_to_iron_casing")
                            || lines.get(1).getString().contains("iron_ingot_to_iron_casing"),
                    "recipe detail should follow the diagnostic line");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void betweenRecipeStructureFailureSendsOnlyDiagnosticLine(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> casingCells = new ArrayList<>();
        BlockPos master = buildShellFactoryStructure(helper, level, casingCells);
        UUID owner = UUID.randomUUID();
        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE host = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(host != null, "structure controller should exist");
            host.setPlacerUuid(owner);
            host.setCustomName(Component.literal("Between Recipes"));
            helper.assertTrue(host.formStructure(null), "shell factory structure should form");
            BlockPos broken = casingCells.getFirst();
            level.setBlock(broken, Blocks.AIR.defaultBlockState(), 3);
            try {
                Method report = AbstractGPHostBE.class.getDeclaredMethod(
                        "reportStructureFailureBetweenRecipes");
                report.setAccessible(true);
                report.invoke(host);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError("cannot invoke between-recipe failure", error);
            }
            helper.assertTrue(host.getStatus() == GPHostStatus.BROKEN_STRUCTURE,
                    "between-recipe structure failure should stop the machine");

            GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
            helper.assertTrue(store.pendingCount(owner) == 1,
                    "between-recipe structure failure should queue an accident notice");
            CapturingPlayer player = new CapturingPlayer(level, owner);
            GPAccidentNoticeStore.sendPending(player);
            helper.assertTrue(player.messages.size() == 1,
                    "owner should receive the structure failure notice");
            String messageJson = Component.Serializer.toJson(
                    player.messages.get(0), level.registryAccess());
            helper.assertTrue(messageJson.contains(
                            "message.goldenparadigm.host.power_trip.structure_failure"),
                    "message should label the accident as structure failure");
            UUID detailId = showDetailsId(player.messages.get(0));
            helper.assertTrue(detailId != null, "notice should link details");
            helper.assertTrue(GPAccidentNoticeStore.sendDetails(player, detailId),
                    "owner should open between-recipe details");
            helper.assertTrue(player.messages.size() == 2,
                    "between-recipe failure details should contain only the diagnostic line, got "
                            + (player.messages.size() - 1));
            String detailJson = Component.Serializer.toJson(
                    player.messages.get(1), level.registryAccess());
            helper.assertTrue(detailJson.contains(
                            "gui.goldenparadigm.chemical_reactor.status.expected_block")
                            && !detailJson.contains(
                            "message.goldenparadigm.host.power_trip.details.id"),
                    "details should contain only the matching host GUI diagnostic line");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void structureFailurePendingSuppressedAfterRepair(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> casingCells = new ArrayList<>();
        BlockPos master = buildShellFactoryStructure(helper, level, casingCells);
        UUID owner = UUID.randomUUID();
        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE host = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(host != null, "structure controller should exist");
            host.setPlacerUuid(owner);
            host.setCustomName(Component.literal("Repaired Shell Factory"));
            helper.assertTrue(host.formStructure(null), "shell factory structure should form");
            helper.assertTrue(seedActiveIronRecipe(helper, level, host),
                    "iron casing recipe should be loaded");
            BlockPos broken = casingCells.getFirst();
            level.setBlock(broken, Blocks.AIR.defaultBlockState(), 3);
            host.refreshStructure();
            GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
            helper.assertTrue(store.pendingCount(owner) == 1,
                    "structure failure should queue the offline notice");

            GPStructurePattern pattern = GPStructureTestSupport.pattern(SHELL_FACTORY_STRUCTURE);
            BlockState repaired = GPStructureBuilder.stateFor(
                    pattern, 'x', Direction.NORTH, false);
            helper.assertTrue(repaired != null, "casing state should resolve");
            level.setBlock(broken, repaired, 3);
            host.refreshStructure();
            helper.assertTrue(host.isFormed() && !host.isStoppedForBrokenStructure(),
                    "repairing and refreshing should leave the broken-structure state");
            CapturingPlayer player = new CapturingPlayer(level, owner);
            GPAccidentNoticeStore.sendPending(player);
            helper.assertTrue(player.messages.isEmpty() && store.pendingCount(owner) == 0,
                    "already repaired machine should not deliver the stale notice");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void powerTripPendingSuppressedIfMachineRestarted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        AbstractGPHostBE host = placeHost(level, pos);
        UUID owner = UUID.randomUUID();
        host.setPlacerUuid(owner);
        invokeTripBreaker(host);
        GPAccidentNoticeStore store = GPAccidentNoticeStore.get(level);
        helper.assertTrue(store.pendingCount(owner) == 1,
                "power trip should queue the offline notice");
        try {
            setField(host, "running", true);
            setField(host, "stopReason", GPHostStatus.OFF);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot mark machine handled", error);
        }
        CapturingPlayer player = new CapturingPlayer(level, owner);
        GPAccidentNoticeStore.sendPending(player);
        helper.assertTrue(player.messages.isEmpty() && store.pendingCount(owner) == 0,
                "already restarted machine should not deliver the stale power-trip notice");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void tripMessageStylesAndClickCommand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = testPos(helper);
        ResourceLocation dimension = level.dimension().location();
        long occurredAt = 1_000_000L;
        long now = occurredAt + 300_000L;
        UUID detailId = UUID.randomUUID();
        Component message = GPAccidentNoticeStore.createMessage(
                Component.literal("Gold Furnace"), pos, dimension,
                occurredAt, now, detailId);
        helper.assertTrue(TextColor.fromLegacyFormat(ChatFormatting.WHITE)
                        .equals(message.getStyle().getColor()),
                "message base style should be white");

        List<Component> flat = message.toFlatList();
        Component host = flat.stream()
                .filter(part -> part.getString().contains("Gold Furnace"))
                .findFirst().orElse(null);
        helper.assertTrue(host != null
                        && TextColor.fromLegacyFormat(ChatFormatting.GOLD)
                        .equals(host.getStyle().getColor()),
                "host name should be gold");

        Component coordinates = flat.stream()
                .filter(part -> part.getStyle().getClickEvent() != null
                        && part.getString().contains("["))
                .findFirst().orElse(null);
        helper.assertTrue(coordinates != null,
                "coordinates should carry a click event");
        helper.assertTrue(coordinates.getString().equals(
                        "[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]"),
                "unexpected coordinates text: " + coordinates.getString());
        helper.assertTrue(TextColor.fromLegacyFormat(ChatFormatting.GREEN)
                        .equals(coordinates.getStyle().getColor())
                        && coordinates.getStyle().isUnderlined(),
                "coordinates should be green and underlined");
        ClickEvent click = coordinates.getStyle().getClickEvent();
        String expectedCommand = "/goldenparadigm highlight "
                + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + dimension;
        helper.assertTrue(click.getAction() == ClickEvent.Action.RUN_COMMAND
                        && click.getValue().equals(expectedCommand),
                "click command should request highlighting, got " + click.getValue());
        helper.assertTrue(coordinates.getStyle().getHoverEvent() != null,
                "coordinates should have a hover tooltip");

        helper.assertTrue(flat.stream().anyMatch(part ->
                        TextColor.fromLegacyFormat(ChatFormatting.RED)
                                .equals(part.getStyle().getColor())),
                "accident label should be red");
        helper.assertTrue(flat.stream().anyMatch(part ->
                        TextColor.fromLegacyFormat(ChatFormatting.GRAY)
                                .equals(part.getStyle().getColor())),
                "elapsed time should be gray");
        String durationText = GPDurationFormat.format(6000).getString();
        String serialized = Component.Serializer.toJson(message, level.registryAccess());
        helper.assertTrue(serialized.contains("goldenparadigm.duration.minutes_seconds")
                        || serialized.contains(durationText),
                "elapsed time should be built with GPDurationFormat");

        Component detailsLink = flat.stream()
                .filter(part -> TextColor.fromLegacyFormat(ChatFormatting.YELLOW)
                        .equals(part.getStyle().getColor()))
                .findFirst().orElse(null);
        helper.assertTrue(detailsLink != null
                        && detailsLink.getStyle().getClickEvent() != null
                        && ClickEvent.Action.RUN_COMMAND.equals(
                        detailsLink.getStyle().getClickEvent().getAction())
                        && detailsLink.getStyle().getClickEvent().getValue().equals(
                        "/goldenparadigm power_trip_details " + detailId)
                        && detailsLink.getStyle().isUnderlined()
                        && detailsLink.getStyle().getHoverEvent() != null,
                "show-details link should be yellow, underlined, hoverable and runnable");

        var root = level.getServer().getCommands().getDispatcher().getRoot();
        var gpCommand = root.getChild("goldenparadigm");
        helper.assertTrue(gpCommand != null
                        && gpCommand.getChild("highlight") != null
                        && gpCommand.getChild("power_trip_details") != null,
                "highlight and power_trip_details commands should be registered");
        helper.succeed();
    }
}
