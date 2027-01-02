package net.fodoth.skina.goldenparadigm.mixin;

import com.mojang.datafixers.util.Either;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

@Mixin(TagLoader.class)
public abstract class DebugTagLoaderMixin {

    @Unique
    private static final Map<List<?>, ResourceLocation> GP_DEBUG_LISTS = new IdentityHashMap<>();

    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("HEAD"))
    private void gp$debugHead(Map<ResourceLocation, List<?>> builders, CallbackInfoReturnable<Map<ResourceLocation, ?>> cir) {
        if (builders.size() > 100 && builders.containsKey(ResourceLocation.parse("minecraft:mineable/axe"))) {
            System.out.println("[GP-DEBUG] block TagLoader.build builders=" + builders.size());
        }
        builders.forEach((id, list) -> GP_DEBUG_LISTS.put(list, id));
    }

    @Inject(method = "build(Lnet/minecraft/tags/TagEntry$Lookup;Ljava/util/List;)Lcom/mojang/datafixers/util/Either;", at = @At("RETURN"))
    private void gp$debugEntryBuild(TagEntry.Lookup<?> lookup, List<?> entries, CallbackInfoReturnable<Either<?, ?>> cir) {
        Either<?, ?> res = cir.getReturnValue();
        res.left().ifPresent(left -> {
            Collection<?> list = (Collection<?>) left;
            ResourceLocation tag = GP_DEBUG_LISTS.get(entries);
            if (tag != null && !list.isEmpty()) {
                System.out.println("[GP-DEBUG] TAG " + tag + " FAILED UNRESOLVED: " + list);
            }
        });
    }
}
