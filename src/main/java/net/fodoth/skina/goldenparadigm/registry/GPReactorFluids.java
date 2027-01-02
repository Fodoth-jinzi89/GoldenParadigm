package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;

/** 化学反应釜流体：FluidType 与 Fluid 各有自己的注册表，液体方块与桶挂到 {@link GPBlocks} / {@link GPItems}。 */
public final class GPReactorFluids {

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, GoldenParadigm.MODID);

    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, GoldenParadigm.MODID);

    public static final DeferredRegister.Blocks BLOCKS = GPBlocks.BLOCKS;

    public static final DeferredRegister.Items ITEMS = GPItems.ITEMS;

    private static final Map<GPReactorMaterial, DeferredHolder<FluidType, FluidType>> FLUID_TYPE_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    private static final Map<GPReactorMaterial, DeferredHolder<Fluid, BaseFlowingFluid.Source>> STILL_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    private static final Map<GPReactorMaterial, DeferredHolder<Fluid, BaseFlowingFluid.Flowing>> FLOWING_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    private static final Map<GPReactorMaterial, DeferredHolder<Block, LiquidBlock>> BLOCK_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    private static final Map<GPReactorMaterial, DeferredHolder<Item, BucketItem>> BUCKET_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    static {
        for (GPReactorMaterial material : GPReactorMaterial.values()) {
            if (material.hasFluid()) {
                registerMaterial(material);
            }
        }
    }

    private GPReactorFluids() {
    }

    public static DeferredHolder<FluidType, FluidType> fluidType(GPReactorMaterial material) {
        return FLUID_TYPE_BY_MATERIAL.get(material);
    }

    public static DeferredHolder<Item, BucketItem> bucket(GPReactorMaterial material) {
        return BUCKET_BY_MATERIAL.get(material);
    }

    public static Collection<DeferredHolder<Item, BucketItem>> buckets() {
        return BUCKET_BY_MATERIAL.values();
    }

    /** 方块与桶已由 {@link GPBlocks} / {@link GPItems} 注册，这里只挂流体类型与流体本身。 */
    public static void register(IEventBus eventBus) {
        FLUID_TYPES.register(eventBus);
        FLUIDS.register(eventBus);
    }

    private static void registerMaterial(GPReactorMaterial material) {
        FLUID_TYPE_BY_MATERIAL.put(material, FLUID_TYPES.register(material.id(),
                () -> new FluidType(FluidType.Properties.create()
                        .density(900)
                        .viscosity(1400)
                        .temperature(300))));

        STILL_BY_MATERIAL.put(material, FLUIDS.register(material.id(),
                () -> new BaseFlowingFluid.Source(properties(material))));

        FLOWING_BY_MATERIAL.put(material, FLUIDS.register("flowing_" + material.id(),
                () -> new BaseFlowingFluid.Flowing(properties(material))));

        BLOCK_BY_MATERIAL.put(material, BLOCKS.register(material.id(),
                () -> new LiquidBlock(STILL_BY_MATERIAL.get(material).get(), blockProperties())));

        BUCKET_BY_MATERIAL.put(material, ITEMS.register(material.bucketId(),
                () -> new BucketItem(
                        STILL_BY_MATERIAL.get(material).get(),
                        new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)
                )));
    }

    private static BaseFlowingFluid.Properties properties(GPReactorMaterial material) {
        return new BaseFlowingFluid.Properties(
                FLUID_TYPE_BY_MATERIAL.get(material),
                STILL_BY_MATERIAL.get(material),
                FLOWING_BY_MATERIAL.get(material)
        )
                .block(BLOCK_BY_MATERIAL.get(material))
                .bucket(BUCKET_BY_MATERIAL.get(material));
    }

    private static BlockBehaviour.Properties blockProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .replaceable()
                .noCollission()
                .strength(100.0F)
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()
                .sound(SoundType.EMPTY);
    }
}
