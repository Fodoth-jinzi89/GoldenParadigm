package net.fodoth.skina.goldenparadigm.compat.jade;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

import java.math.BigInteger;

/**
 * 把反应釜的实时状态送到客户端，供 Jade 面板绘制。
 *
 * <p>Jade 在客户端读 tooltip，而运行中的配方只在服务端存在。这里把状态、频道、进度、能量与
 * 待投递产物写进回包，客户端就不需要碰机器本身。</p>
 *
 * <p>只送面板会显示的东西，且只在有意义时送：空闲机器不会带上频道或产物，tooltip 保持简短。</p>
 */
public final class GPReactorJadeProvider implements IServerDataProvider<BlockAccessor> {

    static final String ROOT = "GoldenParadigmReactor";

    static final String STATUS = "Status";
    static final String CHANNEL = "Channel";
    static final String HAS_CHANNEL = "HasChannel";
    static final String PROGRESS = "Progress";
    static final String LENGTH = "Length";
    static final String ENERGY = "Energy";
    static final String CAPACITY = "Capacity";
    static final String RATE = "Rate";
    static final String ENERGY_TIER = "EnergyTier";
    static final String STRUCTURE_TIER = "StructureTier";
    static final String FLAGS = "Flags";
    static final String POWER = "Power";
    static final String REFUSED_COST = "RefusedCost";
    static final String FUEL = "Fuel";
    static final String FUEL_MAX = "FuelMax";
    static final String PRODUCTS = "Products";
    static final String PRODUCT_KIND = "Kind";
    static final String KIND_ITEM = "item";
    static final String KIND_FLUID = "fluid";
    static final String KIND_NAMED = "named";
    static final String PRODUCT_REAL_KIND = "RealKind";
    static final String PRODUCT_ID = "Id";
    static final String PRODUCT_COUNT = "Count";

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "chemical_reactor");
    }

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof AbstractGPHostBE machine)) {
            return;
        }

        CompoundTag root = new CompoundTag();
        root.putString(STATUS, machine.getStatus().name());
        root.putInt(PROGRESS, machine.getRecipeProgress());
        root.putInt(LENGTH, machine.getRecipeLength());
        root.putInt(ENERGY, machine.storedEnergy());
        root.putInt(CAPACITY, machine.energyCapacity());
        root.putInt(RATE, machine.getInputEnergyRate());
        root.putLong(POWER, clampPower(machine.activePowerDraw()));
        root.putInt(ENERGY_TIER, machine.effectiveEnergyTier());
        root.putInt(STRUCTURE_TIER, machine.structureTier());
        root.putInt(FLAGS, machine.getStateFlags());
        root.putInt(REFUSED_COST, machine.refusedCost());
        long fuel = machine.fuelBuffer();
        long fuelTotal = machine.fuelBufferTotal();
        if (fuel > 0L || fuelTotal > 0L) {
            root.putLong(FUEL, fuel);
            root.putLong(FUEL_MAX, fuelTotal);
        }

        Integer channel = machine.activeChannel();
        if (channel != null) {
            root.putBoolean(HAS_CHANNEL, true);
            root.putInt(CHANNEL, channel);
        }

        ListTag products = new ListTag();
        for (GPRecipeStack stack : machine.activeProducts()) {
            CompoundTag entry = new CompoundTag();
            boolean listed = true;
            switch (stack.kind()) {
                case ITEM -> {
                    ItemStack item = stack.toItemStack();
                    if (item.isEmpty()) {
                        listed = false;
                        break;
                    }
                    entry.putString(PRODUCT_KIND, KIND_ITEM);
                    entry.putString(PRODUCT_ID,
                            BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
                    entry.putLong(PRODUCT_COUNT, item.getCount());
                }
                case FLUID -> {
                    entry.putString(PRODUCT_KIND, KIND_FLUID);
                    entry.putString(PRODUCT_ID, stack.id().toString());
                    entry.putLong(PRODUCT_COUNT, stack.amount());
                }
                default -> {
                    entry.putString(PRODUCT_KIND, KIND_NAMED);
                    entry.putString(PRODUCT_REAL_KIND, stack.kind().name());
                    entry.putString(PRODUCT_ID, stack.id().toString());
                    entry.putLong(PRODUCT_COUNT, stack.amount());
                }
            }
            if (listed) {
                products.add(entry);
            }
        }
        root.put(PRODUCTS, products);

        tag.put(ROOT, root);
    }

    /** 把并行合成的账单压进 long，饱和而不回绕。 */
    private static long clampPower(BigInteger value) {
        if (value.compareTo(LONG_MAX) >= 0) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, value.longValue());
    }

    private static final BigInteger LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE);
}
