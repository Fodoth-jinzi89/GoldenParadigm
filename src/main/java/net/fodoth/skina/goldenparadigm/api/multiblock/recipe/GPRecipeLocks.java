package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每台机器锁定的配方，以服务端最后一次发送的内容为准。
 *
 * <p>和 {@link GPRecipeProduct} 一样是纯数据：tooltip 只需要一个 id，这里存一份小缓存，
 * 客户端代码就不必去够可能根本不存在的方块实体。</p>
 */
public final class GPRecipeLocks {

    private static final Map<Long, ResourceLocation> LOCKS = new ConcurrentHashMap<>();

    private GPRecipeLocks() {
    }

    public static void put(long pos, ResourceLocation recipe) {
        LOCKS.put(pos, recipe);
    }

    public static void remove(long pos) {
        LOCKS.remove(pos);
    }

    /** {@code pos} 处锁定的配方；机器未锁定时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation get(long pos) {
        return LOCKS.get(pos);
    }

    /** 丢弃已不存在的机器的缓存 id。 */
    public static void clear(long pos) {
        LOCKS.remove(pos);
    }
}
