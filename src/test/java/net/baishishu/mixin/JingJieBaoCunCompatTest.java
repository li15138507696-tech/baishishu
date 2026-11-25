package net.baishishu.mixin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * {@code JingJieBaoCunProcedure} 双版本（10.20/10.4 三参 vs 11.22 六参）离线兼容性检查。
 * 覆盖合成 ClassNode 路由逻辑、真实本体 JAR 字节码核对以及 mixins.json 配置完整性。
 */
public final class JingJieBaoCunCompatTest {

    private static final String TARGET_ENTRY = "net/guzhenren/procedures/JingJieBaoCunProcedure.class";
    private static final String INNER_JAR_ENTRY = "META-INF/jarjar/guzhenren-0.1-neoforge-1.21.1.jar";
    private static final String PV_OWNER = "net/guzhenren/network/GuzhenrenModVariables$PlayerVariables";

    private static int checks;

    public static void main(String[] args) throws Exception {
        testSyntheticRouting();
        testRealBytecode();
        testMixinsConfig();
        System.out.println("JingJieBaoCunCompatTest passed (" + checks + " checks)");
    }

    private static void testSyntheticRouting() {
        ClassNode node1020 = syntheticClass(JingJieBaoCunMixinPlugin.DESC_1020);
        check(JingJieBaoCunMixinPlugin.detectMode(node1020) == JingJieBaoCunMixinPlugin.Mode.V1020,
                "3 参 execute 应识别为 V1020");
        check(JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1020, JingJieBaoCunMixinPlugin.Mode.V1020, List.of()),
                "V1020 应启用 JingJieBaoCunMixin");
        check(!JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1122, JingJieBaoCunMixinPlugin.Mode.V1020, List.of()),
                "V1020 应禁用 JingJieBaoCun1122Mixin");

        ClassNode node1122 = syntheticClass(JingJieBaoCunMixinPlugin.DESC_1122);
        check(JingJieBaoCunMixinPlugin.detectMode(node1122) == JingJieBaoCunMixinPlugin.Mode.V1122,
                "6 参 execute 应识别为 V1122");
        check(!JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1020, JingJieBaoCunMixinPlugin.Mode.V1122, List.of()),
                "V1122 应禁用 JingJieBaoCunMixin");
        check(JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1122, JingJieBaoCunMixinPlugin.Mode.V1122, List.of()),
                "V1122 应启用 JingJieBaoCun1122Mixin");

        String unknownDesc = "(Lnet/minecraft/world/entity/Entity;)V";
        ClassNode nodeUnknown = syntheticClass(unknownDesc);
        check(JingJieBaoCunMixinPlugin.detectMode(nodeUnknown) == JingJieBaoCunMixinPlugin.Mode.UNSUPPORTED,
                "未知 execute 签名应识别为 UNSUPPORTED");
        boolean threw = false;
        try {
            JingJieBaoCunMixinPlugin.decideApply(
                    JingJieBaoCunMixinPlugin.MIXIN_1020,
                    JingJieBaoCunMixinPlugin.Mode.UNSUPPORTED,
                    JingJieBaoCunMixinPlugin.executeDescriptors(nodeUnknown));
        } catch (IllegalStateException expected) {
            threw = true;
        }
        check(threw, "UNSUPPORTED 必须抛 IllegalStateException 阻断启动，绝不静默跳过");

        check(JingJieBaoCunMixinPlugin.detectMode(null) == JingJieBaoCunMixinPlugin.Mode.UNREADABLE,
                "null ClassNode 应返回 UNREADABLE");
        check(JingJieBaoCunMixinPlugin.detectModeFromBytes(new byte[0]) == JingJieBaoCunMixinPlugin.Mode.UNREADABLE,
                "空字节数组应返回 UNREADABLE");
        check(!JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1020, JingJieBaoCunMixinPlugin.Mode.UNREADABLE, List.of()),
                "UNREADABLE 时不应同时启用 10.20 Mixin");
        check(JingJieBaoCunMixinPlugin.decideApply(
                        JingJieBaoCunMixinPlugin.MIXIN_1122, JingJieBaoCunMixinPlugin.Mode.UNREADABLE, List.of()),
                "UNREADABLE 时应保留 11.22 Mixin 交由 defaultRequire=1 显式报错");
        check(JingJieBaoCunMixinPlugin.decideApply(
                        "net.baishishu.mixin.UnrelatedMixin", JingJieBaoCunMixinPlugin.Mode.UNSUPPORTED, List.of()),
                "非托管 Mixin 名称应直接放行");
    }

    private static void testRealBytecode() throws IOException {
        List<Path> candidates1020 = List.of(
                Path.of("D:/daima/mcmod/蛊真人本体/guzhenrn蛊真人模组本体10.20.jar"),
                Path.of("D:/cxdownload/guzhenrn蛊真人模组本体10.20.jar"),
                Path.of("D:/daima/mcmod/蛊真人本体/guzhenrn蛊真人模组本体10.4.jar"),
                Path.of("_analysis/gz_core_1020.jar")
        );
        int checked1020 = 0;
        for (Path path : candidates1020) {
            if (!Files.isRegularFile(path)) continue;
            byte[] bytes = readJingJieBytes(path);
            check(JingJieBaoCunMixinPlugin.detectModeFromBytes(bytes) == JingJieBaoCunMixinPlugin.Mode.V1020,
                    "真实字节码应识别为 V1020: " + path);
            check(countShiqiaoPutfields(bytes, JingJieBaoCunMixinPlugin.DESC_1020) == 2,
                    "10.20/10.4 execute(3参) 内 shiqiao:Z PUTFIELD 必须恰好 2 处: " + path);
            checked1020++;
        }
        check(checked1020 >= 1, "至少应找到一个 10.20/10.4 本体包进行真实字节码核对");

        List<Path> candidates1122 = List.of(
                Path.of("D:/cxdownload/guzhenren蛊真人11.22-宗门家族优化.jar"),
                Path.of("D:/daima/mcmod/蛊真人本体/guzhenren蛊真人11.22-宗门家族优化.jar")
        );
        int checked1122 = 0;
        for (Path path : candidates1122) {
            if (!Files.isRegularFile(path)) continue;
            byte[] bytes = readJingJieBytes(path);
            check(JingJieBaoCunMixinPlugin.detectModeFromBytes(bytes) == JingJieBaoCunMixinPlugin.Mode.V1122,
                    "真实字节码应识别为 V1122: " + path);
            check(countShiqiaoPutfields(bytes, JingJieBaoCunMixinPlugin.DESC_1122) == 2,
                    "11.22 execute(6参) 内 shiqiao:Z PUTFIELD 必须恰好 2 处: " + path);
            checked1122++;
        }
        check(checked1122 >= 1, "至少应找到一个 11.22 本体包进行真实字节码核对");
    }

    private static void testMixinsConfig() throws IOException {
        Path config = Path.of("src/main/resources/baishishu.mixins.json");
        check(Files.isRegularFile(config), "缺少 baishishu.mixins.json");
        String text = Files.readString(config, StandardCharsets.UTF_8);
        check(text.contains("net.baishishu.mixin.JingJieBaoCunMixinPlugin"),
                "mixins.json 必须注册 JingJieBaoCunMixinPlugin");
        check(text.contains("\"JingJieBaoCunMixin\""),
                "mixins.json 必须注册 JingJieBaoCunMixin");
        check(text.contains("\"JingJieBaoCun1122Mixin\""),
                "mixins.json 必须注册 JingJieBaoCun1122Mixin");
        check(Pattern.compile("\"defaultRequire\"\\s*:\\s*1").matcher(text).find(),
                "mixins.json 必须保持 defaultRequire = 1");
    }

    private static ClassNode syntheticClass(String executeDesc) {
        ClassNode node = new ClassNode();
        node.name = "net/guzhenren/procedures/JingJieBaoCunProcedure";
        MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "execute", executeDesc, null, null);
        node.methods.add(method);
        return node;
    }

    private static byte[] readJingJieBytes(Path jarPath) throws IOException {
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            ZipEntry direct = zip.getEntry(TARGET_ENTRY);
            if (direct != null) {
                try (var in = zip.getInputStream(direct)) {
                    return in.readAllBytes();
                }
            }
            ZipEntry inner = zip.getEntry(INNER_JAR_ENTRY);
            if (inner == null) {
                throw new AssertionError("JAR 中既无目标类也无内嵌本体 JAR: " + jarPath);
            }
            byte[] innerBytes;
            try (var in = zip.getInputStream(inner)) {
                innerBytes = in.readAllBytes();
            }
            try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(innerBytes))) {
                ZipEntry e;
                while ((e = zin.getNextEntry()) != null) {
                    if (TARGET_ENTRY.equals(e.getName())) {
                        return zin.readAllBytes();
                    }
                }
            }
        }
        throw new AssertionError("内嵌本体中未找到 " + TARGET_ENTRY + ": " + jarPath);
    }

    private static int countShiqiaoPutfields(byte[] classBytes, String executeDesc) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (!"execute".equals(m.name) || !executeDesc.equals(m.desc)) {
                continue;
            }
            int count = 0;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.PUTFIELD && insn instanceof FieldInsnNode fi) {
                    if (PV_OWNER.equals(fi.owner) && "shiqiao".equals(fi.name) && "Z".equals(fi.desc)) {
                        count++;
                    }
                }
            }
            return count;
        }
        throw new AssertionError("未找到目标签名 execute" + executeDesc);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) {
            throw new AssertionError(reason);
        }
        checks++;
    }
}
