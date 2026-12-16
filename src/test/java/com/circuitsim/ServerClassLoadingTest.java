package com.circuitsim;

import com.circuitsim.testutil.TestBlocks;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * A dedicated server has no Minecraft client classes. Every class of the mod
 * that a server loads must therefore load, link and initialise without them:
 * a block that opens a screen with {@code Minecraft.getInstance().setScreen(new
 * XScreen())} fails verification there and the server crashes at startup.
 * Client code belongs in {@code com.circuitsim.client} (and the screens),
 * reached from common code only through methods that take common types.
 */
class ServerClassLoadingTest {

    /** Packages and class names that only a client loads. */
    private static boolean clientOnly(String className) {
        return className.startsWith("com.circuitsim.client.")
                || (className.startsWith("com.circuitsim.screen.") && className.endsWith("Screen"))
                || (className.startsWith("com.circuitsim.screen.") && className.contains("Screen$"));
    }

    /** Loads the mod's classes itself and refuses the client-only parts of Minecraft. */
    private static final class ServerLoader extends ClassLoader {
        ServerLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (name.startsWith("net.minecraft.client.") || name.startsWith("com.mojang.blaze3d.")) {
                    throw new ClassNotFoundException(name + " (client only)");
                }
                if (!name.startsWith("com.circuitsim.")) return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] bytes = in.readAllBytes();
                        c = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }

    @Test
    void everyCommonClassLoadsWithoutClientClasses() throws IOException, URISyntaxException {
        TestBlocks.bootstrap();
        Path root = Paths.get(CircuitSimMod.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> classes = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(f -> f.toString().endsWith(".class")).forEach(f -> {
                String rel = root.relativize(f).toString().replace('\\', '/');
                classes.add(rel.substring(0, rel.length() - ".class".length()).replace('/', '.'));
            });
        }
        assertTrue(classes.size() > 50, "found only " + classes.size() + " classes under " + root);

        ServerLoader loader = new ServerLoader(getClass().getClassLoader());
        List<String> broken = new ArrayList<>();
        int checked = 0;
        for (String name : classes) {
            if (clientOnly(name)) continue;
            checked++;
            try {
                Class.forName(name, true, loader);
            } catch (Throwable t) {
                String clientClass = clientClassIn(t);
                if (clientClass != null) broken.add(name + " needs " + clientClass);
                // Anything else (a static initialiser that wants a running
                // game) says nothing about client classes, so it is not a failure.
            }
        }
        assertTrue(checked > 50, "checked only " + checked + " classes");
        if (!broken.isEmpty()) {
            fail(broken.size() + " class(es) would crash a dedicated server:\n  " + String.join("\n  ", broken));
        }
    }

    /**
     * Loading is not the whole story: a common class that <em>calls</em> into
     * a screen (the simulation once formatted numbers with
     * {@code ComponentEditScreen.formatValue}) loads and verifies fine, then
     * fails on a server the moment that code runs. So no common class may
     * mention a client class at all, in any method a server can run. The
     * exceptions are the two bridges, {@code ClientHooks} and
     * {@code ClientPacketHandlers}, and only as the target of a static call
     * (resolved when it first runs, which on a server is never).
     */
    @Test
    void commonCodeReachesClientCodeOnlyThroughTheBridges() throws IOException, URISyntaxException {
        Path root = Paths.get(CircuitSimMod.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> problems = new ArrayList<>();
        int checked = 0;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".class"))::iterator) {
                org.objectweb.asm.tree.ClassNode cn = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(Files.readAllBytes(f)).accept(cn, 0);
                if (clientOnly(cn.name.replace('/', '.'))) continue;
                checked++;
                ReferenceCheck check = new ReferenceCheck(cn.name, problems);
                check.internalName("extends", cn.superName);
                if (cn.interfaces != null) cn.interfaces.forEach(i -> check.internalName("implements", i));
                for (org.objectweb.asm.tree.FieldNode fn : cn.fields) check.descriptor("field " + fn.name, fn.desc);
                for (org.objectweb.asm.tree.MethodNode mn : cn.methods) {
                    if (clientOnlyMethod(mn)) continue;
                    check.method(mn);
                }
            }
        }
        assertTrue(checked > 50, "checked only " + checked + " classes");
        if (!problems.isEmpty()) {
            fail(problems.size() + " reference(s) from common code to client code; a dedicated server "
                    + "fails when they run:\n  " + String.join("\n  ", problems));
        }
    }

    private static final java.util.Set<String> BRIDGES = java.util.Set.of(
            "com/circuitsim/client/ClientHooks", "com/circuitsim/client/ClientPacketHandlers");

    /** A class (internal name) that exists only on the client. */
    private static boolean clientOnlyInternal(String internalName) {
        return internalName.startsWith("net/minecraft/client/")
                || internalName.startsWith("com/mojang/blaze3d/")
                || internalName.startsWith("net/minecraftforge/client/")
                || clientOnly(internalName.replace('/', '.'));
    }

    /** A method Forge strips from the server ({@code @OnlyIn(Dist.CLIENT)}). */
    private static boolean clientOnlyMethod(org.objectweb.asm.tree.MethodNode mn) {
        if (mn.visibleAnnotations == null) return false;
        for (org.objectweb.asm.tree.AnnotationNode an : mn.visibleAnnotations) {
            if (an.desc.equals("Lnet/minecraftforge/api/distmarker/OnlyIn;") && an.values != null
                    && an.values.toString().contains("CLIENT")) {
                return true;
            }
        }
        return false;
    }

    /** Collects the client classes one common class mentions. */
    private record ReferenceCheck(String owner, List<String> problems) {

        void internalName(String where, String name) {
            if (name == null) return;
            if (name.startsWith("[")) { descriptor(where, name); return; }
            if (clientOnlyInternal(name)) problems.add(owner + " (" + where + ") -> " + name);
        }

        void descriptor(String where, String desc) {
            org.objectweb.asm.Type t = org.objectweb.asm.Type.getType(desc);
            if (t.getSort() == org.objectweb.asm.Type.METHOD) {
                for (org.objectweb.asm.Type a : t.getArgumentTypes()) type(where, a);
                type(where, t.getReturnType());
            } else {
                type(where, t);
            }
        }

        private void type(String where, org.objectweb.asm.Type t) {
            if (t.getSort() == org.objectweb.asm.Type.ARRAY) t = t.getElementType();
            if (t.getSort() == org.objectweb.asm.Type.OBJECT) internalName(where, t.getInternalName());
        }

        void method(org.objectweb.asm.tree.MethodNode mn) {
            String where = mn.name;
            descriptor(where, mn.desc);
            for (org.objectweb.asm.tree.TryCatchBlockNode tc : mn.tryCatchBlocks) internalName(where, tc.type);
            for (org.objectweb.asm.tree.AbstractInsnNode insn : mn.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode m) {
                    boolean bridgeCall = BRIDGES.contains(m.owner)
                            && m.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC;
                    if (!bridgeCall) internalName(where, m.owner);
                    descriptor(where, m.desc);
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode fi) {
                    internalName(where, fi.owner);
                    descriptor(where, fi.desc);
                } else if (insn instanceof org.objectweb.asm.tree.TypeInsnNode ti) {
                    internalName(where, ti.desc);
                } else if (insn instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode ma) {
                    descriptor(where, ma.desc);
                } else if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc
                        && ldc.cst instanceof org.objectweb.asm.Type t) {
                    type(where, t);
                } else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                    descriptor(where, indy.desc);
                    for (Object arg : indy.bsmArgs) {
                        if (arg instanceof org.objectweb.asm.Handle h) {
                            internalName(where, h.getOwner());
                            descriptor(where, h.getDesc());
                        } else if (arg instanceof org.objectweb.asm.Type t) {
                            descriptor(where, t.getDescriptor());
                        }
                    }
                }
            }
        }
    }

    /** The missing client class somewhere in the cause chain, or null. */
    private static String clientClassIn(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = String.valueOf(c.getMessage()).replace('/', '.');
            if ((c instanceof NoClassDefFoundError || c instanceof ClassNotFoundException)
                    && (m.contains("net.minecraft.client.") || m.contains("com.mojang.blaze3d.")
                        || m.contains("com.circuitsim.client.") || m.contains("Screen"))) {
                return m;
            }
        }
        return null;
    }
}
