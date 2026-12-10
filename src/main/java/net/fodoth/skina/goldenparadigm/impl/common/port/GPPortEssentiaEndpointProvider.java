package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortStorages;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.api.essentia.EssentiaEndpointProviders;
import thaumicenergistics.api.essentia.IEssentiaEndpointProvider;
import thaumicenergistics.api.storage.AspectStack;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * 让 Thaumic Energistics 的样板供应器能把要素直接推进源质端口。
 *
 * <p>端点优先于 {@code IEssentiaTransport}，且不看 {@code accessSide}，
 * 所以 AE 不带方向推送时也不会落到「卡在供应器里」那条路上。</p>
 */
public final class GPPortEssentiaEndpointProvider implements IEssentiaEndpointProvider {

    private static final GPPortEssentiaEndpointProvider INSTANCE =
            new GPPortEssentiaEndpointProvider();

    private GPPortEssentiaEndpointProvider() {
    }

    /** 在所有注册完成后挂进 TE 的端点表。 */
    public static void register(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            EssentiaEndpointProviders.register(INSTANCE);
            GoldenParadigm.LOGGER.info("[GP] registered essentia endpoint provider for source ports");
        });
    }

    @Override
    public boolean owns(BlockEntity blockEntity) {
        return blockEntity instanceof AbstractGPPortBE port && port.kind() == GPPortKind.ESSENTIA;
    }

    @Override
    public List<AspectStack> contents(BlockEntity blockEntity, @Nullable Direction side) {
        Object storage = storageOf(blockEntity);
        if (storage == null) {
            return List.of();
        }
        List<AspectStack> stacks = new ArrayList<>();
        for (ResourceLocation aspect : GPPortStorages.essentiaAspects(storage)) {
            long amount = GPPortStorages.essentiaAmount(storage, aspect);
            if (amount > 0) {
                stacks.add(new AspectStack(aspect, amount));
            }
        }
        return stacks;
    }

    @Override
    public AspectStack extract(BlockEntity blockEntity, ResourceLocation aspect, int amount,
                               @Nullable Direction side) {
        Object storage = storageOf(blockEntity);
        if (storage == null || amount <= 0) {
            return null;
        }
        long taken = GPPortStorages.takeEssentia(storage, aspect, amount);
        return taken <= 0 ? null : new AspectStack(aspect, taken);
    }

    @Override
    public int insert(BlockEntity blockEntity, ResourceLocation aspect, int amount,
                      @Nullable Direction side) {
        Object storage = storageOf(blockEntity);
        if (storage == null || amount <= 0) {
            return 0;
        }
        if (Aspect.getAspect(aspect.getPath()) == null) {
            GoldenParadigm.LOGGER.warn("[GP] essentia insert rejected: unknown aspect {}", aspect);
            return 0;
        }
        return (int) Math.max(0, GPPortStorages.addEssentia(storage, aspect, amount));
    }

    @Nullable
    private static Object storageOf(BlockEntity blockEntity) {
        if (!(blockEntity instanceof AbstractGPPortBE port) || port.kind() != GPPortKind.ESSENTIA) {
            return null;
        }
        return port.essentiaStorage();
    }
}
