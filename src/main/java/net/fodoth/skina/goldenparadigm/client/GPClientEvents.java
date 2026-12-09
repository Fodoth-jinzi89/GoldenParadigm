package net.fodoth.skina.goldenparadigm.client;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolerMultiblock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端屏幕注册。 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPClientEvents {

    private GPClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GPReactorMultiblock.MENU.get(), GPMachineScreen::new);
        event.register(GPAdvancedReactorMultiblock.MENU.get(), GPAdvancedReactorScreen::new);
        event.register(GPVacuumCoolerMultiblock.MENU.get(), GPVacuumCoolerScreen::new);
    }
}
