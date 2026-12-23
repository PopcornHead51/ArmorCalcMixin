package com.junction.armorcalc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(
    modid = ArmorCalcMixin.MODID,
    version = Tags.VERSION,
    name = "ArmorCalcMixin",
    acceptedMinecraftVersions = "[1.7.10]")
public class ArmorCalcMixin {

    public static final String MODID = "armorcalcmixin";
    public static final Logger LOG = LogManager.getLogger(MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ArmorConfig.load(event.getSuggestedConfigurationFile());
    }
}
