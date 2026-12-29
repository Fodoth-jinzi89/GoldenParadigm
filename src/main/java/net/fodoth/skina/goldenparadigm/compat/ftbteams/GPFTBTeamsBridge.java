package net.fodoth.skina.goldenparadigm.compat.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * FTB Teams 兼容桥。
 *
 * <p>没有装 FTB Teams 时这个类可以被安全加载；真正引用模组类型的部分是嵌套的
 * {@link Holder}，只在 {@link #isLoaded()} 为真时才会被解析。</p>
 */
public final class GPFTBTeamsBridge {

    private static final String MOD_ID = "ftbteams";

    private GPFTBTeamsBridge() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /** 返回与玩家同队、但不包含玩家自己的其它队伍成员；个人队或未装模组时为空。 */
    public static Set<UUID> otherTeamMembers(MinecraftServer server, UUID playerId) {
        if (!isLoaded() || server == null || playerId == null) {
            return Set.of();
        }
        try {
            return Holder.otherTeamMembers(server, playerId);
        } catch (RuntimeException | LinkageError unavailable) {
            return Set.of();
        }
    }

    private static final class Holder {

        private Holder() {
        }

        private static Set<UUID> otherTeamMembers(MinecraftServer server, UUID playerId) {
            if (!FTBTeamsAPI.api().isManagerLoaded()) {
                return Set.of();
            }
            TeamManager manager = FTBTeamsAPI.api().getManager();
            if (manager == null || manager.getServer() != server) {
                return Set.of();
            }
            Optional<Team> team = manager.getTeamForPlayerID(playerId);
            if (team.isEmpty()) {
                return Set.of();
            }
            Set<UUID> members = new LinkedHashSet<>(team.get().getMembers());
            members.remove(playerId);
            return members;
        }
    }
}
