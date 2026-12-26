package net.fodoth.skina.goldenparadigm.compat.jei.structure;

import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPJsonStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureSceneRenderer;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * JEI 的多方块结构页：只有一张“化学反釜结构”页，页内自己管理等级、换过的机壳、
 * 选中的格子与相机。
 *
 * <p>几何与 EMI 页完全相同（180×196：标题 12、场景 160×128、材料网格 54、底部滑条），
 * 因为两边共用 {@link GPStructureSceneRenderer} 与 {@link GPStructureModel}。</p>
 */
public final class GPStructureJeiRecipe {

    public static final int WIDTH = 180;
    public static final int TITLE_HEIGHT = 12;
    public static final int SCENE_WIDTH = 160;
    public static final int SCENE_HEIGHT = 128;
    public static final int GAP = 2;
    public static final int GRID_HEIGHT = 54;
    public static final int GRID_Y = TITLE_HEIGHT + SCENE_HEIGHT + GAP;
    public static final int HEIGHT = GRID_Y + GRID_HEIGHT;

    public static final int CANDIDATE_X = SCENE_WIDTH;
    public static final int CANDIDATE_WIDTH = 20;
    public static final int CANDIDATE_SECOND_WIDTH = 3 * (CANDIDATE_WIDTH - 2) - 2;
    public static final int CANDIDATE_SECOND_X = CANDIDATE_X - CANDIDATE_SECOND_WIDTH;
    public static final int CANDIDATE_ROW_HEIGHT = 18;
    public static final int CANDIDATE_SECOND_ROW_HEIGHT = 17;
    public static final int CANDIDATE_SECOND_COLUMNS = 3;
    public static final int CANDIDATE_SECOND_SLOT =
            (CANDIDATE_SECOND_WIDTH - 2) / CANDIDATE_SECOND_COLUMNS;

    public static final int SLIDER_X = 3 * 18 + 2 + 10 + 4;
    public static final int SLIDER_Y = GRID_Y;
    public static final int SLIDER_ROW_HEIGHT = 12;
    public static final int TIER_SLIDER_Y = SLIDER_Y + SLIDER_ROW_HEIGHT;
    public static final int SLIDER_WIDTH = WIDTH - SLIDER_X - 4;
    public static final int SLIDER_HEIGHT = 9;

    public static final int RESET_X = WIDTH - 16;
    public static final int RESET_Y = HEIGHT - 15;
    public static final int RESET_SIZE = 12;
    public static final int COPY_X = RESET_X - 4 - RESET_SIZE;
    public static final int COPY_Y = RESET_Y;

    public static final int MATERIAL_COLUMNS = 3;
    public static final int MATERIAL_ROWS = 3;
    public static final int MATERIAL_SLOT = 18;
    public static final int MATERIAL_SCROLLBAR_WIDTH = 10;

    private final GPStructurePageSource source;
    private final ResourceLocation id;
    private final GPStructureSceneRenderer.Camera camera =
            new GPStructureSceneRenderer.Camera();

    /** 每个等级下玩家换过的机壳/仓室；切等级与重开页面都要重新套上。 */
    private final Map<Integer, Map<BlockPos, Block>> casingEdits = new HashMap<>();

    private int tier = 1;
    private int tierCount = 1;
    /** 0 表示显示整个结构；1 起为从下往上的层号。 */
    private int layer;
    @Nullable
    private GPStructureModel model;
    @Nullable
    private BlockPos selected;
    private long ignoreClicksUntil;

    public GPStructureJeiRecipe(ResourceLocation id, ResourceLocation baseStructure,
                                ResourceLocation t2Structure, String titleKey) {
        this(new GPJsonStructurePageSource(id, baseStructure, t2Structure, titleKey, List.of()));
    }

    public GPStructureJeiRecipe(GPStructurePageSource source) {
        this.source = source;
        this.id = source.id();
    }

    public ResourceLocation id() {
        return this.id;
    }

