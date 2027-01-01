package com.modernswimming;

import com.modernswimming.client.ClientEventHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(
        modid = ModernSwimmingMod.MODID,
        name = ModernSwimmingMod.NAME,
        version = ModernSwimmingMod.VERSION,
        acceptedMinecraftVersions = "[1.12.2]"
)
public class ModernSwimmingMod {

    public static final String MODID = "modernswimming";
    public static final String NAME = "Modern Swimming & Crawling";
    public static final String VERSION = "1.0.0";

    public static final Logger LOGGER = LogManager.getLogger(MODID);

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(new CommonEventHandler());
        if (FMLCommonHandler.instance().getSide() == Side.CLIENT) {
            MinecraftForge.EVENT_BUS.register(new ClientEventHandler());
        }
        LOGGER.info("Modern Swimming & Crawling initialized.");
    }
}
