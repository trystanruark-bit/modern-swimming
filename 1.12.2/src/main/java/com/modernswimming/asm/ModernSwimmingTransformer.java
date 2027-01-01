package com.modernswimming.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Lightweight, zero-dependency ASM transformer for Minecraft 1.12.2 Forge.
 * Supports both MCP (dev) and SRG (obfuscated production) method names.
 */
public class ModernSwimmingTransformer implements IClassTransformer {

    private static final Logger LOGGER = LogManager.getLogger("modernswimming-asm");

    private static final String COMMON_HOOKS = "com/modernswimming/ModernSwimmingHooks";
    private static final String CLIENT_HOOKS = "com/modernswimming/client/ModernSwimmingClientHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }

        switch (transformedName) {
            case "net.minecraft.entity.Entity":
                return transformEntity(basicClass);
            case "net.minecraft.entity.player.EntityPlayer":
                return transformEntityPlayer(basicClass);
            case "net.minecraft.entity.EntityLivingBase":
                return transformEntityLivingBase(basicClass);
            case "net.minecraft.client.entity.EntityPlayerSP":
                return transformEntityPlayerSP(basicClass);
            case "net.minecraft.client.renderer.entity.RenderPlayer":
                return transformRenderPlayer(basicClass);
            case "net.minecraft.client.model.ModelBiped":
                return transformModelBiped(basicClass);
            case "net.minecraft.client.renderer.EntityRenderer":
                return transformEntityRenderer(basicClass);
            default:
                return basicClass;
        }
    }

    private byte[] transformEntity(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, false);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("handleWaterMovement") || method.name.equals("func_70072_I"))
                    && method.desc.equals("()Z")) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if (call.owner.equals("net/minecraft/util/math/AxisAlignedBB")
                                && (call.name.equals("grow") || call.name.equals("func_72314_b"))
                                && call.desc.equals("(DDD)Lnet/minecraft/util/math/AxisAlignedBB;")) {
                            InsnList replace = new InsnList();
                            replace.add(new VarInsnNode(Opcodes.ALOAD, 0));
                            replace.add(new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    COMMON_HOOKS,
                                    "getWaterCheckBox",
                                    "(Lnet/minecraft/util/math/AxisAlignedBB;DDDLnet/minecraft/entity/Entity;)Lnet/minecraft/util/math/AxisAlignedBB;",
                                    false
                            ));
                            method.instructions.insertBefore(call, replace);
                            method.instructions.remove(call);
                            modified = true;
                            LOGGER.info("Patched Entity.handleWaterMovement ({})", method.name);
                            break;
                        }
                    }
                }
            }
        }

        return modified ? writeClass(classNode, false) : basicClass;
    }

    private byte[] transformEntityPlayerSP(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, false);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("onLivingUpdate") || method.name.equals("func_70636_d"))
                    && method.desc.equals("()V")) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if (call.owner.equals("net/minecraft/client/entity/EntityPlayerSP")
                                && (call.name.equals("setSprinting") || call.name.equals("func_70031_b"))
                                && call.desc.equals("(Z)V")) {
                            AbstractInsnNode prev = call.getPrevious();
                            if (prev != null && prev.getOpcode() == Opcodes.ICONST_0) {
                                MethodInsnNode replacement = new MethodInsnNode(
                                        Opcodes.INVOKESTATIC,
                                        CLIENT_HOOKS,
                                        "handleStopSprinting",
                                        "(Lnet/minecraft/client/entity/EntityPlayerSP;Z)V",
                                        false
                                );
                                method.instructions.set(call, replacement);
                                modified = true;
                                LOGGER.info("Patched EntityPlayerSP.onLivingUpdate ({})", method.name);
                                break;
                            }
                        }
                    }
                }
            }
        }

        return modified ? writeClass(classNode, false) : basicClass;
    }

    private byte[] transformEntityPlayer(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, false);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("updateSize") || method.name.equals("func_184808_cD"))
                    && method.desc.equals("()V")) {
                method.instructions.clear();
                method.tryCatchBlocks.clear();
                if (method.localVariables != null) {
                    method.localVariables.clear();
                }
                InsnList inject = new InsnList();
                inject.add(new VarInsnNode(Opcodes.ALOAD, 0));
                inject.add(new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        COMMON_HOOKS,
                        "updatePlayerSize",
                        "(Lnet/minecraft/entity/player/EntityPlayer;)V",
                        false
                ));
                inject.add(new InsnNode(Opcodes.RETURN));
                method.instructions.add(inject);
                modified = true;
                LOGGER.info("Patched EntityPlayer.updateSize ({})", method.name);
            } else if ((method.name.equals("getEyeHeight") || method.name.equals("func_70047_e"))
                    && method.desc.equals("()F")) {
                method.instructions.clear();
                method.tryCatchBlocks.clear();
                if (method.localVariables != null) {
                    method.localVariables.clear();
                }
                InsnList inject = new InsnList();
                inject.add(new VarInsnNode(Opcodes.ALOAD, 0));
                inject.add(new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        COMMON_HOOKS,
                        "getPlayerEyeHeight",
                        "(Lnet/minecraft/entity/player/EntityPlayer;)F",
                        false
                ));
                inject.add(new InsnNode(Opcodes.FRETURN));
                method.instructions.add(inject);
                modified = true;
                LOGGER.info("Patched EntityPlayer.getEyeHeight ({})", method.name);
            }
        }

        return modified ? writeClass(classNode, false) : basicClass;
    }

    private byte[] transformEntityLivingBase(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, false);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("travel") || method.name.equals("func_191986_a"))
                    && method.desc.equals("(FFF)V")) {
                LabelNode continueLabel = new LabelNode();
                InsnList inject = new InsnList();
                inject.add(new VarInsnNode(Opcodes.ALOAD, 0));
                inject.add(new VarInsnNode(Opcodes.FLOAD, 1));
                inject.add(new VarInsnNode(Opcodes.FLOAD, 2));
                inject.add(new VarInsnNode(Opcodes.FLOAD, 3));
                inject.add(new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        COMMON_HOOKS,
                        "handleSwimTravel",
                        "(Lnet/minecraft/entity/EntityLivingBase;FFF)Z",
                        false
                ));
                inject.add(new JumpInsnNode(Opcodes.IFEQ, continueLabel));
                inject.add(new InsnNode(Opcodes.RETURN));
                inject.add(continueLabel);
                inject.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(inject);
                modified = true;
                LOGGER.info("Patched EntityLivingBase.travel ({})", method.name);
            }
        }

        return modified ? writeClass(classNode, false) : basicClass;
    }

    private byte[] transformRenderPlayer(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, true);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("applyRotations") || method.name.equals("func_77043_a"))
                    && method.desc.equals("(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V")) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.RETURN) {
                        InsnList inject = new InsnList();
                        inject.add(new VarInsnNode(Opcodes.ALOAD, 1));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 4));
                        inject.add(new MethodInsnNode(
                                Opcodes.INVOKESTATIC,
                                CLIENT_HOOKS,
                                "applySwimRotations",
                                "(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V",
                                false
                        ));
                        method.instructions.insertBefore(insn, inject);
                        modified = true;
                    }
                }
                if (modified) {
                    LOGGER.info("Patched RenderPlayer.applyRotations ({})", method.name);
                }
            }
        }

        return modified ? writeClass(classNode, true) : basicClass;
    }

    private byte[] transformModelBiped(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, true);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("setRotationAngles") || method.name.equals("func_78087_a"))
                    && method.desc.equals("(FFFFFFLnet/minecraft/entity/Entity;)V")) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.RETURN) {
                        InsnList inject = new InsnList();
                        inject.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 1));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 2));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 3));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 4));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 5));
                        inject.add(new VarInsnNode(Opcodes.FLOAD, 6));
                        inject.add(new VarInsnNode(Opcodes.ALOAD, 7));
                        inject.add(new MethodInsnNode(
                                Opcodes.INVOKESTATIC,
                                CLIENT_HOOKS,
                                "applySwimAnimation",
                                "(Lnet/minecraft/client/model/ModelBiped;FFFFFFLnet/minecraft/entity/Entity;)V",
                                false
                        ));
                        method.instructions.insertBefore(insn, inject);
                        modified = true;
                    }
                }
                if (modified) {
                    LOGGER.info("Patched ModelBiped.setRotationAngles ({})", method.name);
                }
            }
        }

        return modified ? writeClass(classNode, true) : basicClass;
    }

    private byte[] transformEntityRenderer(byte[] basicClass) {
        ClassNode classNode = readClass(basicClass, false);
        boolean modified = false;

        for (MethodNode method : classNode.methods) {
            if ((method.name.equals("orientCamera") || method.name.equals("func_78467_g"))
                    && method.desc.equals("(F)V")) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && insn instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if (call.owner.equals("net/minecraft/entity/Entity")
                                && (call.name.equals("getEyeHeight") || call.name.equals("func_70047_e"))
                                && call.desc.equals("()F")) {
                            InsnList replace = new InsnList();
                            replace.add(new VarInsnNode(Opcodes.FLOAD, 1));
                            replace.add(new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    CLIENT_HOOKS,
                                    "getSmoothedEyeHeight",
                                    "(Lnet/minecraft/entity/Entity;F)F",
                                    false
                            ));
                            method.instructions.insertBefore(call, replace);
                            method.instructions.remove(call);
                            modified = true;
                            LOGGER.info("Patched EntityRenderer.orientCamera ({})", method.name);
                            break;
                        }
                    }
                }
            }
        }

        return modified ? writeClass(classNode, false) : basicClass;
    }

    private static ClassNode readClass(byte[] bytes, boolean recomputeFrames) {
        ClassNode node = new ClassNode();
        ClassReader reader = new ClassReader(bytes);
        reader.accept(node, recomputeFrames ? ClassReader.SKIP_FRAMES : 0);
        return node;
    }

    private static byte[] writeClass(ClassNode node, boolean recomputeFrames) {
        if (!recomputeFrames) {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                if ("java/lang/Object".equals(type1) || "java/lang/Object".equals(type2)) {
                    return "java/lang/Object";
                }
                if (type1.equals(type2)) {
                    return type1;
                }
                ClassLoader classLoader = ModernSwimmingTransformer.class.getClassLoader();
                Class<?> c;
                Class<?> d;
                try {
                    c = Class.forName(type1.replace('/', '.'), false, classLoader);
                    d = Class.forName(type2.replace('/', '.'), false, classLoader);
                } catch (Throwable e) {
                    return "java/lang/Object";
                }
                if (c.isAssignableFrom(d)) {
                    return type1;
                }
                if (d.isAssignableFrom(c)) {
                    return type2;
                }
                if (c.isInterface() || d.isInterface()) {
                    return "java/lang/Object";
                }
                do {
                    c = c.getSuperclass();
                } while (c != null && !c.isAssignableFrom(d));
                return c == null ? "java/lang/Object" : c.getName().replace('.', '/');
            }
        };
        node.accept(writer);
        return writer.toByteArray();
    }
}
