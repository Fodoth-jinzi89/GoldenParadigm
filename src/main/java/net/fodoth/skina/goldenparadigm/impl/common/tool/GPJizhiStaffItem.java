package net.fodoth.skina.goldenparadigm.impl.common.tool;

import net.fodoth.skina.goldenparadigm.util.GPItemPickupUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 金集志的建筑手杖：类似 Mekanism 下界合金镐尖斧的多功能工具。
 *
 * <p>数值沿用下界合金镐尖斧：下界合金挖掘等级、9.0 挖掘速度、6.0 基础攻击伤害与 -2.4 攻速，
 * 可同时开采斧、镐、锹三类方块；耐久为无限，右键功能留空。标记的放置对象保存在物品的
 * {@code CUSTOM_DATA} 中。</p>
 */
public class GPJizhiStaffItem extends DiggerItem {

    private static final TagKey<Block> MINEABLE_WITH_PAXEL =
            BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "mineable/paxel"));

    private static final Set<ItemAbility> DIG_ACTIONS = Set.of(
            ItemAbilities.PICKAXE_DIG,
            ItemAbilities.SHOVEL_DIG,
            ItemAbilities.AXE_DIG);

    private static final String MARK_ITEM_TAG = "MarkItem";

    /** 手杖上四个可切换按钮对应的状态。 */
    public enum Toggle {
        AIR("AirMode"),
        MULTI("MultiMode"),
        DESTROY("DestroyMode"),
        SNEAK_INVERT("SneakInvert");

        private final String key;

        Toggle(String key) {
            this.key = key;
        }
    }

    public static Item.Properties createProperties() {
        return new Item.Properties()
                .attributes(DiggerItem.createAttributes(Tiers.NETHERITE, 6.0F, -2.4F))
                .component(DataComponents.UNBREAKABLE, new Unbreakable(true));
    }

    public GPJizhiStaffItem(Properties properties) {
        super(Tiers.NETHERITE, MINEABLE_WITH_PAXEL, properties);
    }

    @Override
    public boolean canPerformAction(@NotNull ItemStack stack, @NotNull ItemAbility ability) {
        return DIG_ACTIONS.contains(ability);
    }

    @Override
    public @NotNull InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack staff = context.getItemInHand();
        if (isEnabled(staff, Toggle.DESTROY)) {
            return destroyClicked(context, player);
        }
        ItemStack marked = markedStack(staff);
        if (isEnabled(staff, Toggle.MULTI)) {
            Item override = marked.getItem() instanceof BlockItem ? marked.getItem() : null;
            return extendPlane(context, player, override);
        }
        if (marked.isEmpty() || !(marked.getItem() instanceof BlockItem)) {
            return InteractionResult.PASS;
        }
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(),
                context.getClickedFace(), context.getClickedPos(), context.isInside());
        return placeMarked(context.getLevel(), player, context.getHand(), staff, marked, hit);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, Player player, @NotNull InteractionHand hand) {
        ItemStack staff = player.getItemInHand(hand);
        if (effectiveSecondaryUse(player, staff)
                || isEnabled(staff, Toggle.DESTROY) || !isEnabled(staff, Toggle.AIR)) {
            return InteractionResultHolder.pass(staff);
        }
        ItemStack marked = markedStack(staff);
        if (marked.isEmpty() || !(marked.getItem() instanceof BlockItem)) {
            return InteractionResultHolder.pass(staff);
        }

        Vec3 center = new Vec3(player.getX(),
                player.getY() + (double) player.getBbHeight() / 2.0D, player.getZ());
        Vec3 target = center.add(player.getLookAngle().scale(3.0D));
        int x = Mth.floor(target.x);
        int y = Mth.floor(target.y) + 1;
        int z = Mth.floor(target.z);

        if (!level.getEntitiesOfClass(LivingEntity.class,
                new AABB(x, y, z, x + 1, y + 1, z + 1)).isEmpty()) {
            return InteractionResultHolder.pass(staff);
        }

        BlockHitResult hit = new BlockHitResult(Vec3.ZERO, Direction.DOWN,
                new BlockPos(x, y, z), false);
        InteractionResult result = placeMarked(level, player, hand, staff, marked, hit);
        return result.consumesAction()
                ? InteractionResultHolder.sidedSuccess(staff, level.isClientSide)
                : InteractionResultHolder.pass(staff);
    }

    private static InteractionResult placeMarked(Level level, Player player, InteractionHand hand,
                                                 ItemStack staff, ItemStack marked,
                                                 BlockHitResult hit) {
        if (!(marked.getItem() instanceof BlockItem blockItem)) {
            return InteractionResult.PASS;
        }
        boolean free = GPJizhiStaffPlacement.isFreePlacement(marked.getItem());
        boolean infinite = player.hasInfiniteMaterials();
        if (!free && !infinite
                && GPJizhiStaffPlacement.countInventoryItem(player, marked.getItem()) <= 0) {
            return InteractionResult.PASS;
        }

        BlockPlaceContext placeContext = new StaffPlaceContext(level, player, hand,
                new ItemStack(marked.getItem()), hit, effectiveSecondaryUse(player, staff));
        InteractionResult result = blockItem.place(placeContext);
        if (result.consumesAction() && !free && !infinite) {
            GPJizhiStaffPlacement.consumeInventoryItem(player, marked.getItem());
        }
        return result;
    }

    /** 潜行反转开启时，把点击与潜行点击的副交互状态互换。 */
    public static boolean effectiveSecondaryUse(Player player, ItemStack staff) {
        boolean secondary = player.isSecondaryUseActive();
        return isEnabled(staff, Toggle.SNEAK_INVERT) != secondary;
    }

    private static final class StaffPlaceContext extends BlockPlaceContext {

        private final boolean secondaryUse;

        private StaffPlaceContext(Level level, Player player, InteractionHand hand,
                                  ItemStack stack, BlockHitResult hit, boolean secondaryUse) {
            super(level, player, hand, stack, hit);
            this.secondaryUse = secondaryUse;
            // 父构造器在字段赋值前就会调用 canBeReplaced，这里按有效的潜行状态重算一次。
            this.replaceClicked = level.getBlockState(hit.getBlockPos()).canBeReplaced(this);
        }

        @Override
        public boolean isSecondaryUseActive() {
            return this.secondaryUse;
        }
    }

    private static InteractionResult extendPlane(UseOnContext context, Player player,
                                                 @Nullable Item overrideItem) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState clickedState = level.getBlockState(clickedPos);
        Item item = overrideItem != null ? overrideItem : clickedState.getBlock().asItem();
        if (item == Items.AIR || !(item instanceof BlockItem blockItem)) {
            return InteractionResult.PASS;
        }

        List<BlockPos> targets = GPJizhiStaffPlacement.extensionTargets(level, clickedPos, face,
                clickedState, GPJizhiStaffPlacement.extensionLimit());
        if (targets.isEmpty()) {
            return InteractionResult.PASS;
        }

        boolean free = GPJizhiStaffPlacement.isFreePlacement(item);
        boolean infinite = player.hasInfiniteMaterials();
        if (!free && !infinite) {
            int available = GPJizhiStaffPlacement.countInventoryItem(player, item);
            if (available <= 0) {
                return InteractionResult.PASS;
            }
            if (targets.size() > available) {
                targets = targets.subList(0, available);
            }
        }

        boolean placedAny = false;
        InteractionResult last = InteractionResult.PASS;
        boolean secondaryUse = effectiveSecondaryUse(player, context.getItemInHand());
        for (BlockPos target : targets) {
            BlockPos source = target.relative(face.getOpposite());
            Vec3 hitLocation = Vec3.atCenterOf(source).add(
                    face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D);
            BlockHitResult hit = new BlockHitResult(hitLocation, face, source, false);
            BlockPlaceContext placeContext = new StaffPlaceContext(level, player, context.getHand(),
                    new ItemStack(item), hit, secondaryUse);
            InteractionResult result = blockItem.place(placeContext);
            last = result;
            if (result.consumesAction()) {
                placedAny = true;
                if (!free && !infinite) {
                    GPJizhiStaffPlacement.consumeInventoryItem(player, item);
                }
            }
        }
        return placedAny ? InteractionResult.sidedSuccess(level.isClientSide) : last;
    }

    private static InteractionResult destroyClicked(UseOnContext context, Player player) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        Direction face = context.getClickedFace();
        ItemStack tool = context.getItemInHand();
        boolean multi = isEnabled(tool, Toggle.MULTI);
        List<BlockPos> targets = GPJizhiStaffPlacement.breakTargets(level, clickedPos, face,
                multi, GPJizhiStaffPlacement.extensionLimit(), tool);
        if (targets.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }

        boolean destroyedAny = false;
        boolean spawnParticles = targets.size() < 16;
        List<ItemStack> drops = new ArrayList<>();
        for (BlockPos target : targets) {
            if (breakBlock(serverLevel, player, target, tool, spawnParticles, drops)) {
                destroyedAny = true;
            }
        }
        if (!drops.isEmpty()) {
            GPItemPickupUtil.collect(player, drops, serverLevel, Vec3.atCenterOf(clickedPos));
        }
        return destroyedAny ? InteractionResult.sidedSuccess(false) : InteractionResult.PASS;
    }

    private static boolean breakBlock(ServerLevel level, Player player, BlockPos pos, ItemStack tool,
                                      boolean spawnParticles, List<ItemStack> dropsOut) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F
                || state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) {
            return false;
        }
        BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, player, tool);
        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) {
                dropsOut.add(drop.copy());
            }
        }
        if (spawnParticles) {
            level.destroyBlock(pos, false, player);
        } else {
            FluidState fluidState = level.getFluidState(pos);
            if (level.setBlock(pos, fluidState.createLegacyBlock(), Block.UPDATE_ALL)) {
                level.gameEvent(GameEvent.BLOCK_DESTROY, pos,
                        GameEvent.Context.of(player, state));
            }
        }
        return true;
    }

    /** 读取手杖保存的放置对象；未标记或 id 失效时返回空栈。 */
    @NotNull
    public static ItemStack markedStack(@NotNull ItemStack staff) {
        CustomData data = staff.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(MARK_ITEM_TAG)) {
            return ItemStack.EMPTY;
        }
        ResourceLocation id = ResourceLocation.tryParse(data.copyTag().getString(MARK_ITEM_TAG));
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** 写入手杖保存的放置对象；传入 {@code null} 表示清除标记。 */
    public static void setMarkedItem(@NotNull ItemStack staff, @Nullable Item item) {
        CustomData data = staff.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        if (item == null) {
            tag.remove(MARK_ITEM_TAG);
        } else {
            tag.putString(MARK_ITEM_TAG, BuiltInRegistries.ITEM.getKey(item).toString());
        }
        applyTag(staff, tag);
    }

    public static boolean isEnabled(@NotNull ItemStack staff, @NotNull Toggle toggle) {
        CustomData data = staff.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(toggle.key);
    }

    public static void setEnabled(@NotNull ItemStack staff, @NotNull Toggle toggle, boolean value) {
        CustomData data = staff.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        if (value) {
            tag.putBoolean(toggle.key, true);
        } else {
            tag.remove(toggle.key);
        }
        applyTag(staff, tag);
    }

    private static void applyTag(@NotNull ItemStack staff, @NotNull CompoundTag tag) {
        if (tag.isEmpty()) {
            staff.remove(DataComponents.CUSTOM_DATA);
        } else {
            staff.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull Item.TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ItemStack marked = markedStack(stack);
        if (marked.isEmpty()) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.goldenparadigm.jizhi_staff.current_placement")
                .withStyle(ChatFormatting.WHITE)
                .append(marked.getHoverName().copy().withStyle(ChatFormatting.GOLD)));
    }
}
