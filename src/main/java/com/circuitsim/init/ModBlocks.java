package com.circuitsim.init;

import com.circuitsim.CircuitSimMod;
import com.circuitsim.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, CircuitSimMod.MODID);

    public static final RegistryObject<Block> RESISTOR = BLOCKS.register("resistor",
            () -> new ResistorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> CAPACITOR = BLOCKS.register("capacitor",
            () -> new CapacitorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLUE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> INDUCTOR = BLOCKS.register("inductor",
            () -> new InductorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VOLTAGE_SOURCE = BLOCKS.register("voltage_source",
            () -> new VoltageSourceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VOLTAGE_SOURCE_SIN = BLOCKS.register("voltage_source_sin",
            () -> new VoltageSourceSinBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VOLTAGE_SOURCE_PULSE = BLOCKS.register("voltage_source_pulse",
            () -> new VoltageSourcePulseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> CURRENT_SOURCE = BLOCKS.register("current_source",
            () -> new CurrentSourceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> BEHAVIORAL_VOLTAGE_SOURCE = BLOCKS.register("behavioral_voltage_source",
            () -> new BehavioralVoltageSourceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> BEHAVIORAL_CURRENT_SOURCE = BLOCKS.register("behavioral_current_source",
            () -> new BehavioralCurrentSourceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> DIODE = BLOCKS.register("diode",
            () -> new DiodeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> WIRE = BLOCKS.register("wire",
            () -> new WireBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(1.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> GROUND = BLOCKS.register("ground",
            () -> new GroundBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> PROBE = BLOCKS.register("probe",
            () -> new ProbeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> CURRENT_PROBE = BLOCKS.register("current_probe",
            () -> new CurrentProbeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> LOOP_PROBE = BLOCKS.register("loop_probe",
            () -> new LoopProbeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> SIMULATE = BLOCKS.register("simulate",
            () -> new SimulateBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_GREEN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> PARAMETRIC = BLOCKS.register("parametric",
            () -> new ParametricBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PINK).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> COMMANDS = BLOCKS.register("commands",
            () -> new CommandsBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_GRAY).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> IC_RESISTOR = BLOCKS.register("ic_resistor3",
            () -> new IcResistorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> IC_CAPACITOR = BLOCKS.register("ic_capacitor2",
            () -> new IcCapacitorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_CYAN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> IC_NMOS4 = BLOCKS.register("ic_nmos4",
            () -> new IcNmos4Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_GREEN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> IC_PMOS4 = BLOCKS.register("ic_pmos4",
            () -> new IcPmos4Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_RED).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> AMPLIFIER = BLOCKS.register("amplifier",
            () -> new AmplifierBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> DISCRETE_NMOS = BLOCKS.register("discrete_nmos",
            () -> new DiscreteNmosBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> DISCRETE_PMOS = BLOCKS.register("discrete_pmos",
            () -> new DiscretePmosBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> DISCRETE_NPN = BLOCKS.register("discrete_npn",
            () -> new DiscreteNpnBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> DISCRETE_PNP = BLOCKS.register("discrete_pnp",
            () -> new DiscretePnpBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> CCVS = BLOCKS.register("ccvs",
            () -> new CcvsBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> CCCS = BLOCKS.register("cccs",
            () -> new CccsBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VCVS = BLOCKS.register("vcvs",
            () -> new VcvsBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VCCS = BLOCKS.register("vccs",
            () -> new VccsBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> TRANSFORMER = BLOCKS.register("transformer",
            () -> new TransformerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> TRANSMISSION_LINE = BLOCKS.register("transmission_line",
            () -> new TransmissionLineBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> VSWITCH = BLOCKS.register("vswitch",
            () -> new VSwitchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> SIM_LINK = BLOCKS.register("sim_link",
            () -> new SimLinkBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_MAGENTA).strength(1.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> SUBCIRCUIT = BLOCKS.register("subcircuit",
            () -> new SubcircuitBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static final RegistryObject<Block> SUBCIRCUIT_CONVERTER = BLOCKS.register("subcircuit_converter",
            () -> new SubcircuitConverterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_MAGENTA).strength(2.0f).pushReaction(PushReaction.BLOCK).noLootTable()));

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
    }
}