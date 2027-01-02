package net.fodoth.skina.goldenparadigm.registry;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

/** 化学反应釜固体物品：全部挂在 {@link GPItems#ITEMS} 上。 */
public final class GPReactorItems {

    public static final DeferredRegister.Items ITEMS = GPItems.ITEMS;

    private static final Map<GPReactorSolid, DeferredHolder<Item, Item>> ITEM_BY_SOLID =
            new EnumMap<>(GPReactorSolid.class);

    static {
        for (GPReactorSolid solid : GPReactorSolid.values()) {
            ITEM_BY_SOLID.put(solid, ITEMS.register(solid.id(), () -> new Item(new Item.Properties())));
        }
    }

    private GPReactorItems() {
    }

    /** 触发类初始化：静态块里向 {@link GPItems#ITEMS} 注册的物品必须赶在注册事件之前。 */
    public static void init() {
    }

    public static DeferredHolder<Item, Item> item(GPReactorSolid solid) {
        return ITEM_BY_SOLID.get(solid);
    }

    public static GPReactorSolid solidFor(Item item) {
        for (GPReactorSolid solid : GPReactorSolid.values()) {
            DeferredHolder<Item, Item> holder = ITEM_BY_SOLID.get(solid);
            if (holder != null && holder.get() == item) {
                return solid;
            }
        }
        return null;
    }
}
