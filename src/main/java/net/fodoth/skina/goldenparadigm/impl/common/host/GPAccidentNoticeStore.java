package net.fodoth.skina.goldenparadigm.impl.common.host;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeRoll;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.api.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.compat.ftbteams.GPFTBTeamsBridge;
import net.fodoth.skina.goldenparadigm.compat.thaumcraft.GPAspectName;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 主机跳电事故的聊天通知、离线队列与可点击详情。
 *
 * <p>玩家在线时立即发送；不在线时按玩家 UUID 存入存档中的待发列表，下次上线补发。
 * 每条通知保留主机名称、坐标（位置与维度）和事故发生时的 wall-clock 时间，
 * 因此补发时仍能给出正确的「多少时间前」。</p>
 *
 * <p>每条事故还会保存配方快照（配方 ID、份数、功率、电量与已损失输入），
 * 点击消息末尾的黄色「[显示详细信息]」后由内部命令向该玩家逐行发送。</p>
 */
public final class GPAccidentNoticeStore extends SavedData {

    private static final String DATA_NAME = "goldenparadigm_accident_notices";

    private static final String KEY_PLAYERS = "Players";
    private static final String KEY_PLAYER_UUID = "Player";
    private static final String KEY_NOTICES = "Notices";
    private static final String KEY_HOST_NAME = "HostName";
    private static final String KEY_POS = "Pos";
    private static final String KEY_DIMENSION = "Dimension";
    private static final String KEY_OCCURRED_AT = "OccurredAt";
    private static final String KEY_DETAIL_ID = "DetailId";
    private static final String KEY_DETAILS = "Details";
    private static final String KEY_DETAIL_OWNER = "Owner";
    private static final String KEY_RECIPE_ID = "RecipeId";
    private static final String KEY_COPIES = "Copies";
    private static final String KEY_POWER = "Power";
    private static final String KEY_ENERGY = "Energy";
    private static final String KEY_LOST_INPUTS = "LostInputs";
    private static final String KEY_OWNERLESS = "Ownerless";
    private static final String KEY_NEXT_ATTEMPT = "NextAttemptTick";
    private static final String KEY_KIND = "Kind";
    private static final String KEY_STRUCTURE_LINE = "StructureLine";
    private static final String KEY_STRUCTURE_ONLY = "StructureOnly";

    private static final SavedData.Factory<GPAccidentNoticeStore> FACTORY =
            new SavedData.Factory<>(GPAccidentNoticeStore::new, GPAccidentNoticeStore::load);

    /** 事故类型：决定聊天中的事故名称与上线复核时要求的停机状态。 */
    public enum AccidentKind {
        POWER_TRIP("message.goldenparadigm.host.power_trip.accident"),
        STRUCTURE_FAILURE("message.goldenparadigm.host.power_trip.structure_failure");

        private final String labelKey;

        AccidentKind(String labelKey) {
            this.labelKey = labelKey;
        }

        public Component label() {
            return Component.translatable(this.labelKey);
        }
    }

    /** 一次跳电/结构失效事故的配方与损失快照；structureOnly 表示只显示结构诊断首行。 */
    public record AccidentDetail(String recipeId, int copies, String powerText,
                                 String energyText, List<GPRecipeStack> lostInputs,
                                 @Nullable Component structureLine, boolean structureOnly) {

        public AccidentDetail(String recipeId, int copies, String powerText,
                              String energyText, List<GPRecipeStack> lostInputs) {
            this(recipeId, copies, powerText, energyText, lostInputs, null, false);
        }

        public static AccidentDetail structureOnlyDetail(Component line) {
            return new AccidentDetail("", 0, "", "", List.of(), line, true);
        }

        public AccidentDetail withStructureLine(Component line) {
            return new AccidentDetail(this.recipeId, this.copies, this.powerText,
                    this.energyText, this.lostInputs, line, this.structureOnly);
        }
    }

    private record Notice(String hostNameJson, long pos, ResourceLocation dimension,
                          long occurredAtMillis, UUID detailId, AccidentKind kind) {
    }

    private record StoredDetail(@Nullable UUID owner, AccidentDetail detail) {
    }

    private static final class PendingOwnerless {
        private final String hostNameJson;
        private final long pos;
        private final ResourceLocation dimension;
        private final long occurredAtMillis;
        private final UUID detailId;
        private final AccidentKind kind;
        private long nextAttemptTick;

