package net.fodoth.skina.goldenparadigm;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(GoldenParadigm.MODID)
public class GoldenParadigm {

    public static final String MODID = "goldenparadigm";

    public static final Logger LOGGER = LogUtils.getLogger();

    public GoldenParadigm(IEventBus modEventBus, ModContainer container) {
        LOGGER.info("GoldenParadigm loaded");
    }
}
