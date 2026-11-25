package net.baishishu.mixin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@code JingJieBaoCunProcedure} 双版本 Mixin 路由插件。
 *
 * <p>在不提前加载目标类的前提下探测本体 {@code execute} 字节码签名：
 * <ul>
 *   <li>10.20（3 参）：仅启用 {@link JingJieBaoCunMixin}；</li>
 *   <li>11.22（6 参）：仅启用 {@link JingJieBaoCun1122Mixin}；</li>
 *   <li>未知签名：直接抛出异常终止启动，绝不静默跳过转世结算锚点。</li>
 * </ul>
 *
 * <p>注意：此类在 Mixin 配置早期初始化，严禁引用 {@code BaishishuMod} 或任何 {@code net.minecraft.*} 类。
 */
public class JingJieBaoCunMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOG = LoggerFactory.getLogger("baishishu");

    public static final String TARGET_CLASS = "net.guzhenren.procedures.JingJieBaoCunProcedure";
    public static final String TARGET_RESOURCE = "net/guzhenren/procedures/JingJieBaoCunProcedure.class";
    public static final String MIXIN_1020 = "net.baishishu.mixin.JingJieBaoCunMixin";
    public static final String MIXIN_1122 = "net.baishishu.mixin.JingJieBaoCun1122Mixin";

    public static final String DESC_1020 =
            "(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V";
    public static final String DESC_1122 =
            "(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V";

    public enum Mode {
        V1020,
        V1122,
        UNSUPPORTED,
        UNREADABLE
    }

    private Mode cachedMode;
    private List<String> cachedDescriptors = List.of();

    public static Mode detectMode(ClassNode classNode) {
        if (classNode == null || classNode.methods == null) {
            return Mode.UNREADABLE;
        }
        boolean has1020 = false;
        boolean has1122 = false;
        for (MethodNode m : classNode.methods) {
            if (!"execute".equals(m.name)) {
                continue;
            }
            if (DESC_1122.equals(m.desc)) {
                has1122 = true;
            } else if (DESC_1020.equals(m.desc)) {
                has1020 = true;
            }
        }
        if (has1122) {
            return Mode.V1122;
        }
        if (has1020) {
            return Mode.V1020;
        }
        return Mode.UNSUPPORTED;
    }

    public static Mode detectModeFromBytes(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) {
            return Mode.UNREADABLE;
        }
        ClassNode node = parseClassNode(classBytes);
        return detectMode(node);
    }

    public static List<String> executeDescriptors(ClassNode classNode) {
        if (classNode == null || classNode.methods == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (MethodNode m : classNode.methods) {
            if ("execute".equals(m.name)) {
                out.add(m.desc);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static boolean decideApply(String mixinClassName, Mode mode, List<String> foundDescriptors) {
        if (!MIXIN_1020.equals(mixinClassName) && !MIXIN_1122.equals(mixinClassName)) {
            return true;
        }
        if (mode == Mode.UNSUPPORTED) {
            throw new IllegalStateException(
                    "百世书：无法识别本体 JingJieBaoCunProcedure.execute 签名（仅支持 10.20 的 3 参或 11.22 的 6 参），"
                            + "拒绝静默跳过转世结算锚点。实际签名=" + foundDescriptors);
        }
        if (MIXIN_1020.equals(mixinClassName)) {
            return mode == Mode.V1020;
        }
        // UNREADABLE 时保留 1122 一条让 defaultRequire=1 在 Mixin 应用期显式报错，绝不双关静默跳过
        return mode == Mode.V1122 || mode == Mode.UNREADABLE;
    }

    private static ClassNode parseClassNode(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(
                node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }

    private synchronized void ensureDetected() {
        if (cachedMode != null) {
            return;
        }
        ClassNode node = loadTargetClassNode();
        if (node == null) {
            cachedMode = Mode.UNREADABLE;
            cachedDescriptors = List.of();
            return;
        }
        cachedDescriptors = executeDescriptors(node);
        cachedMode = detectMode(node);
        switch (cachedMode) {
            case V1020 -> LOG.info("百世书：检测到蛊真人本体 10.20 签名（3 参 execute），启用 JingJieBaoCunMixin");
            case V1122 -> LOG.info("百世书：检测到蛊真人本体 11.22 签名（6 参 execute），启用 JingJieBaoCun1122Mixin");
            case UNSUPPORTED -> LOG.error("百世书：本体 JingJieBaoCunProcedure.execute 签名不兼容，实际签名={}", cachedDescriptors);
            case UNREADABLE -> LOG.error("百世书：未能读取本体 JingJieBaoCunProcedure 字节码");
        }
    }

    private static ClassNode loadTargetClassNode() {
        try {
            ClassNode node = MixinService.getService()
                    .getBytecodeProvider()
                    .getClassNode(TARGET_CLASS, false);
            if (node != null) {
                return node;
            }
        } catch (Throwable primaryErr) {
            LOG.debug("百世书：getClassNode 读取 {} 失败，尝试资源流回退：{}", TARGET_CLASS, primaryErr.toString());
        }

        try (InputStream in = MixinService.getService().getResourceAsStream(TARGET_RESOURCE)) {
            if (in != null) {
                return parseClassNode(in.readAllBytes());
            }
        } catch (Throwable fallbackErr) {
            LOG.error("百世书：资源流读取 {} 字节码失败：{}", TARGET_RESOURCE, fallbackErr.toString());
            return null;
        }

        LOG.error("百世书：未能读取本体 {} 的字节码（getClassNode 与资源流均为空）", TARGET_CLASS);
        return null;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!MIXIN_1020.equals(mixinClassName) && !MIXIN_1122.equals(mixinClassName)) {
            return true;
        }
        ensureDetected();
        return decideApply(mixinClassName, cachedMode, cachedDescriptors);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