        private PendingOwnerless(String hostNameJson, long pos, ResourceLocation dimension,
                                 long occurredAtMillis, UUID detailId, AccidentKind kind,
                                 long nextAttemptTick) {
            this.hostNameJson = hostNameJson;
            this.pos = pos;
            this.dimension = dimension;
            this.occurredAtMillis = occurredAtMillis;
            this.detailId = detailId;
            this.kind = kind;
            this.nextAttemptTick = nextAttemptTick;
        }
    }

    private final Map<UUID, List<Notice>> pending = new LinkedHashMap<>();
    private final Map<UUID, StoredDetail> details = new LinkedHashMap<>();
    private final List<PendingOwnerless> pendingOwnerless = new ArrayList<>();

    private GPAccidentNoticeStore() {
    }

    public static GPAccidentNoticeStore get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(FACTORY, DATA_NAME);
    }

    /**
     * 向主机摆放者及其 FTB Teams 同队成员发送跳电通知并保存详情快照；离线时写入待发队列。
     * 每个收件人使用独立的详情 id，确保详情点击权限只归属于收到消息的玩家自己。
     */
    public static void notifyOwner(ServerLevel level, UUID owner, Component hostName,
                                   BlockPos pos, ResourceLocation dimension, long nowMillis,
                                   AccidentKind kind, AccidentDetail detail) {
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        recipients.add(owner);
        recipients.addAll(GPFTBTeamsBridge.otherTeamMembers(level.getServer(), owner));
        MinecraftServer server = level.getServer();
        for (UUID recipient : recipients) {
            UUID detailId = registerDetail(level, recipient, detail);
            ServerPlayer online = server.getPlayerList().getPlayer(recipient);
            if (online != null) {
                online.sendSystemMessage(createMessage(
                        hostName.copy(), pos, dimension, nowMillis, nowMillis,
                        kind, detailId));
            } else {
                queueOffline(level, recipient, hostName, pos, dimension, nowMillis,
                        detailId, kind);
            }
        }
    }

    /** 保存一条事故详情，返回点击链接使用的详情 id。owner 可为空（无主待发送通知）。 */
    public static UUID registerDetail(ServerLevel level, @Nullable UUID owner,
                                      AccidentDetail detail) {
        UUID detailId = UUID.randomUUID();
        GPAccidentNoticeStore store = get(level);
        store.details.put(detailId, new StoredDetail(owner, detail));
        store.setDirty();
        return detailId;
    }

    /**
     * 无主人的主机发生跳电时，立即尝试向 64 格内最近的在线玩家发送通知，并把详情归属给他。
     *
     * @return 是否已发送；64 格内没有玩家时返回 {@code false}
     */
    public static boolean notifyNearest(ServerLevel level, Component hostName, BlockPos pos,
                                       ResourceLocation dimension, long occurredAtMillis,
                                       long nowMillis, AccidentKind kind, AccidentDetail detail) {
        ServerPlayer nearest = nearestPlayer(level, pos);
        if (nearest == null) {
            return false;
        }
        UUID detailId = registerDetail(level, nearest.getUUID(), detail);
        nearest.sendSystemMessage(createMessage(
                hostName.copy(), pos, dimension, occurredAtMillis, nowMillis, kind, detailId));
        return true;
    }

    /** 无主通知本次未能发送：写入持久队列，等待下一次重试。 */
    public static void queueOwnerless(ServerLevel level, Component hostName, BlockPos pos,
                                      ResourceLocation dimension, long occurredAtMillis,
                                      long nextAttemptTick, AccidentKind kind,
                                      AccidentDetail detail) {
        String hostNameJson;
        try {
            hostNameJson = Component.Serializer.toJson(hostName, level.registryAccess());
        } catch (RuntimeException exception) {
            hostNameJson = Component.Serializer.toJson(
                    Component.literal(hostName.getString()), level.registryAccess());
        }
        UUID detailId = registerDetail(level, null, detail);
        GPAccidentNoticeStore store = get(level);
        store.pendingOwnerless.add(new PendingOwnerless(
                hostNameJson, pos.asLong(), dimension, occurredAtMillis,
                detailId, kind, nextAttemptTick));
        store.setDirty();
    }

    /** 服务端每 tick 调用：仅检查到期的无主通知，每次重试间隔 200 tick（10 秒）。 */
    public static void retryOwnerless(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        retryOwnerless(server, overworld.getGameTime());
    }

    /** 同上，可指定当前世界时间以便测试精确检查 10 秒间隔。 */
    public static void retryOwnerless(MinecraftServer server, long nowTicks) {
        if (!GPMultiblockConfig.ownerlessAccidentMessages()) {
            return;
        }
        GPAccidentNoticeStore store = get(server.overworld());
        if (store.pendingOwnerless.isEmpty()) {
            return;
        }
        boolean dirty = false;
        Iterator<PendingOwnerless> iterator = store.pendingOwnerless.iterator();
        while (iterator.hasNext()) {
            PendingOwnerless pending = iterator.next();
            if (nowTicks < pending.nextAttemptTick) {
                continue;
            }
            ResourceKey<net.minecraft.world.level.Level> levelKey = ResourceKey.create(
                    Registries.DIMENSION, pending.dimension);
            ServerLevel targetLevel = server.getLevel(levelKey);
            ServerPlayer nearest = targetLevel == null
                    ? null : nearestPlayer(targetLevel, BlockPos.of(pending.pos));
            if (nearest == null) {
                pending.nextAttemptTick = nowTicks + GPMultiblockConfig.ownerlessAccidentRetryTicks();
                dirty = true;
                continue;
            }
            StoredDetail stored = store.details.get(pending.detailId);
            if (stored != null) {
                store.details.put(pending.detailId,
                        new StoredDetail(nearest.getUUID(), stored.detail()));
            }
            Component hostName = parseHostName(
                    pending.hostNameJson, server.registryAccess());
            nearest.sendSystemMessage(createMessage(
                    hostName, BlockPos.of(pending.pos), pending.dimension,
                    pending.occurredAtMillis, System.currentTimeMillis(),
                    pending.kind, pending.detailId));
            iterator.remove();
            dirty = true;
        }
        if (dirty) {
            store.setDirty();
        }
    }

    @Nullable
    private static ServerPlayer nearestPlayer(ServerLevel level, BlockPos pos) {
        ServerPlayer nearest = null;
        double configuredRadius = GPMultiblockConfig.ownerlessAccidentRadius();
        double bestDistanceSqr = configuredRadius * configuredRadius;
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        for (ServerPlayer candidate : level.players()) {
            double distanceSqr = candidate.distanceToSqr(x, y, z);
            if (distanceSqr <= bestDistanceSqr) {
                bestDistanceSqr = distanceSqr;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /** 把一个离线玩家的跳电通知写入待发队列。 */
    public static void queueOffline(ServerLevel level, UUID owner, Component hostName,
                                    BlockPos pos, ResourceLocation dimension,
                                    long occurredAtMillis, UUID detailId) {
        queueOffline(level, owner, hostName, pos, dimension, occurredAtMillis,
                detailId, AccidentKind.POWER_TRIP);
    }

    /** 把一个离线玩家的指定类型事故通知写入待发队列。 */
    public static void queueOffline(ServerLevel level, UUID owner, Component hostName,
                                    BlockPos pos, ResourceLocation dimension,
                                    long occurredAtMillis, UUID detailId,
                                    AccidentKind kind) {
        String hostNameJson;
        try {
            hostNameJson = Component.Serializer.toJson(hostName, level.registryAccess());
        } catch (RuntimeException exception) {
            hostNameJson = Component.Serializer.toJson(
                    Component.literal(hostName.getString()), level.registryAccess());
        }
        GPAccidentNoticeStore store = get(level);
        store.pending.computeIfAbsent(owner, ignored -> new ArrayList<>())
                .add(new Notice(hostNameJson, pos.asLong(), dimension,
                        occurredAtMillis, detailId, kind));
        store.setDirty();
    }

    /** 玩家上线时补发此前离线期间积累的事故通知；机器已不在对应停机状态时跳过。 */
    public static void sendPending(ServerPlayer player) {
        GPAccidentNoticeStore store = get(player.serverLevel());
        List<Notice> notices = store.pending.remove(player.getUUID());
        if (notices == null || notices.isEmpty()) {
            return;
        }
        store.setDirty();
        long nowMillis = System.currentTimeMillis();
        HolderLookup.Provider registries = player.serverLevel().registryAccess();
        MinecraftServer server = player.getServer();
        for (Notice notice : notices) {
            if (server != null && !stillInAccidentState(server, notice)) {
                continue;
            }
            Component hostName = parseHostName(notice.hostNameJson(), registries);
            player.sendSystemMessage(createMessage(
                    hostName, BlockPos.of(notice.pos()), notice.dimension(),
                    notice.occurredAtMillis(), nowMillis,
                    notice.kind(), notice.detailId()));
        }
    }

    private static boolean stillInAccidentState(MinecraftServer server, Notice notice) {
        ResourceKey<net.minecraft.world.level.Level> levelKey = ResourceKey.create(
                Registries.DIMENSION, notice.dimension());
        ServerLevel level = server.getLevel(levelKey);
        if (level == null) {
            return false;
        }
        BlockPos pos = BlockPos.of(notice.pos());
        if (!level.isLoaded(pos)) {
            return true;
        }
        if (!(level.getBlockEntity(pos) instanceof AbstractGPHostBE host)) {
            return false;
        }
        return switch (notice.kind()) {
            case POWER_TRIP -> host.isStoppedForPowerTrip();
            case STRUCTURE_FAILURE -> host.isStoppedForBrokenStructure();
        };
    }

    /** 点击黄色「[显示详细信息]」后，向该玩家发送详情；仅限该条消息的收件人本人。 */
    public static boolean sendDetails(ServerPlayer player, UUID detailId) {
        GPAccidentNoticeStore store = get(player.serverLevel());
        StoredDetail stored = store.details.get(detailId);
        if (stored == null || stored.owner() == null
                || !stored.owner().equals(player.getUUID())) {
            return false;
        }
        for (Component line : createDetailMessages(stored.detail())) {
            player.sendSystemMessage(line);
        }
        return true;
    }

    /**
     * 构造一条跳电事故聊天消息：
     * 金色主机名 + 白色「在」 + 绿色下划线可点击坐标 + 白色「发生了一次」 +
     * 红色「跳电事故」 + 灰色时间 + 黄色「[显示详细信息]」。
     */
    public static Component createMessage(Component hostName, BlockPos pos,
                                          ResourceLocation dimension, long occurredAtMillis,
                                          long nowMillis, UUID detailId) {
        return createMessage(hostName, pos, dimension, occurredAtMillis,
                nowMillis, AccidentKind.POWER_TRIP, detailId);
    }

    public static Component createMessage(Component hostName, BlockPos pos,
                                          ResourceLocation dimension, long occurredAtMillis,
                                          long nowMillis, AccidentKind kind, UUID detailId) {
        Component name = hostName.copy().withStyle(ChatFormatting.GOLD);
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        String command = "/goldenparadigm highlight " + x + " " + y + " " + z
                + " " + dimension;
        Component coordinates = Component.literal("[" + x + ", " + y + ", " + z + "]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable(
                                        "message.goldenparadigm.host.power_trip.click"))));
        Component accident = kind.label().copy().withStyle(ChatFormatting.RED);
        long elapsedMillis = Math.max(0L, nowMillis - occurredAtMillis);
        int elapsedTicks = (int) Math.min(Integer.MAX_VALUE, elapsedMillis / 50L);
        Component ago = Component.translatable(
                "message.goldenparadigm.host.power_trip.ago",
                GPDurationFormat.format(elapsedTicks)).withStyle(ChatFormatting.GRAY);
        String detailCommand = "/goldenparadigm power_trip_details " + detailId;
        Component showDetails = Component.translatable(
                        "message.goldenparadigm.host.power_trip.show_details")
                .withStyle(style -> style
                        .withColor(ChatFormatting.YELLOW)
                        .withUnderlined(true)
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable(
                                        "message.goldenparadigm.host.power_trip.show_details.hover")))
                        .withClickEvent(new ClickEvent(
                                ClickEvent.Action.RUN_COMMAND, detailCommand)));
        return Component.translatable("message.goldenparadigm.host.power_trip",
                name, coordinates, accident, ago).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" "))
                .append(showDetails);
    }

    /** 详情点击后逐行发送的消息；结构失效事故会在首行附加结构诊断。 */
    public static List<Component> createDetailMessages(AccidentDetail detail) {
        List<Component> lines = new ArrayList<>();
        if (detail.structureLine() != null) {
            lines.add(detail.structureLine().copy().withStyle(ChatFormatting.WHITE));
        }
        if (detail.structureOnly()) {
            return lines;
        }
        lines.add(Component.translatable(
                "message.goldenparadigm.host.power_trip.details.id",
                gold(Component.literal(detail.recipeId()))).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(
                "message.goldenparadigm.host.power_trip.details.copies",
                gold(Component.literal(Integer.toString(detail.copies()))))
                .withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(
                "message.goldenparadigm.host.power_trip.details.power",
                gold(Component.literal(detail.powerText()))).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(
                "message.goldenparadigm.host.power_trip.details.energy",
                gold(Component.literal(detail.energyText()))).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(
                "message.goldenparadigm.host.power_trip.details.inputs",
                gold(formatLostInputs(detail.lostInputs()))).withStyle(ChatFormatting.WHITE));
        return lines;
    }

    private static Component formatLostInputs(List<GPRecipeStack> lostInputs) {
        if (lostInputs.isEmpty()) {
            return Component.translatable(
                    "message.goldenparadigm.host.power_trip.details.none");
        }
        MutableComponent result = Component.literal("");
        for (int index = 0; index < lostInputs.size(); index++) {
            if (index > 0) {
                result.append(Component.translatable(
                        "message.goldenparadigm.host.power_trip.details.separator")
                        .withStyle(ChatFormatting.GOLD));
            }
            GPRecipeStack stack = lostInputs.get(index);
            String amount = GPEnergyFormat.formatExpanded(stack.amount());
            Component name = stackName(stack).copy().withStyle(ChatFormatting.GOLD);
            MutableComponent entry = Component.literal("")
                    .append(name)
                    .append(Component.literal(" × " + amount));
            switch (stack.kind()) {
                case FLUID -> result.append(
                        entry.append(Component.literal(" mB")).withStyle(ChatFormatting.GOLD));
                case CHEMICAL -> result.append(Component.translatable(
                        "message.goldenparadigm.host.power_trip.details.chemical", entry)
                        .withStyle(ChatFormatting.GOLD));
                case ESSENTIA -> result.append(Component.translatable(
                        "message.goldenparadigm.host.power_trip.details.essentia", entry)
                        .withStyle(ChatFormatting.GOLD));
                default -> result.append(entry.withStyle(ChatFormatting.GOLD));
            }
        }
        return result;
    }

    private static Component stackName(GPRecipeStack stack) {
        return switch (stack.kind()) {
            case ITEM -> {
                var item = stack.toItemStack();
                yield item.isEmpty() ? Component.literal(stack.id().toString())
                        : item.getHoverName();
            }
            case FLUID -> {
                var fluid = stack.toFluidStack();
                yield fluid.isEmpty() ? Component.literal(stack.id().toString())
                        : fluid.getHoverName();
            }
            case CHEMICAL -> chemicalName(stack.id());
            case ESSENTIA -> {
                String tag = stack.essentiaTag();
                if (tag == null) {
                    yield Component.literal(stack.id().getPath());
                }
                try {
                    Component aspect = GPAspectName.of(tag);
                    yield aspect == null ? Component.literal(tag) : aspect;
                } catch (NoClassDefFoundError absent) {
                    yield Component.literal(tag);
                }
            }
            case AE -> Component.literal(stack.id().toString());
        };
    }

    private static Component chemicalName(ResourceLocation id) {
        try {
            var holder = mekanism.api.MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).orElse(null);
            if (holder != null) {
                return holder.value().getTextComponent();
            }
        } catch (NoClassDefFoundError | RuntimeException absent) {
            // Mekanism 不在场或 id 不可解析时退回路径。
        }
        return Component.literal(id.getPath());
    }

    private static Component gold(Component component) {
        return component.copy().withStyle(ChatFormatting.GOLD);
    }

    /** 用 GPEnergyFormat 格式化详情中的功率/电量；超大值走 BigInteger 分支。 */
    public static String formatDetailEnergy(BigInteger amount, String unit) {
        if (amount.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0
                && amount.compareTo(BigInteger.valueOf(Long.MIN_VALUE)) >= 0) {
            return GPEnergyFormat.formatExpandedWithUnit(amount.longValue(), unit);
        }
        return GPEnergyFormat.formatWithUnit(amount, unit);
    }

    private static AccidentKind parseKind(String raw) {
        try {
            return AccidentKind.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return AccidentKind.POWER_TRIP;
        }
    }

    private static Component parseHostName(String json, HolderLookup.Provider registries) {
        try {
            return Component.Serializer.fromJson(json, registries);
        } catch (RuntimeException exception) {
            return Component.literal(json);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        for (Map.Entry<UUID, List<Notice>> entry : this.pending.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            CompoundTag playerTag = new CompoundTag();
            playerTag.putString(KEY_PLAYER_UUID, entry.getKey().toString());
            ListTag notices = new ListTag();
            for (Notice notice : entry.getValue()) {
                CompoundTag noticeTag = new CompoundTag();
                noticeTag.putString(KEY_HOST_NAME, notice.hostNameJson());
                noticeTag.putLong(KEY_POS, notice.pos());
                noticeTag.putString(KEY_DIMENSION, notice.dimension().toString());
                noticeTag.putLong(KEY_OCCURRED_AT, notice.occurredAtMillis());
                noticeTag.putString(KEY_DETAIL_ID, notice.detailId().toString());
                noticeTag.putString(KEY_KIND, notice.kind().name());
                notices.add(noticeTag);
            }
            playerTag.put(KEY_NOTICES, notices);
            players.add(playerTag);
        }
        tag.put(KEY_PLAYERS, players);

        ListTag detailList = new ListTag();
        for (Map.Entry<UUID, StoredDetail> entry : this.details.entrySet()) {
            CompoundTag detailTag = new CompoundTag();
            detailTag.putString(KEY_DETAIL_ID, entry.getKey().toString());
            detailTag.putString(KEY_DETAIL_OWNER,
                    entry.getValue().owner() == null ? "" : entry.getValue().owner().toString());
            AccidentDetail detail = entry.getValue().detail();
            detailTag.putString(KEY_RECIPE_ID, detail.recipeId());
            detailTag.putInt(KEY_COPIES, detail.copies());
            detailTag.putString(KEY_POWER, detail.powerText());
            detailTag.putString(KEY_ENERGY, detail.energyText());
            GPRecipeRoll.write(detailTag, KEY_LOST_INPUTS, detail.lostInputs());
            if (detail.structureLine() != null) {
                String structureJson;
                try {
                    structureJson = Component.Serializer.toJson(
                            detail.structureLine(), registries);
                } catch (RuntimeException exception) {
                    structureJson = Component.Serializer.toJson(
                            Component.literal(detail.structureLine().getString()), registries);
                }
                detailTag.putString(KEY_STRUCTURE_LINE, structureJson);
            }
            detailTag.putBoolean(KEY_STRUCTURE_ONLY, detail.structureOnly());
            detailList.add(detailTag);
        }
        tag.put(KEY_DETAILS, detailList);

        ListTag ownerlessList = new ListTag();
        for (PendingOwnerless pending : this.pendingOwnerless) {
            CompoundTag pendingTag = new CompoundTag();
            pendingTag.putString(KEY_HOST_NAME, pending.hostNameJson);
            pendingTag.putLong(KEY_POS, pending.pos);
            pendingTag.putString(KEY_DIMENSION, pending.dimension.toString());
            pendingTag.putLong(KEY_OCCURRED_AT, pending.occurredAtMillis);
            pendingTag.putString(KEY_DETAIL_ID, pending.detailId.toString());
            pendingTag.putString(KEY_KIND, pending.kind.name());
            pendingTag.putLong(KEY_NEXT_ATTEMPT, pending.nextAttemptTick);
            ownerlessList.add(pendingTag);
        }
        tag.put(KEY_OWNERLESS, ownerlessList);
        return tag;
    }

    private static GPAccidentNoticeStore load(CompoundTag tag, HolderLookup.Provider registries) {
        GPAccidentNoticeStore store = new GPAccidentNoticeStore();
        ListTag players = tag.getList(KEY_PLAYERS, Tag.TAG_COMPOUND);
        for (int index = 0; index < players.size(); index++) {
            CompoundTag playerTag = players.getCompound(index);
            UUID owner;
            try {
                owner = UUID.fromString(playerTag.getString(KEY_PLAYER_UUID));
            } catch (RuntimeException exception) {
                continue;
            }
            List<Notice> notices = new ArrayList<>();
            ListTag noticeTags = playerTag.getList(KEY_NOTICES, Tag.TAG_COMPOUND);
            for (int noticeIndex = 0; noticeIndex < noticeTags.size(); noticeIndex++) {
                CompoundTag noticeTag = noticeTags.getCompound(noticeIndex);
                ResourceLocation dimension = ResourceLocation.tryParse(
                        noticeTag.getString(KEY_DIMENSION));
                UUID detailId;
                try {
                    detailId = UUID.fromString(noticeTag.getString(KEY_DETAIL_ID));
                } catch (RuntimeException exception) {
                    continue;
                }
                if (dimension == null) {
                    continue;
                }
                notices.add(new Notice(
                        noticeTag.getString(KEY_HOST_NAME),
                        noticeTag.getLong(KEY_POS),
                        dimension,
                        noticeTag.getLong(KEY_OCCURRED_AT),
                        detailId,
                        parseKind(noticeTag.getString(KEY_KIND))));
            }
            if (!notices.isEmpty()) {
                store.pending.put(owner, notices);
            }
        }

        ListTag detailList = tag.getList(KEY_DETAILS, Tag.TAG_COMPOUND);
        for (int index = 0; index < detailList.size(); index++) {
            CompoundTag detailTag = detailList.getCompound(index);
            UUID detailId;
            try {
                detailId = UUID.fromString(detailTag.getString(KEY_DETAIL_ID));
            } catch (RuntimeException exception) {
                continue;
            }
            String ownerRaw = detailTag.getString(KEY_DETAIL_OWNER);
            UUID owner;
            try {
                owner = ownerRaw.isEmpty() ? null : UUID.fromString(ownerRaw);
            } catch (RuntimeException exception) {
                continue;
            }
            List<GPRecipeStack> lost = GPRecipeRoll.read(detailTag, KEY_LOST_INPUTS);
            Component structureLine = null;
            String structureRaw = detailTag.getString(KEY_STRUCTURE_LINE);
            if (!structureRaw.isEmpty()) {
                try {
                    structureLine = Component.Serializer.fromJson(structureRaw, registries);
                } catch (RuntimeException exception) {
                    structureLine = Component.literal(structureRaw);
                }
            }
            store.details.put(detailId, new StoredDetail(owner, new AccidentDetail(
                    detailTag.getString(KEY_RECIPE_ID),
                    detailTag.getInt(KEY_COPIES),
                    detailTag.getString(KEY_POWER),
                    detailTag.getString(KEY_ENERGY),
                    lost == null ? List.of() : lost,
                    structureLine,
                    detailTag.getBoolean(KEY_STRUCTURE_ONLY))));
        }

        ListTag ownerlessList = tag.getList(KEY_OWNERLESS, Tag.TAG_COMPOUND);
        for (int index = 0; index < ownerlessList.size(); index++) {
            CompoundTag pendingTag = ownerlessList.getCompound(index);
            ResourceLocation dimension = ResourceLocation.tryParse(
                    pendingTag.getString(KEY_DIMENSION));
            UUID detailId;
            try {
                detailId = UUID.fromString(pendingTag.getString(KEY_DETAIL_ID));
            } catch (RuntimeException exception) {
                continue;
            }
            if (dimension == null) {
                continue;
            }
            store.pendingOwnerless.add(new PendingOwnerless(
                    pendingTag.getString(KEY_HOST_NAME),
                    pendingTag.getLong(KEY_POS),
                    dimension,
                    pendingTag.getLong(KEY_OCCURRED_AT),
                    detailId,
                    parseKind(pendingTag.getString(KEY_KIND)),
                    pendingTag.getLong(KEY_NEXT_ATTEMPT)));
        }
        return store;
    }

    /** 测试与调试：当前某个玩家的待发通知数量。 */
    public int pendingCount(@Nullable UUID owner) {
        List<Notice> list = owner == null ? null : this.pending.get(owner);
        return list == null ? 0 : list.size();
    }

    /** 测试与调试：当前尚未送达的无主通知数量。 */
    public int ownerlessPendingCount() {
        return this.pendingOwnerless.size();
    }
}
