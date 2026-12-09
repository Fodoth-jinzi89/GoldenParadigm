package net.fodoth.skina.goldenparadigm.multiblock;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.ctm.CTTypes;
import net.fodoth.skina.goldenparadigm.multiblock.block.ShellBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks and items, and the creative tab that shows them. */
public final class GPBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GoldenParadigm.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GoldenParadigm.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GoldenParadigm.MODID);

    /**
     * Polypropylene casing.
     *
     * <p>The id drives the art: {@code shell_pp} draws {@code block/shell_pp} and finds its connected
     * sheet at {@code block/shell_pp_ctm}. Implementing {@link net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock}
     * is the whole registration — the model wrapper and the atlas resolution both discover the block
     * from the registry, so no list has to be kept in step.</p>
     */
    public static final DeferredBlock<ShellBlock> SHELL_PP = BLOCKS.register("shell_pp",
            () -> new ShellBlock(casingProperties(), CTTypes.OMNIDIRECTIONAL));

    public static final DeferredItem<BlockItem> SHELL_PP_ITEM =
            ITEMS.registerSimpleBlockItem("shell_pp", SHELL_PP);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm"))
                    .icon(() -> new ItemStack(SHELL_PP_ITEM.get()))
                    .displayItems((parameters, output) -> output.accept(SHELL_PP_ITEM.get()))
                    .build());

    private GPBlocks() {
    }

    private static BlockBehaviour.Properties casingProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_GRAY)
                .strength(3.0F, 6.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.STONE);
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
