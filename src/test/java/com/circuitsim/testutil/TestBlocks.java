package com.circuitsim.testutil;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * Block instances for tests that feed circuits to the netlist builder.
 *
 * <p>The builder only asks a block what it is ({@code instanceof}), so the
 * blocks are allocated without running their constructors, which would need
 * the registries of a running game. Their classes still need Minecraft's
 * bootstrap for their static fields, which works in a plain JVM.
 */
public final class TestBlocks {
    private static final Unsafe UNSAFE;
    private static final Map<Class<?>, Block> BLOCKS = new HashMap<>();
    private static boolean bootstrapped;

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private TestBlocks() {}

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bootstrapped = true;
    }

    public static synchronized <T extends Block> T block(Class<T> type) {
        bootstrap();
        return type.cast(BLOCKS.computeIfAbsent(type, t -> {
            try {
                return (Block) UNSAFE.allocateInstance(t);
            } catch (InstantiationException e) {
                throw new IllegalStateException("Couldn't allocate " + t.getName(), e);
            }
        }));
    }
}
