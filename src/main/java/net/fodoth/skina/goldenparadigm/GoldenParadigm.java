package net.fodoth.skina.goldenparadigm;

import com.mojang.logging.LogUtils;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.GPBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPatterns;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolerMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortCapabilities;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortMenu;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

@Mod(GoldenParadigm.MODID)
public class GoldenParadigm {

    public static final String MODID = "goldenparadigm";

    public static final Logger LOGGER = LogUtils.getLogger();

    public GoldenParadigm(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, GPMultiblockConfig.SPEC);
        if (FMLEnvironment.dist.isClient()
                && net.neoforged.fml.ModList.get().isLoaded("cloth_config")) {
            net.neoforged.neoforge.client.gui.IConfigScreenFactory factory =
                    (mod, parent) -> net.fodoth.skina.goldenparadigm.config
                            .GPConfigScreen.create(parent);
            net.neoforged.fml.ModLoadingContext.get().registerExtensionPoint(
                    net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                    () -> factory);
        }

        GPMultiblockBlocks.register(modEventBus);
        GPBlocks.register(modEventBus);
        GPReactorMultiblock.register(modEventBus);
        GPAdvancedReactorMultiblock.register(modEventBus);
        GPVacuumCoolerMultiblock.register(modEventBus);
        GPPortMenu.MENU_TYPES.register(modEventBus);
        GPChemicalReactionRecipes.register(modEventBus);

        modEventBus.addListener(GPPortCapabilities::register);
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                net.fodoth.skina.goldenparadigm.config.GPConfigState.setReady());

        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
                event.addListener(new MultiblockPatterns.ReloadListener()));
        if (FMLEnvironment.dist.isClient()) {
            modEventBus.addListener(GoldenParadigm::registerClientReloadListeners);
        }

        // TE 端点只在装了模组时注册；类本身用到的 TE 类型在缺失时不会被解析。
        if (net.neoforged.fml.ModList.get().isLoaded("thaumicenergistics")) {
            modEventBus.addListener(
                    net.fodoth.skina.goldenparadigm.multiblock.port.compat
                            .GPPortEssentiaEndpointProvider::register);
        }

        GPMultiblockBlocks.logSummary();
        LOGGER.info("GoldenParadigm loaded");
    }

    private static void registerClientReloadListeners(
            net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new MultiblockPatterns.ReloadListener());
    }
}
