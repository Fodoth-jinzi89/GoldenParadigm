package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPBasicChemicalReactorBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPCoalGeneratorBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPAdvancedChemicalReactorBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPPortAssemblyBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPShellFactoryBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPVacuumCoolerBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortBlockEntity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 全部方块实体类型注册；具体类型由各机器/端口的 register 挂到同一个 {@link #BLOCK_ENTITIES} 上。 */
public final class GPBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GoldenParadigm.MODID);

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPBasicChemicalReactorBE>>
            BASIC_REACTOR = BLOCK_ENTITIES.register("chemical_plant_controller",
                    () -> BlockEntityType.Builder.of(GPBasicChemicalReactorBE::new,
                            GPBlocks.BASIC_REACTOR.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPAdvancedChemicalReactorBlockBE>>
            ADVANCED_REACTOR = BLOCK_ENTITIES.register("advanced_chemical_plant_controller",
                    () -> BlockEntityType.Builder.of(GPAdvancedChemicalReactorBlockBE::new,
                            GPBlocks.ADVANCED_REACTOR.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPVacuumCoolerBlockBE>>
            VACUUM_COOLER = BLOCK_ENTITIES.register("vacuum_cooler_controller",
                    () -> BlockEntityType.Builder.of(GPVacuumCoolerBlockBE::new,
                            GPBlocks.VACUUM_COOLER.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPShellFactoryBlockBE>>
            SHELL_FACTORY = BLOCK_ENTITIES.register("shell_factory_controller",
                    () -> BlockEntityType.Builder.of(GPShellFactoryBlockBE::new,
                            GPBlocks.SHELL_FACTORY.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPPortAssemblyBlockBE>>
            PORT_ASSEMBLY = BLOCK_ENTITIES.register("port_assembly_controller",
                    () -> BlockEntityType.Builder.of(GPPortAssemblyBlockBE::new,
                            GPBlocks.PORT_ASSEMBLY.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPCoalGeneratorBlockBE>>
            COAL_GENERATOR = BLOCK_ENTITIES.register("coal_generator_controller",
                    () -> BlockEntityType.Builder.of(GPCoalGeneratorBlockBE::new,
                            GPBlocks.COAL_GENERATOR.get()).build(null));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPPortBlockEntity>>
            PORT = BLOCK_ENTITIES.register("gt_port",
                    () -> BlockEntityType.Builder.of(GPPortBlockEntity::new,
                            GPBlocks.PORT_BLOCKS.values().stream()
                                    .flatMap(modes -> modes.values().stream())
                                    .flatMap(tiers -> tiers.values().stream())
                                    .map(DeferredHolder::get)
                                    .toArray(net.minecraft.world.level.block.Block[]::new))
                            .build(null));

    private GPBlockEntities() {
    }

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
    }
}
