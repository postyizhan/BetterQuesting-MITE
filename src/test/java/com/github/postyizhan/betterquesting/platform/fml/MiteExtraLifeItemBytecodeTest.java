package com.github.postyizhan.betterquesting.platform.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Bytecode-level regression guard for {@code MiteExtraLifeItem$Heart} crafting difficulty.
 * Reading the class resource via ASM avoids triggering {@code Item.<clinit> -> Block.<clinit>}.
 */
class MiteExtraLifeItemBytecodeTest {
    private static final String HEART_INTERNAL =
        "com/github/postyizhan/betterquesting/platform/fml/MiteExtraLifeItem$Heart";
    private static final String HEART_RESOURCE = HEART_INTERNAL + ".class";

    private static final String COMPONENT_METHOD = "setCraftingDifficultyAsComponent";
    private static final String COMPONENT_DESC = "(F)Lnet/minecraft/Item;";
    private static final String LOWEST_METHOD = "setLowestCraftingDifficultyToProduce";
    private static final String LOWEST_DESC = "(F)V";

    @Test
    void heartConstructorSetsPositiveCraftingDifficulties() throws IOException {
        List<Float> componentArgs = new ArrayList<>();
        List<Float> lowestArgs = new ArrayList<>();
        boolean[] sawConstructor = { false };

        try (InputStream in = MiteExtraLifeItemBytecodeTest.class.getClassLoader().getResourceAsStream(HEART_RESOURCE)) {
            assertNotNull(in, "Missing class resource: " + HEART_RESOURCE);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!"<init>".equals(name) || !"(I)V".equals(descriptor)) {
                        return null;
                    }
                    sawConstructor[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        private Float lastFloat;

                        @Override
                        public void visitInsn(int opcode) {
                            lastFloat = switch (opcode) {
                                case Opcodes.FCONST_0 -> 0.0F;
                                case Opcodes.FCONST_1 -> 1.0F;
                                case Opcodes.FCONST_2 -> 2.0F;
                                default -> null;
                            };
                        }

                        @Override
                        public void visitLdcInsn(Object value) {
                            lastFloat = value instanceof Float f ? f : null;
                        }

                        @Override
                        public void visitIntInsn(int opcode, int operand) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitVarInsn(int opcode, int varIndex) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... args) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitJumpInsn(int opcode, Label label) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitLabel(Label label) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitIincInsn(int varIndex, int increment) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitMultiANewArrayInsn(String desc, int numDimensions) {
                            lastFloat = null;
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String methodName,
                                                    String methodDesc, boolean isInterface) {
                            boolean validOwner = HEART_INTERNAL.equals(owner) || "net/minecraft/Item".equals(owner);
                            if (opcode == Opcodes.INVOKEVIRTUAL && validOwner) {
                                if (COMPONENT_METHOD.equals(methodName) && COMPONENT_DESC.equals(methodDesc)) {
                                    componentArgs.add(lastFloat);
                                } else if (LOWEST_METHOD.equals(methodName) && LOWEST_DESC.equals(methodDesc)) {
                                    lowestArgs.add(lastFloat);
                                }
                            }
                            lastFloat = null;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }

        assertTrue(sawConstructor[0], "Did not find MiteExtraLifeItem$Heart.<init>(I)V");
        assertEquals(1, componentArgs.size(), "Expected one call to setCraftingDifficultyAsComponent(F)");
        assertEquals(1, lowestArgs.size(), "Expected one call to setLowestCraftingDifficultyToProduce(F)");

        Float component = componentArgs.get(0);
        Float lowest = lowestArgs.get(0);
        assertNotNull(component, "setCraftingDifficultyAsComponent must be called with a constant float literal");
        assertNotNull(lowest, "setLowestCraftingDifficultyToProduce must be called with a constant float literal");
        assertTrue(Float.isFinite(component) && component > 0.0F,
            () -> "Expected positive finite craftingDifficultyAsComponent, got " + component);
        assertTrue(Float.isFinite(lowest) && lowest > 0.0F,
            () -> "Expected positive finite lowestCraftingDifficultyToProduce, got " + lowest);
    }
}
