package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.world.inventory.ContainerData;

/**
 * 菜单的跟踪数值。
 *
 * <p>只有服务端从实体作答。客户端那份实体副本不能用于此——它只会被告知物品堆叠和字段文本，
 * 从不涉及流体或能量数量——所以服务端的数字由 {@link #set} 写入缓存，再由 {@link #get} 读回。</p>
 */
final class GPPortSyncedData implements ContainerData {

    private final AbstractGPPortMenu menu;

    private final int[] cache = new int[AbstractGPPortMenu.DATA_COUNT];

    GPPortSyncedData(AbstractGPPortMenu menu) {
        this.menu = menu;
    }

    @Override
    public int get(int index) {
        if (!this.menu.clientSide) {
            return switch (index) {
                case AbstractGPPortMenu.DATA_AMOUNT -> this.menu.filled();
                case AbstractGPPortMenu.DATA_CAPACITY -> this.menu.capacity();
                case AbstractGPPortMenu.DATA_RATE -> this.menu.inputRate();
                case AbstractGPPortMenu.DATA_SINGLE_CELL -> this.menu.isSingleCellMode() ? 1 : 0;
                case AbstractGPPortMenu.DATA_ACTIVE -> this.menu.isActivePort() ? 1 : 0;
                case AbstractGPPortMenu.DATA_ENERGY_CHANNEL -> this.menu.portJoinsEnergyChannel() ? 1 : 0;
                case AbstractGPPortMenu.DATA_CHANNEL_LOCKED -> this.menu.portChannelLocked() ? 1 : 0;
                default -> 0;
            };
        }
        return this.cache[index];
    }

    @Override
    public void set(int index, int value) {
        this.cache[index] = value;
    }

    @Override
    public int getCount() {
        return AbstractGPPortMenu.DATA_COUNT;
    }
}
