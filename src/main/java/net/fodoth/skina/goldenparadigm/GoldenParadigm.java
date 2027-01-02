package net.fodoth.skina.goldenparadigm;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBookReloadListener;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureReloadListener;

import com.mojang.logging.LogUtils;
import net.fodoth.skina.goldenparadigm.compat.mekanism.GPReactorChemicals;
import net.fodoth.skina.goldenparadigm.config.GPConfigScreen;
import net.fodoth.skina.goldenparadigm.config.GPConfigState;
import net.fodoth.skina.goldenparadigm.config.GPClientConfig;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.config.GPServerConfig;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPCreativeTabs;
import net.fodoth.skina.goldenparadigm.registry.GPCraftsmenItems;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.fodoth.skina.goldenparadigm.registry.GPReactorFluids;
import net.fodoth.skina.goldenparadigm.registry.GPReactorItems;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeSerializers;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortAmounts;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortStorages;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPAe2AmountFormatter;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortCapabilities;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortEssentiaEndpointProvider;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortStorageBackendImpl;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

@Mod(GoldenParadigm.MODID)
public class GoldenParadigm {

    public static final String MODID = "goldenparadigm";

    public static final Logger LOGGER = LogUtils.getLogger();

    public GoldenParadigm(IEventBus modEventBus, ModContainer container) {
        // 可选 mod 的端口存储与数量格式化由实现侧提供，api 只留中立接口。
        // 在这里、任何端口方块实体被创建之前装好；两者都只是替换一个引用，重复安装无副作用。
        GPPortStorages.installBackend(new GPPortStorageBackendImpl());
        GPPortAmounts.installFormatter(new GPAe2AmountFormatter());

        container.registerConfig(ModConfig.Type.COMMON, GPMultiblockConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, GPClientConfig.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, GPServerConfig.SPEC);
        if (FMLEnvironment.dist.isClient()
                && ModList.get().isLoaded("cloth_config")) {
            IConfigScreenFactory factory =
                    (mod, parent) -> GPConfigScreen.create(parent);
            ModLoadingContext.get().registerExtensionPoint(
                    IConfigScreenFactory.class,
                    () -> factory);
        }

        // 各类型只保留一个 DeferredRegister；具体条目由各注册类自己声明并挂到它上面。
        GPBlocks.register(modEventBus);
        GPItems.register(modEventBus);
        // 批量物品注册写在静态块里，这里显式触发初始化，保证赶在注册事件之前。
        GPReactorItems.init();
        GPCraftsmenItems.init();
        GPReactorFluids.register(modEventBus);
        if (ModList.get().isLoaded("mekanism")) {
            LOGGER.info("Detected mekanism, registering the reactor chemicals");
            GPReactorChemicals.register(modEventBus);
        }
        GPBlockEntities.register(modEventBus);
        GPCreativeTabs.register(modEventBus);
        GPMenus.register(modEventBus);
        GPRecipeSerializers.register(modEventBus);
        GPRecipeTypes.register(modEventBus);

        // 端口能力注册，以及给配置状态打上「已就绪」标记。

        modEventBus.addListener(GPPortCapabilities::register);
        modEventBus.addListener((FMLCommonSetupEvent event) ->
                GPConfigState.setReady());

        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
                event.addListener(new GPStructureReloadListener()));
        if (FMLEnvironment.dist.isClient()) {
            modEventBus.addListener(GoldenParadigm::registerClientReloadListeners);
        }

        // ThE 端点只在装了模组时注册；类本身用到的 ThE 类型在缺失时不会被解析。
        if (ModList.get().isLoaded("thaumicenergistics")) {
            modEventBus.addListener(
                    GPPortEssentiaEndpointProvider::register);
        }

        GPBlocks.logSummary();
        LOGGER.info("GoldenParadigm loaded");
    }

    private static void registerClientReloadListeners(
            RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new GPStructureReloadListener());
        event.registerReloadListener(new GPNovelBookReloadListener());
    }
}
