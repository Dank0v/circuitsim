package com.circuitsim;

import com.circuitsim.init.ModBlockEntities;
import com.circuitsim.init.ModBlocks;
import com.circuitsim.init.ModCreativeTabs;
import com.circuitsim.init.ModItems;
import com.circuitsim.init.ModMenuTypes;
import com.circuitsim.network.ModMessages;
import com.circuitsim.simulation.NgSpiceBundle;
import com.circuitsim.simulation.NgSpiceRunner;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(CircuitSimMod.MODID)
public class CircuitSimMod {
    public static final String MODID = "circuitsim";
    public static final Logger LOGGER = LogManager.getLogger();

    public CircuitSimMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CircuitSimConfig.SPEC);
        NgSpiceBundle.setGameDir(FMLPaths.GAMEDIR.get());

        ModBlocks.register(modEventBus);
        ModItems.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModMenuTypes.register(modEventBus);
        ModCreativeTabs.register(modEventBus);

        ModMessages.register();

        MinecraftForge.EVENT_BUS.register(this);
    }

    /** The libs folder that relative library paths point into; made where simulations run. */
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        com.circuitsim.simulation.LibraryPaths.ensureLibsDir();
    }

    /** Simulations still running belong to the world being closed. */
    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        NgSpiceRunner.stopAll();
    }
}
