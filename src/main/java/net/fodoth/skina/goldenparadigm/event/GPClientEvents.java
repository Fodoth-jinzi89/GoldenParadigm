package net.fodoth.skina.goldenparadigm.event;
import net.fodoth.skina.goldenparadigm.compat.ftblibrary.client.GPNovelFtbCompat;
import net.fodoth.skina.goldenparadigm.impl.client.gui.port.GPPortScreens;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.fodoth.skina.goldenparadigm.impl.client.keybind.GPKeyMappings;
import net.fodoth.skina.goldenparadigm.impl.client.tool.GPJizhiStaffHistory;
import net.fodoth.skina.goldenparadigm.impl.client.tool.GPJizhiStaffPreview;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.GPClientHighlightHook;
import net.fodoth.skina.goldenparadigm.network.packet.C2SOpenJizhiStaffPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetToolMarkPacket;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.client.ctm.CTCasingBehaviour;
import net.fodoth.skina.goldenparadigm.impl.client.ctm.CTCasingRegistry;
import net.fodoth.skina.goldenparadigm.impl.client.ctm.CTModel;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPAdvancedReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPBasicChemicalReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPCoalGeneratorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPPortAssemblyScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPShellFactoryScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPStructureHighlight;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPVacuumCoolerScreen;
import net.fodoth.skina.goldenparadigm.impl.client.chemical.GPCraftsmenClientExtensions;
import net.fodoth.skina.goldenparadigm.impl.client.chemical.GPReactorClientExtensions;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.config.GPClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** 客户端界面注册、灰度贴图染色与连接模型包装。 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPClientEvents {

    private static final int CONTROL_CIRCUIT_BASE_TINT = 0xFFC9C9C9;
    private static final int CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT = 0xFF90CCF8;
    private static final int CONTROL_CIRCUIT_PARALLEL_1_TINT = 0xFF74CD80;
    /** 4× 并行与 1× 同属并行一族，共用绿色。 */
    private static final int CONTROL_CIRCUIT_PARALLEL_4X_TINT = CONTROL_CIRCUIT_PARALLEL_1_TINT;

    /** 模型 tint index 0 是电压环。 */
    private static final int TINT_RING = 0;

    private GPClientEvents() {
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        NeoForge.EVENT_BUS.addListener(GPClientEvents::onClientChatReceived);
        event.enqueueWork(() -> {
            GPNovelFtbCompat.install();
            GPClientHighlightHook.install(GPStructureHighlight::highlightAndLookAt);
        });
    }

    @SubscribeEvent
    public static void onRenderStaffPreview(RenderLevelStageEvent event) {
        GPJizhiStaffPreview.render(event);
        GPStructureHighlight.render(event);
    }

    /** 客户端事故消息接收开关：服务端仍照常发送，客户端只决定是否显示。 */
    public static void onClientChatReceived(ClientChatReceivedEvent.System event) {
        if (GPClientConfig.receiveMachineAccidentMessages()) {
            return;
        }
        if (isMachineAccidentMessage(event.getMessage())) {
            event.setCanceled(true);
        }
    }

    private static boolean isMachineAccidentMessage(Component component) {
        if (component.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().startsWith(
                "message.goldenparadigm.host.power_trip")) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (isMachineAccidentMessage(sibling)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(GPKeyMappings.TOGGLE_TOOL_MODE);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (GPKeyMappings.TOGGLE_TOOL_MODE.consumeClick()) {
            if (minecraft.player == null || minecraft.screen != null) {
                continue;
            }
            ItemStack mainHand = minecraft.player.getMainHandItem();
            if (mainHand.is(GPItems.JIZHI_STAFF.get())) {
                PacketDistributor.sendToServer(new C2SOpenJizhiStaffPacket(false));
                continue;
            }
            ItemStack offHand = minecraft.player.getOffhandItem();
            if (offHand.is(GPItems.JIZHI_STAFF.get())) {
                PacketDistributor.sendToServer(new C2SOpenJizhiStaffPacket(true));
            }
        }
    }

    /** 手持建筑手杖时，原版选择方块键（中键）把准星所指方块设为放置对象。 */
    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null || minecraft.level == null) {
            return;
        }
        ItemStack mainHand = minecraft.player.getMainHandItem();
        boolean mainStaff = mainHand.is(GPItems.JIZHI_STAFF.get());
        ItemStack offHand = minecraft.player.getOffhandItem();
        boolean offStaff = !mainStaff && offHand.is(GPItems.JIZHI_STAFF.get());
        if (!mainStaff && !offStaff) {
            return;
        }
        while (minecraft.options.keyPickItem.consumeClick()) {
            if (!(minecraft.hitResult instanceof BlockHitResult hit)
                    || hit.getType() != HitResult.Type.BLOCK) {
                continue;
            }
            BlockState state = minecraft.level.getBlockState(hit.getBlockPos());
            Item item = state.getBlock().asItem();
            if (!(item instanceof BlockItem)) {
                continue;
            }
            ItemStack staff = mainStaff ? mainHand : offHand;
            GPJizhiStaffItem.setMarkedItem(staff, item);
            GPJizhiStaffHistory.record(item);
            PacketDistributor.sendToServer(new C2SSetToolMarkPacket(
                    BuiltInRegistries.ITEM.getKey(item), offStaff));
            minecraft.player.displayClientMessage(
                    Component.translatable("message.goldenparadigm.jizhi_staff.selected")
                            .withStyle(ChatFormatting.WHITE)
                            .append(Component.translatable(item.getDescriptionId())
                                    .withStyle(ChatFormatting.YELLOW)),
                    false);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide) {
            return;
        }
        ItemStack staff = event.getItemStack();
        if (!staff.is(GPItems.JIZHI_STAFF.get())
                || !GPJizhiStaffItem.effectiveSecondaryUse(event.getEntity(), staff)) {
            return;
        }
        event.setCanceled(true);
        PacketDistributor.sendToServer(new C2SOpenJizhiStaffPacket(
                event.getHand() == InteractionHand.OFF_HAND));
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GPMenus.BASIC_REACTOR.get(), GPBasicChemicalReactorScreen::new);
        event.register(GPMenus.ADVANCED_REACTOR.get(), GPAdvancedReactorScreen::new);
        event.register(GPMenus.VACUUM_COOLER.get(), GPVacuumCoolerScreen::new);
        event.register(GPMenus.SHELL_FACTORY.get(), GPShellFactoryScreen::new);
        event.register(GPMenus.PORT_ASSEMBLY.get(), GPPortAssemblyScreen::new);
        event.register(GPMenus.COAL_GENERATOR.get(), GPCoalGeneratorScreen::new);
        event.register(GPMenus.PORT.get(), GPPortScreens::create);
        event.register(GPMenus.JIZHI_STAFF.get(), GPJizhiStaffScreen::new);
    }

    /**
     * 电压环的染色值。
     *
     * <p>MAX 返回白色：它的环是自带颜色的动画贴图，染色会把它压暗并把某一瞬间的光谱
     * 烘进网格里（网格只建一次）。{@code fixedColour} 正好就是那个平的白色。</p>
     */
    private static int tintOf(GPPortTier tier) {
        return 0xFF000000 | tier.colours().fixedColour();
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_BASE_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_BASE.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_1_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_PARALLEL_1.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_4X_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_PARALLEL_4X.get());

        // 每个端口物品各注册一次，颜色是它自己等级的常量，不是每帧查表。
        GPItems.PORT_ITEMS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, item) -> event.register(
                                (stack, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                item.get()))));

        // 化学反应釜的桶与固体粉末、工匠物品的塑料染色。
        GPReactorClientExtensions.registerItemColors(event);
        GPCraftsmenClientExtensions.registerItemColors(event);
    }

    /** 化学反应釜流体的客户端贴图与染色（贴图复用 Mekanism 液体）。 */
    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        GPReactorClientExtensions.register(event);
    }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        GPBlocks.PORT_BLOCKS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, block) -> event.register(
                                (state, level, pos, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                block.get()))));
    }

    /**
     * 方块贴图集拼合完成后，解析所有连接图纸。
     *
     * <p>选在这里而不是「第一次用到时」解析，是为了让资源重载如实生效：只有贴图集能把一个贴图 id 变成
     * 精灵，而按上一套材质包建好的条目会把那套精灵一直留到本次会话结束。</p>
     */
    @SubscribeEvent
    public static void onStitched(TextureAtlasStitchedEvent event) {
        if (event.getAtlas().location() != InventoryMenu.BLOCK_ATLAS) {
            return;
        }
        CTCasingRegistry.rebuild(event.getAtlas());
    }

    /**
     * 模型烘焙完成后，把所有连接方块的模型包进 {@link CTModel}。
     *
     * <p>方块 id 集合来自注册表，所以新机壳只要注册就会被包装——它的 id 不会出现在这里。</p>
     *
     * <p>模型键是「方块 id + 状态」（{@code goldenparadigm:shell_pp#}），判断依据就是那个方块 id。
     * 不能用模型自己的名字：一个 blockstate 可能指向被许多无关方块共用的 {@code cube_all} 模型。</p>
     *
     * <p>也不要靠向模型索取贴图来辨认：此刻贴图集还没拼好，其它模组包装过的模型在被问到粒子贴图时
     * 会直接抛异常。</p>
     */
    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Set<ResourceLocation> blocks = CTCasingRegistry.casingBlockIds();
        if (blocks.isEmpty()) {
            return;
        }

        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        // 每个模型实例只包一层。同一个方块会按状态出现很多次，一个端口可能有几十个状态却共用同一个
        // 模型；逐条包装等于在同一个模型上叠几十层一模一样的壳，白花力气。
        Map<BakedModel, CTModel> wrappers = new IdentityHashMap<>();
        // 先收集再统一写回：遍历过程中不能修改这张表。
        Map<ModelResourceLocation, BakedModel> replacements = new HashMap<>();
        int wrapped = 0;
        int created = 0;
        for (Map.Entry<ModelResourceLocation, BakedModel> entry : models.entrySet()) {
            if (!blocks.contains(entry.getKey().id())) {
                continue;
            }
            if (entry.getValue() instanceof CTModel) {
                continue;
            }
            CTModel wrapper = wrappers.get(entry.getValue());
            if (wrapper == null) {
                wrapper = new CTModel(entry.getValue(), CTCasingBehaviour.INSTANCE);
                wrappers.put(entry.getValue(), wrapper);
                created++;
            }
            replacements.put(entry.getKey(), wrapper);
            wrapped++;
        }
        models.putAll(replacements);

        if (wrapped > 0) {
            GoldenParadigm.LOGGER.info("[GP-CTM] wrapped {} model entry/entries in {} wrapper(s)", wrapped, created);
        }
    }
}
