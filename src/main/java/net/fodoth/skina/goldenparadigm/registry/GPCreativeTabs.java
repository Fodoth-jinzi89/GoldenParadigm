package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** 全部创造栏注册。 */
public final class GPCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GoldenParadigm.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm"))
                    .icon(() -> new ItemStack(GPItems.CASING_ITEMS.get("shell_pp").get()))
                    // 通用仓只给结构页的替换列表当占位用，不摆进创造栏；
                    // 主机、仓室、组件各有自己的一栏。
                    .displayItems((parameters, output) -> {
                        GPItems.CASING_ITEMS.forEach((id, item) -> {
                            if (!id.startsWith("port_placeholder_")) {
                                output.accept(item.get());
                            }
                        });
                        output.accept(GPItems.COIL_COPPER_ITEM.get());
                        output.accept(GPItems.AIRSTONE_FIRM_ITEM.get());
                        output.accept(GPItems.AIRSTONE_ITEM.get());
                        output.accept(GPItems.AIRSTONE_FRAGILE_ITEM.get());
                        output.accept(GPItems.STEPSTONE_FIRM_ITEM.get());
                        output.accept(GPItems.STEPSTONE_ITEM.get());
                        output.accept(GPItems.STEPSTONE_FRAGILE_ITEM.get());
                    })
                    .build());

    /** 多方块主机单独一栏，免得和机壳、端口混在一起。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MACHINE_TAB =
            TABS.register("machines",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.machines"))
                            .icon(() -> new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.BASIC_REACTOR_ITEM.get());
                                output.accept(GPItems.ADVANCED_REACTOR_ITEM.get());
                                output.accept(GPItems.VACUUM_COOLER_ITEM.get());
                                output.accept(GPItems.SHELL_FACTORY_ITEM.get());
                                output.accept(GPItems.PORT_ASSEMBLY_ITEM.get());
                                output.accept(GPItems.COAL_GENERATOR_ITEM.get());
                            })
                            .build());

    /** 仓室（端口）单独一栏：按种类、方向、等级排列，读起来就是一张阶梯表。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PORT_TAB =
            TABS.register("ports",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.ports"))
                            .icon(() -> new ItemStack(GPItems.PORT_ITEMS
                                    .get(GPPortKind.ITEM)
                                    .get(GPPortMode.INPUT)
                                    .get(GPPortTier.LV)
                                    .get()))
                            .displayItems((parameters, output) ->
                                    GPItems.PORT_ITEMS.values().forEach(modes ->
                                            modes.values().forEach(tiers ->
                                                    tiers.values().forEach(
                                                            item -> output.accept(item.get())))))
                            .build());

    /** 组件与控件单独一栏：机壳、仓室、主机之外的零碎部件。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> COMPONENT_TAB =
            TABS.register("components",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.components"))
                            .icon(() -> new ItemStack(
                                    GPItems.CONTROL_CIRCUIT_PARALLEL_1.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.CONTROL_CIRCUIT_BASE.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_PARALLEL_1.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_PARALLEL_4X.get());
                            })
                            .build());

    /** 材料单独一栏：锭、粉这类基础材料。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MATERIAL_TAB =
            TABS.register("materials",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.materials"))
                            .icon(() -> new ItemStack(GPItems.WINDREST_JADE_INGOT.get()))
                            .displayItems((parameters, output) ->
                                    output.accept(GPItems.WINDREST_JADE_INGOT.get()))
                            .build());

    /** 工具单独一栏：投影仪这类不参与机器结构的物品。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TOOL_TAB =
            TABS.register("tools",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.tools"))
                            .icon(() -> new ItemStack(GPItems.PROJECTOR.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.PROJECTOR.get());
                                output.accept(GPItems.JIZHI_STAFF.get());
                                output.accept(GPItems.novelBook(GPItems.NOVEL_MIDNIGHT_DOG_ID, 1));
                                output.accept(GPItems.novelBook(GPItems.NOVEL_TIANZHONG_ID, 2));
                            })
                            .build());

    /** 化学反应釜：五个瓶色各自成组，之后是其余固体与全部桶。 */
    /** 红瓶：催化剂。 */
    private static final List<GPReactorSolid> RED_BOTTLE = List.of(
            GPReactorSolid.ZIEGLER_NATTA_CATALYST,
            GPReactorSolid.METALLOCENE_CATALYST,
            GPReactorSolid.METHYLALUMINOXANE,
            GPReactorSolid.ZIRCONOCENE_DICHLORIDE,
            GPReactorSolid.ZIRCONIUM_TETRACHLORIDE,
            GPReactorSolid.PALLADIUM_ACETATE,
            GPReactorSolid.TETRAKIS_TRIPHENYLPHOSPHINE_PALLADIUM,
            GPReactorSolid.ORGANOPHOSPHINE_LIGAND,
            GPReactorSolid.ALUMINUM_TRICHLORIDE,
            GPReactorSolid.DIBUTYLTIN_DILAURATE,
            GPReactorSolid.SULFURIC_ACID_ION_EXCHANGE_RESIN,
            GPReactorSolid.POTASSIUM_PERSULFATE,
            GPReactorSolid.CUPROUS_CHLORIDE);

    /** 黄瓶：光刻胶与环对苯撑（带光环）。 */
    private static final List<GPReactorSolid> YELLOW_BOTTLE = List.of(
            GPReactorSolid.G_I_LINE_PHOTORESIST,
            GPReactorSolid.ISOPRENE_CROSSLINKED_PHOTORESIST,
            GPReactorSolid.KRF_PHOTORESIST,
            GPReactorSolid.NANO_ACTIVATED_PARTICLES,
            GPReactorSolid.CYCLOPARAPHENYLENE_8);

    /** 蓝瓶：单质。 */
    private static final List<GPReactorSolid> BLUE_BOTTLE = List.of(
            GPReactorSolid.PALLADIUM_POWDER,
            GPReactorSolid.IODINE,
            GPReactorSolid.POTASSIUM,
            GPReactorSolid.SODIUM,
            GPReactorSolid.PHOSPHORUS,
            GPReactorSolid.ZIRCONIUM_POWDER,
            GPReactorSolid.CARBON,
            GPReactorSolid.CHROMIUM_POWDER);

    /** 紫瓶：聚合物塑料。 */
    private static final List<GPReactorSolid> PURPLE_BOTTLE = List.of(
            GPReactorSolid.LDPE, GPReactorSolid.LLDPE, GPReactorSolid.UHMWPE,
            GPReactorSolid.IPP, GPReactorSolid.SPP, GPReactorSolid.RCPP,
            GPReactorSolid.PVC, GPReactorSolid.POLYSTYRENE, GPReactorSolid.SPS,
            GPReactorSolid.HIPS, GPReactorSolid.ABS, GPReactorSolid.PC,
            GPReactorSolid.PC_ABS_ALLOY, GPReactorSolid.PSU, GPReactorSolid.PPO_PPE,
            GPReactorSolid.PPE_HIPS_ALLOY, GPReactorSolid.POM, GPReactorSolid.PTFE,
            GPReactorSolid.PET, GPReactorSolid.PBT, GPReactorSolid.PPS,
            GPReactorSolid.PVAC, GPReactorSolid.PVA, GPReactorSolid.PAN,
            GPReactorSolid.KEVLAR, GPReactorSolid.NYLON_66, GPReactorSolid.NYLON_6,
            GPReactorSolid.PEEK, GPReactorSolid.PPESK, GPReactorSolid.PI,
            GPReactorSolid.PBO, GPReactorSolid.PBI, GPReactorSolid.PLA,
            GPReactorSolid.POLYALGINIC_ACID, GPReactorSolid.PHENOLIC_RESIN,
            GPReactorSolid.EPOXY_RESIN, GPReactorSolid.PU,
            GPReactorSolid.PMS, GPReactorSolid.PHOST);

    /** 绿瓶：橡胶。 */
    private static final List<GPReactorSolid> GREEN_BOTTLE = List.of(
            GPReactorSolid.BUTADIENE_RUBBER_BLACK, GPReactorSolid.BUTADIENE_RUBBER_WHITE,
            GPReactorSolid.NATURAL_RUBBER_BLACK, GPReactorSolid.NATURAL_RUBBER_WHITE,
            GPReactorSolid.ISOPRENE_RUBBER_BLACK, GPReactorSolid.ISOPRENE_RUBBER_WHITE,
            GPReactorSolid.BUTYL_RUBBER_BLACK, GPReactorSolid.BUTYL_RUBBER_WHITE,
            GPReactorSolid.SOLUTION_SBR_BLACK, GPReactorSolid.SOLUTION_SBR_WHITE,
            GPReactorSolid.EPR_BLACK, GPReactorSolid.EPR_WHITE,
            GPReactorSolid.EPDM_BLACK, GPReactorSolid.EPDM_WHITE,
            GPReactorSolid.EMULSION_SBR_BLACK, GPReactorSolid.EMULSION_SBR_WHITE,
            GPReactorSolid.NBR_BLACK, GPReactorSolid.NBR_WHITE,
            GPReactorSolid.SILICONE_RUBBER);

    /** 已经按瓶色单独排布的固体，普通瓶一栏会跳过它们。 */
    private static final Set<GPReactorSolid> STYLED = styledSolids();

    private static Set<GPReactorSolid> styledSolids() {
        Set<GPReactorSolid> all = EnumSet.noneOf(GPReactorSolid.class);
        all.addAll(RED_BOTTLE);
        all.addAll(YELLOW_BOTTLE);
        all.addAll(BLUE_BOTTLE);
        all.addAll(GREEN_BOTTLE);
        all.addAll(PURPLE_BOTTLE);
        return all;
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> REACTORS_TAB =
            TABS.register("reactors", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm.reactors"))
                    .icon(() -> new ItemStack(GPReactorItems.item(GPReactorSolid.CYCLOPARAPHENYLENE_8).get()))
                    .displayItems((parameters, output) -> {
                        acceptSolids(output, RED_BOTTLE);
                        acceptSolids(output, YELLOW_BOTTLE);
                        acceptSolids(output, BLUE_BOTTLE);
                        acceptSolids(output, PURPLE_BOTTLE);
                        acceptSolids(output, GREEN_BOTTLE);
                        for (GPReactorSolid solid : GPReactorSolid.values()) {
                            if (!STYLED.contains(solid)) {
                                output.accept(GPReactorItems.item(solid).get());
                            }
                        }
                        for (GPReactorMaterial material : GPReactorMaterial.values()) {
                            if (material.hasFluid()) {
                                output.accept(GPReactorFluids.bucket(material).get());
                            }
                        }
                    })
                    .build());

    private static void acceptSolids(CreativeModeTab.Output output, List<GPReactorSolid> solids) {
        for (GPReactorSolid solid : solids) {
            output.accept(GPReactorItems.item(solid).get());
        }
    }

    /** 高分子材料（工匠物品）：装了 Mekanism 时在前面插入 3 个 HDPE 物品与 HDPE 粒。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CRAFTSMEN_TAB =
            TABS.register("craftsmen", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm.craftsmen"))
                    .icon(() -> new ItemStack(GPCraftsmenItems.LDPE_PLATE.get()))
                    .displayItems((parameters, output) -> {
                        if (ModList.get().isLoaded("mekanism")) {
                            acceptExternal(output, "mekanism:hdpe_sheet");
                            acceptExternal(output, "mekanism:hdpe_stick");
                            acceptExternal(output, "mekanism:hdpe_pellet");
                            output.accept(GPCraftsmenItems.HDPE_NUGGET.get());
                        }
                        output.accept(GPCraftsmenItems.LDPE_PLATE.get());
                        output.accept(GPCraftsmenItems.LDPE_ROD.get());
                        output.accept(GPCraftsmenItems.LDPE_BALL.get());
                        output.accept(GPCraftsmenItems.LDPE_NUGGET.get());
                        output.accept(GPCraftsmenItems.LLDPE_PLATE.get());
                        output.accept(GPCraftsmenItems.LLDPE_ROD.get());
                        output.accept(GPCraftsmenItems.LLDPE_BALL.get());
                        output.accept(GPCraftsmenItems.LLDPE_NUGGET.get());
                        output.accept(GPCraftsmenItems.UHMWPE_PLATE.get());
                        output.accept(GPCraftsmenItems.UHMWPE_ROD.get());
                        output.accept(GPCraftsmenItems.UHMWPE_FIBER.get());
                        output.accept(GPCraftsmenItems.UHMWPE_BALL.get());
                        output.accept(GPCraftsmenItems.UHMWPE_NUGGET.get());
                        output.accept(GPCraftsmenItems.IPP_PLATE.get());
                        output.accept(GPCraftsmenItems.IPP_ROD.get());
                        output.accept(GPCraftsmenItems.IPP_BALL.get());
                        output.accept(GPCraftsmenItems.IPP_NUGGET.get());
                        output.accept(GPCraftsmenItems.SPP_PLATE.get());
                        output.accept(GPCraftsmenItems.SPP_ROD.get());
                        output.accept(GPCraftsmenItems.SPP_FIBER.get());
                        output.accept(GPCraftsmenItems.SPP_BALL.get());
                        output.accept(GPCraftsmenItems.SPP_NUGGET.get());
                        output.accept(GPCraftsmenItems.RCPP_PLATE.get());
                        output.accept(GPCraftsmenItems.RCPP_ROD.get());
                        output.accept(GPCraftsmenItems.RCPP_BALL.get());
                        output.accept(GPCraftsmenItems.RCPP_NUGGET.get());
                        output.accept(GPCraftsmenItems.PVC_PLATE.get());
                        output.accept(GPCraftsmenItems.PVC_ROD.get());
                        output.accept(GPCraftsmenItems.PVC_FIBER.get());
                        output.accept(GPCraftsmenItems.PVC_BALL.get());
                        output.accept(GPCraftsmenItems.PVC_NUGGET.get());
                        output.accept(GPCraftsmenItems.POLYSTYRENE_PLATE.get());
                        output.accept(GPCraftsmenItems.POLYSTYRENE_ROD.get());
                        output.accept(GPCraftsmenItems.POLYSTYRENE_BALL.get());
                        output.accept(GPCraftsmenItems.POLYSTYRENE_NUGGET.get());
                        output.accept(GPCraftsmenItems.SPS_PLATE.get());
                        output.accept(GPCraftsmenItems.SPS_ROD.get());
                        output.accept(GPCraftsmenItems.SPS_BALL.get());
                        output.accept(GPCraftsmenItems.SPS_NUGGET.get());
                        output.accept(GPCraftsmenItems.HIPS_PLATE.get());
                        output.accept(GPCraftsmenItems.HIPS_ROD.get());
                        output.accept(GPCraftsmenItems.HIPS_BALL.get());
                        output.accept(GPCraftsmenItems.HIPS_NUGGET.get());
                        output.accept(GPCraftsmenItems.ABS_PLATE.get());
                        output.accept(GPCraftsmenItems.ABS_ROD.get());
                        output.accept(GPCraftsmenItems.ABS_BALL.get());
                        output.accept(GPCraftsmenItems.ABS_NUGGET.get());
                        output.accept(GPCraftsmenItems.PC_PLATE.get());
                        output.accept(GPCraftsmenItems.PC_ROD.get());
                        output.accept(GPCraftsmenItems.PC_BALL.get());
                        output.accept(GPCraftsmenItems.PC_NUGGET.get());
                        output.accept(GPCraftsmenItems.PC_ABS_ALLOY_PLATE.get());
                        output.accept(GPCraftsmenItems.PC_ABS_ALLOY_ROD.get());
                        output.accept(GPCraftsmenItems.PC_ABS_ALLOY_BALL.get());
                        output.accept(GPCraftsmenItems.PC_ABS_ALLOY_NUGGET.get());
                        output.accept(GPCraftsmenItems.PSU_PLATE.get());
                        output.accept(GPCraftsmenItems.PSU_ROD.get());
                        output.accept(GPCraftsmenItems.PSU_BALL.get());
                        output.accept(GPCraftsmenItems.PSU_NUGGET.get());
                        output.accept(GPCraftsmenItems.PPO_PPE_PLATE.get());
                        output.accept(GPCraftsmenItems.PPO_PPE_ROD.get());
                        output.accept(GPCraftsmenItems.PPO_PPE_BALL.get());
                        output.accept(GPCraftsmenItems.PPO_PPE_NUGGET.get());
                        output.accept(GPCraftsmenItems.PPE_HIPS_ALLOY_PLATE.get());
                        output.accept(GPCraftsmenItems.PPE_HIPS_ALLOY_ROD.get());
                        output.accept(GPCraftsmenItems.PPE_HIPS_ALLOY_BALL.get());
                        output.accept(GPCraftsmenItems.PPE_HIPS_ALLOY_NUGGET.get());
                        output.accept(GPCraftsmenItems.POM_PLATE.get());
                        output.accept(GPCraftsmenItems.POM_ROD.get());
                        output.accept(GPCraftsmenItems.POM_BALL.get());
                        output.accept(GPCraftsmenItems.POM_NUGGET.get());
                        output.accept(GPCraftsmenItems.PTFE_PLATE.get());
                        output.accept(GPCraftsmenItems.PTFE_ROD.get());
                        output.accept(GPCraftsmenItems.PTFE_BALL.get());
                        output.accept(GPCraftsmenItems.PTFE_NUGGET.get());
                        output.accept(GPCraftsmenItems.PET_PLATE.get());
                        output.accept(GPCraftsmenItems.PET_ROD.get());
                        output.accept(GPCraftsmenItems.PET_FIBER.get());
                        output.accept(GPCraftsmenItems.PET_BALL.get());
                        output.accept(GPCraftsmenItems.PET_NUGGET.get());
                        output.accept(GPCraftsmenItems.PBT_PLATE.get());
                        output.accept(GPCraftsmenItems.PBT_ROD.get());
                        output.accept(GPCraftsmenItems.PBT_BALL.get());
                        output.accept(GPCraftsmenItems.PBT_NUGGET.get());
                        output.accept(GPCraftsmenItems.PPS_PLATE.get());
                        output.accept(GPCraftsmenItems.PPS_ROD.get());
                        output.accept(GPCraftsmenItems.PPS_FIBER.get());
                        output.accept(GPCraftsmenItems.PPS_BALL.get());
                        output.accept(GPCraftsmenItems.PPS_NUGGET.get());
                        output.accept(GPCraftsmenItems.PVAC_PLATE.get());
                        output.accept(GPCraftsmenItems.PVAC_ROD.get());
                        output.accept(GPCraftsmenItems.PVAC_BALL.get());
                        output.accept(GPCraftsmenItems.PVAC_NUGGET.get());
                        output.accept(GPCraftsmenItems.PVA_PLATE.get());
                        output.accept(GPCraftsmenItems.PVA_ROD.get());
                        output.accept(GPCraftsmenItems.PVA_FIBER.get());
                        output.accept(GPCraftsmenItems.PVA_BALL.get());
                        output.accept(GPCraftsmenItems.PVA_NUGGET.get());
                        output.accept(GPCraftsmenItems.PAN_PLATE.get());
                        output.accept(GPCraftsmenItems.PAN_ROD.get());
                        output.accept(GPCraftsmenItems.PAN_FIBER.get());
                        output.accept(GPCraftsmenItems.PAN_BALL.get());
                        output.accept(GPCraftsmenItems.PAN_NUGGET.get());
                        output.accept(GPCraftsmenItems.KEVLAR_PLATE.get());
                        output.accept(GPCraftsmenItems.KEVLAR_ROD.get());
                        output.accept(GPCraftsmenItems.KEVLAR_FIBER.get());
                        output.accept(GPCraftsmenItems.KEVLAR_BALL.get());
                        output.accept(GPCraftsmenItems.KEVLAR_NUGGET.get());
                        output.accept(GPCraftsmenItems.NYLON_66_PLATE.get());
                        output.accept(GPCraftsmenItems.NYLON_66_ROD.get());
                        output.accept(GPCraftsmenItems.NYLON_66_FIBER.get());
                        output.accept(GPCraftsmenItems.NYLON_66_BALL.get());
                        output.accept(GPCraftsmenItems.NYLON_66_NUGGET.get());
                        output.accept(GPCraftsmenItems.NYLON_6_PLATE.get());
                        output.accept(GPCraftsmenItems.NYLON_6_ROD.get());
                        output.accept(GPCraftsmenItems.NYLON_6_FIBER.get());
                        output.accept(GPCraftsmenItems.NYLON_6_BALL.get());
                        output.accept(GPCraftsmenItems.NYLON_6_NUGGET.get());
                        output.accept(GPCraftsmenItems.PEEK_PLATE.get());
                        output.accept(GPCraftsmenItems.PEEK_ROD.get());
                        output.accept(GPCraftsmenItems.PEEK_BALL.get());
                        output.accept(GPCraftsmenItems.PEEK_NUGGET.get());
                        output.accept(GPCraftsmenItems.PPESK_PLATE.get());
                        output.accept(GPCraftsmenItems.PPESK_ROD.get());
                        output.accept(GPCraftsmenItems.PPESK_BALL.get());
                        output.accept(GPCraftsmenItems.PPESK_NUGGET.get());
                        output.accept(GPCraftsmenItems.PI_PLATE.get());
                        output.accept(GPCraftsmenItems.PI_ROD.get());
                        output.accept(GPCraftsmenItems.PI_FIBER.get());
                        output.accept(GPCraftsmenItems.PI_BALL.get());
                        output.accept(GPCraftsmenItems.PI_NUGGET.get());
                        output.accept(GPCraftsmenItems.PBO_PLATE.get());
                        output.accept(GPCraftsmenItems.PBO_ROD.get());
                        output.accept(GPCraftsmenItems.PBO_FIBER.get());
                        output.accept(GPCraftsmenItems.PBO_BALL.get());
                        output.accept(GPCraftsmenItems.PBO_NUGGET.get());
                        output.accept(GPCraftsmenItems.PBI_PLATE.get());
                        output.accept(GPCraftsmenItems.PBI_ROD.get());
                        output.accept(GPCraftsmenItems.PBI_FIBER.get());
                        output.accept(GPCraftsmenItems.PBI_BALL.get());
                        output.accept(GPCraftsmenItems.PBI_NUGGET.get());
                        output.accept(GPCraftsmenItems.PLA_PLATE.get());
                        output.accept(GPCraftsmenItems.PLA_ROD.get());
                        output.accept(GPCraftsmenItems.PLA_BALL.get());
                        output.accept(GPCraftsmenItems.PLA_NUGGET.get());
                        output.accept(GPCraftsmenItems.POLYALGINIC_ACID_PLATE.get());
                        output.accept(GPCraftsmenItems.POLYALGINIC_ACID_ROD.get());
                        output.accept(GPCraftsmenItems.POLYALGINIC_ACID_BALL.get());
                        output.accept(GPCraftsmenItems.POLYALGINIC_ACID_NUGGET.get());
                        output.accept(GPCraftsmenItems.PHENOLIC_RESIN_PLATE.get());
                        output.accept(GPCraftsmenItems.PHENOLIC_RESIN_ROD.get());
                        output.accept(GPCraftsmenItems.PHENOLIC_RESIN_BALL.get());
                        output.accept(GPCraftsmenItems.PHENOLIC_RESIN_NUGGET.get());
                        output.accept(GPCraftsmenItems.EPOXY_RESIN_PLATE.get());
                        output.accept(GPCraftsmenItems.EPOXY_RESIN_ROD.get());
                        output.accept(GPCraftsmenItems.EPOXY_RESIN_BALL.get());
                        output.accept(GPCraftsmenItems.EPOXY_RESIN_NUGGET.get());
                        output.accept(GPCraftsmenItems.PU_PLATE.get());
                        output.accept(GPCraftsmenItems.PU_ROD.get());
                        output.accept(GPCraftsmenItems.PU_FIBER.get());
                        output.accept(GPCraftsmenItems.PU_BALL.get());
                        output.accept(GPCraftsmenItems.PU_NUGGET.get());
                        output.accept(GPCraftsmenItems.PMS_PLATE.get());
                        output.accept(GPCraftsmenItems.PMS_ROD.get());
                        output.accept(GPCraftsmenItems.PMS_BALL.get());
                        output.accept(GPCraftsmenItems.PMS_NUGGET.get());
                        output.accept(GPCraftsmenItems.PHOST_PLATE.get());
                        output.accept(GPCraftsmenItems.PHOST_ROD.get());
                        output.accept(GPCraftsmenItems.PHOST_BALL.get());
                        output.accept(GPCraftsmenItems.PHOST_NUGGET.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.BUTADIENE_RUBBER_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.NATURAL_RUBBER_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.ISOPRENE_RUBBER_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.BUTYL_RUBBER_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.SOLUTION_SBR_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.EPR_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.EPR_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.EPR_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.EPR_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.EPR_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.EPR_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.EPR_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.EPR_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.EPDM_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.EPDM_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.EPDM_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.EPDM_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.EPDM_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.EPDM_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.EPDM_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.EPDM_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.EMULSION_SBR_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.NBR_BLACK_PLATE.get());
                        output.accept(GPCraftsmenItems.NBR_BLACK_ROD.get());
                        output.accept(GPCraftsmenItems.NBR_BLACK_BALL.get());
                        output.accept(GPCraftsmenItems.NBR_BLACK_NUGGET.get());
                        output.accept(GPCraftsmenItems.NBR_WHITE_PLATE.get());
                        output.accept(GPCraftsmenItems.NBR_WHITE_ROD.get());
                        output.accept(GPCraftsmenItems.NBR_WHITE_BALL.get());
                        output.accept(GPCraftsmenItems.NBR_WHITE_NUGGET.get());
                        output.accept(GPCraftsmenItems.SILICONE_RUBBER_PLATE.get());
                        output.accept(GPCraftsmenItems.SILICONE_RUBBER_ROD.get());
                        output.accept(GPCraftsmenItems.SILICONE_RUBBER_BALL.get());
                        output.accept(GPCraftsmenItems.SILICONE_RUBBER_NUGGET.get());
                    })
                    .build());

    private static void acceptExternal(CreativeModeTab.Output output, String id) {
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id))
                .ifPresent(item -> output.accept(item));
    }

    private GPCreativeTabs() {
    }

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
    }
}