    /** 结构文件已经加载时才创建页面，所以等级数在这里才定得下来。 */
    public int tierCount() {
        if (this.tierCount <= 1) {
            this.tierCount = this.source.tierCount();
        }
        return this.tierCount;
    }

    public List<ItemStack> catalysts() {
        return this.source.catalysts();
    }

    public ResourceLocation structureId() {
        return this.source.structureId();
    }

    public String titleKey() {
        return this.source.titleKey();
    }

    /** 当前等级下玩家换过的方块，供“拷贝至投影仪”读取。 */
    public Map<BlockPos, Block> currentEdits() {
        Map<BlockPos, Block> edits = this.casingEdits.get(this.tier);
        return edits == null ? Map.of() : Map.copyOf(edits);
    }

    /** 外部结构没有本模组的端口家族，候选栏平铺显示全部可选方块。 */
    public boolean flatCandidates() {
        return this.source.flatCandidates();
    }

    public int tier() {
        return this.tier;
    }

    public void setTier(int tier) {
        this.tier = Math.max(1, Math.min(tier, tierCount()));
        openPage();
    }

    public int layer() {
        return this.layer;
    }

    public int layerCount() {
        GPStructureModel current = model();
        return current == null ? 0 : current.height();
    }

    /** 切层只过滤可见格子，不清空相机；选中的格子可能不在这一层，统一清掉。 */
    public void setLayer(int layer) {
        this.layer = Math.max(0, Math.min(layer, layerCount()));
        GPStructureModel current = model();
        if (current != null) {
            current.setVisibleLayer(this.layer == 0 ? null : this.layer);
        }
        this.selected = null;
    }

    /**
     * 每次页面被创建时调用：按当前等级重建结构、套上这个等级保存过的改动，
     * 并复位视角、选中与点击冷却——与 EMI 的 {@code applyReset} 一致。
     */
    public void openPage() {
        this.model = buildModel(this.tier);
        this.camera.reset();
        this.selected = null;
        this.ignoreClicksUntil = Util.getMillis() + 200L;
    }

    /** 右下角重置：清掉所有等级的换块记录。 */
    public void resetEdits() {
        this.casingEdits.clear();
        openPage();
    }

    public GPStructureSceneRenderer.Camera camera() {
        return this.camera;
    }

    public Component title() {
        return Component.translatable(this.source.titleKey());
    }

    @Nullable
    public GPStructureModel model() {
        if (this.model == null) {
            this.model = buildModel(this.tier);
        }
        return this.model;
    }

    public List<GPStructureModel.Ingredient> ingredients() {
        GPStructureModel current = model();
        return current == null ? List.of() : current.ingredients();
    }

    @Nullable
    public BlockPos selected() {
        return this.selected;
    }

    public void select(@Nullable BlockPos pos) {
        this.selected = pos;
    }

    public List<ItemStack> candidates() {
        GPStructureModel current = model();
        return current == null || this.selected == null
                ? List.of()
                : current.candidatesAt(this.selected);
    }

    /**
     * 把选中格换成候选方块；不允许的替换会被模型拒绝。
     */
    public void replaceSelected(Block block) {
        BlockPos pos = this.selected;
        GPStructureModel current = model();
        if (pos == null || current == null || !current.replace(pos, block)) {
            return;
        }
        this.casingEdits.computeIfAbsent(this.tier, key -> new HashMap<>()).put(pos, block);
    }

    public boolean clicksIgnored() {
        return Util.getMillis() < this.ignoreClicksUntil;
    }

    private GPStructureModel buildModel(int tier) {
        GPStructureModel built = this.source.model(tier);
        Map<BlockPos, Block> edits = this.casingEdits.get(tier);
        if (built != null && edits != null) {
            edits.forEach(built::replace);
        }
        if (built != null) {
            this.layer = Math.max(0, Math.min(this.layer, built.height()));
            built.setVisibleLayer(this.layer == 0 ? null : this.layer);
        }
        return built;
    }
}
