import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;

public class ScanPointFields {
    public static void main(String[] args) throws Exception {
        Set<String> fields = Set.of("zuida_jingli", "niantou_zhida", "niantou_rongliang",
                "qiyun_shangxian", "shouyuan");
        try (var paths = Files.walk(Path.of(args[0]))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".class")).toList()) {
                ClassReader reader = new ClassReader(Files.readAllBytes(path));
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public MethodVisitor visitMethod(int access, String name, String desc,
                            String signature, String[] exceptions) {
                        Set<String> written = new TreeSet<>();
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override public void visitFieldInsn(int opcode, String owner, String field, String d) {
                                if (opcode == Opcodes.PUTFIELD && fields.contains(field)) written.add(field);
                            }
                            @Override public void visitEnd() {
                                if (!written.isEmpty()) System.out.println(reader.getClassName() + " " + name + desc + " " + written);
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
    }
}
