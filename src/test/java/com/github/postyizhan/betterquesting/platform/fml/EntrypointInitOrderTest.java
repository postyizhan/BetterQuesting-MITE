package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.platform.fml.client.BetterQuestingClientMod;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Guards against the MITE 1.6.4 class-initialization cycle where initializing
 * {@code net.minecraft.Item} before {@code net.minecraft.Block} crashes inside
 * {@code AchievementList.<clinit> -> ItemStack(null)}.
 */
class EntrypointInitOrderTest {
    private static final Set<String> FORBIDDEN_ROOTS = Set.of(
        "net/minecraft/Item",
        "net/minecraft/Block",
        "net/minecraft/CreativeTabs"
    );

    @Test
    void entrypointsDoNotTouchItemBlockOrCreativeTabsSubclassesDuringInit() throws IOException {
        Map<String, String> superCache = new HashMap<>();
        List<String> violations = new ArrayList<>();
        inspectEntrypoint(BetterQuestingMod.class, Set.of("<clinit>", "onInitialize"), superCache, violations);
        inspectEntrypoint(CommonBootstrap.class, Set.of("<clinit>", "initialize"), superCache, violations);
        inspectEntrypoint(BetterQuestingClientMod.class, Set.of("<clinit>", "onInitializeClient"), superCache, violations);
        inspectEntrypoint(MiteStandardItems.class, Set.of("<clinit>", "register", "registerGuideClient"), superCache, violations);
        assertTrue(violations.isEmpty(), () -> "Forbidden static/new access during entrypoint init: " + violations);
    }

    @Test
    void miteStandardItemsExtendsObjectAndWiresGuideCallback() {
        assertSame(Object.class, MiteStandardItems.class.getSuperclass());
        AtomicInteger calls = new AtomicInteger();
        try {
            MiteStandardItems.registerGuideClient(calls::incrementAndGet);
            MiteStandardItems.openGuideBook();
            assertEquals(1, calls.get());
            MiteStandardItems.registerGuideClient(null);
            MiteStandardItems.openGuideBook();
            assertEquals(1, calls.get());
        } finally {
            MiteStandardItems.registerGuideClient(null);
        }
    }

    private static void inspectEntrypoint(Class<?> clazz, Set<String> methods,
                                          Map<String, String> superCache, List<String> violations) throws IOException {
        String resource = clazz.getName().replace('.', '/') + ".class";
        try (InputStream in = clazz.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing class resource: " + resource);
            }
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!methods.contains(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String methodName,
                                                    String desc, boolean isInterface) {
                            if (opcode == Opcodes.INVOKESTATIC && isForbiddenType(owner, superCache)) {
                                violations.add(clazz.getSimpleName() + "." + name + " INVOKESTATIC " + owner + "." + methodName);
                            }
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fieldName, String desc) {
                            if ((opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC)
                                && isForbiddenType(owner, superCache)) {
                                violations.add(clazz.getSimpleName() + "." + name + " FIELDSTATIC " + owner + "." + fieldName);
                            }
                        }

                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            if (opcode == Opcodes.NEW && isForbiddenType(type, superCache)) {
                                violations.add(clazz.getSimpleName() + "." + name + " NEW " + type);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
    }

    private static boolean isForbiddenType(String internalName, Map<String, String> superCache) {
        if (internalName == null || internalName.startsWith("[")) {
            return false;
        }
        String current = internalName;
        ClassLoader loader = EntrypointInitOrderTest.class.getClassLoader();
        for (int depth = 0; depth < 32 && current != null; depth++) {
            if (FORBIDDEN_ROOTS.contains(current)) {
                return true;
            }
            if ("java/lang/Object".equals(current)) {
                return false;
            }
            String parent = superCache.computeIfAbsent(current, name -> readSuperName(loader, name));
            current = parent;
        }
        return false;
    }

    private static String readSuperName(ClassLoader loader, String internalName) {
        try (InputStream in = loader.getResourceAsStream(internalName + ".class")) {
            if (in == null) {
                return null;
            }
            return new ClassReader(in).getSuperName();
        } catch (IOException ignored) {
            return null;
        }
    }
}
