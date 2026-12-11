package net.fodoth.skina.goldenparadigm.compat.emi.structure;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.GPReactionPagedGrid;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 多方块结构预览页（EMI）。
 *
 * <p>结构由本包自己的 {@link GPStructureScene} 用正交相机画进页面，不依赖任何场景库；标题、
 * 材料网格、候选栏与等级滑条各占固定位置，交互都在本页内完成。</p>
 */
public final class GPStructureEmiRecipe implements EmiRecipe {

    public static final int WIDTH = 180;
    public static final int TITLE_HEIGHT = 12;
    public static final int SCENE_WIDTH = 160;
    public static final int SCENE_HEIGHT = 128;
    public static final int GAP = 2;
    public static final int GRID_HEIGHT = 54;
    public static final int GRID_Y = TITLE_HEIGHT + SCENE_HEIGHT + GAP;
    public static final int HEIGHT = GRID_Y + GRID_HEIGHT;
    private static final int SLIDER_GAP = 4;

    @Nullable
    private static EmiRecipeCategory category;

    public static EmiRecipeCategory category() {
        if (category == null) {
            category = new EmiRecipeCategory(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "structure"),
                    EmiStack.of(icon()));
        }
        return category;
    }

    private final ResourceLocation id;
    private final ResourceLocation baseStructure;
    private final ResourceLocation t2Structure;
    private final String titleKey;
    private final ItemStack machine;
    private final int tierCount;
    private final GPStructureScene scene;
    private final GPStructureCandidateColumn candidates;
    private final GPStructureTierSlider slider;
    private GPReactionPagedGrid grid;

    private int tier = 1;
    /** 每个等级下玩家换过的机壳/仓室，页面复用后要重新套上。 */
    private final Map<Integer, Map<BlockPos, Block>> casingEdits = new HashMap<>();
    @Nullable
    private GPStructureModel model;
    @Nullable
    private BlockPos selectedPos;

    public GPStructureEmiRecipe(ResourceLocation id, ResourceLocation baseStructure,
                                ResourceLocation t2Structure, String titleKey,
                                ItemStack machine) {
        this.id = id;
        this.baseStructure = baseStructure;
        this.t2Structure = t2Structure;
        this.titleKey = titleKey;
        this.machine = machine.copy();
        this.tierCount = GPStructurePatterns.layout(t2Structure) != null ? 2 : 1;
        this.scene = new GPStructureScene(0, TITLE_HEIGHT, SCENE_WIDTH, SCENE_HEIGHT);
        this.candidates = new GPStructureCandidateColumn(SCENE_WIDTH, TITLE_HEIGHT, SCENE_HEIGHT);
        int sliderX = 3 * 18 + 2 + 10 + SLIDER_GAP;
        // 轨道顶端和左侧材料格的滑条顶端对齐：控件本身只有一条轨道那么高。
        this.slider = new GPStructureTierSlider(sliderX, GRID_Y,
                WIDTH - sliderX - 4, 9, this.tierCount);
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category();
    }

    @Override
    public @NotNull ResourceLocation getId() {
        return this.id;
    }

    @Override
    public int getDisplayWidth() {
        return WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return HEIGHT;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        List<EmiIngredient> stacks = new ArrayList<>();
        GPStructureModel current = model();
        if (current == null) {
            return stacks;
        }
        for (GPStructureModel.Ingredient ingredient : current.ingredients()) {
            stacks.add(EmiStack.of(ingredient.display().copyWithCount(ingredient.count())));
        }
        return stacks;
    }

    @Override
    public List<EmiStack> getOutputs() {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(DataComponents.CUSTOM_NAME, Component.translatable(this.titleKey));
        return List.of(EmiStack.of(paper));
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
        // 对着主机按 U 应当打开这张结构页；EMI 用催化剂索引这个查找。
        return List.of(EmiStack.of(this.machine));
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        applyReset();
        this.scene.onSelected((pos, face) -> {
            this.selectedPos = pos;
            GPStructureModel current = this.scene.model();
            this.candidates.setCandidates(current == null
                    ? List.of() : current.candidatesAt(pos));
        });
        this.candidates.onPick(block -> {
            if (this.selectedPos == null || !this.scene.replaceCell(this.selectedPos, block)) {
                return;
            }
            this.casingEdits.computeIfAbsent(this.tier, key -> new HashMap<>())
                    .put(this.selectedPos, block);
            this.model = this.scene.model();
            if (this.grid != null) {
                this.grid.setContents(ingredientsNow(), entries());
            }
        });

        widgets.add(new PaneFrame(0, TITLE_HEIGHT, SCENE_WIDTH, SCENE_HEIGHT));
        widgets.add(this.scene);
        this.candidates.attach(widgets);

        this.grid = new GPReactionPagedGrid(ingredientsNow(), entries(), 0, GRID_Y, null,
                widgets);
        widgets.add(this.grid);

        if (this.tierCount > 1) {
            this.slider.setTier(this.tier);
            this.slider.onChanged(value -> {
                this.tier = value;
                applyReset();
                refreshGrid();
            });
            widgets.add(this.slider);
        }

        widgets.add(new GPStructureResetButton(WIDTH - 16, HEIGHT - 15, () -> {
            this.casingEdits.clear();
            applyReset();
            refreshGrid();
        }));
    }

    /** 和切页同一个入口：重建模型、重置视角/选中/候选栏。 */
    private void applyReset() {
        this.model = buildModel(this.tier);
        this.scene.setModel(this.model, this.titleKey);
        this.selectedPos = null;
        this.candidates.clear();
    }

    private void refreshGrid() {
        if (this.grid != null) {
            this.grid.setContents(ingredientsNow(), entries());
        }
    }

    /** 重新生成结构并套上该等级保存过的机壳/仓室改动。 */
    private GPStructureModel buildModel(int tier) {
        GPStructureModel built = GPStructureModel.of(structureFor(tier));
        Map<BlockPos, Block> edits = this.casingEdits.get(tier);
        if (edits != null) {
            if (built != null) {
                edits.forEach(built::replace);
            }
        }
        return built;
    }

    private GPStructureModel model() {
        if (this.model == null) {
            this.model = buildModel(this.tier);
        }
        return this.model;
    }

    private ResourceLocation structureFor(int tier) {
        return tier <= 1 ? this.baseStructure : this.t2Structure;
    }

    private List<EmiIngredient> ingredientsNow() {
        List<EmiIngredient> stacks = new ArrayList<>();
        GPStructureModel current = this.scene.model();
        if (current != null) {
            for (GPStructureModel.Ingredient ingredient : current.ingredients()) {
                stacks.add(EmiStack.of(ingredient.display().copyWithCount(ingredient.count())));
            }
        }
        return stacks;
    }

    private List<GPRecipeStack> entries() {
        List<GPRecipeStack> entries = new ArrayList<>();
        GPStructureModel current = this.scene.model();
        if (current != null) {
            for (GPStructureModel.Ingredient ingredient : current.ingredients()) {
                entries.add(GPRecipeStack.item(ingredient.display().copyWithCount(
                        ingredient.count())));
            }
        }
        return entries;
    }

    public static ItemStack icon() {
        return new ItemStack(GPItems.BASIC_REACTOR_ITEM.get());
    }

    public static ItemStack catalyst() {
        return new ItemStack(GPItems.BASIC_REACTOR_ITEM.get());
    }

    /** 场景外框，和材料网格同一套双色。 */
    private static final class PaneFrame extends Widget {

        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private PaneFrame(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        @Override
        public Bounds getBounds() {
            return new Bounds(this.x, this.y, this.width, this.height);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY,
                           float delta) {
            int left = this.x;
            int top = this.y;
            int right = left + this.width;
            int bottom = top + this.height;
            graphics.fill(left, top, right, bottom, 0xFF8B8B8B);
            graphics.fill(left, top, right, top + 1, 0xFF373737);
            graphics.fill(left, bottom - 1, right, bottom, 0xFF373737);
            graphics.fill(left, top, left + 1, bottom, 0xFF373737);
            graphics.fill(right - 1, top, right, bottom, 0xFF373737);
        }
    }
}
