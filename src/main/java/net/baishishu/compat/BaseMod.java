package net.baishishu.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 蛊真人本体适配层。全部走反射：百世书不把本体类型写进自己的公开签名，
 * 本体改名/缺字段时只会在适配层报错，不会让整个 mod 类加载失败。
 *
 * 证据（10.20 内嵌本体字节码）：
 *   getstatic GuzhenrenModVariables.PLAYER_VARIABLES : Ljava/util/function/Supplier;
 *   Entity.getData(Supplier)Ljava/lang/Object;
 *   checkcast GuzhenrenModVariables$PlayerVariables
 *   getfield/putfield PlayerVariables.<name>:D
 */
public final class BaseMod {
    public static final String VARS_CLASS = "net.guzhenren.network.GuzhenrenModVariables";
    public static final String PV_CLASS = "net.guzhenren.network.GuzhenrenModVariables$PlayerVariables";

    private static final Map<String, Field> FIELD_CACHE = new ConcurrentHashMap<>();
    private static Object supplier;
    private static Method getData;
    private static Method markSyncDirty;
    private static boolean failed;

    private BaseMod() {
    }

    private static boolean init() {
        if (failed) {
            return false;
        }
        if (supplier != null) {
            return true;
        }
        try {
            Class<?> vars = Class.forName(VARS_CLASS);
            Field f = vars.getField("PLAYER_VARIABLES");
            supplier = f.get(null);
            getData = Entity.class.getMethod("getData", java.util.function.Supplier.class);
            Class<?> pv = Class.forName(PV_CLASS);
            markSyncDirty = pv.getMethod("markSyncDirty");
            return true;
        } catch (Throwable t) {
            failed = true;
            net.baishishu.BaishishuMod.LOG.error("蛊真人本体适配失败：{}", t.toString());
            return false;
        }
    }

    /** 取本体玩家变量对象；本体缺失时返回 null。 */
    public static Object vars(Entity entity) {
        if (entity == null || !init()) {
            return null;
        }
        try {
            return getData.invoke(entity, supplier);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Field field(Object pv, String name) {
        if (pv == null) {
            return null;
        }
        String key = pv.getClass().getName() + "#" + name;
        Field cached = FIELD_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            Field f = pv.getClass().getField(name);
            f.setAccessible(true);
            FIELD_CACHE.put(key, f);
            return f;
        } catch (Throwable t) {
            FIELD_CACHE.put(key, MISSING);
            return null;
        }
    }

    private static final Field MISSING;

    static {
        try {
            Field f = BaseMod.class.getDeclaredField("failed");
            MISSING = f;
        } catch (Throwable t) {
            throw new ExceptionInInitializerError(t);
        }
    }

    public static double read(Entity entity, String name) {
        Object pv = vars(entity);
        Field f = field(pv, name);
        if (f == null || f == MISSING) {
            return 0;
        }
        try {
            return f.getDouble(pv);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean hasNumericField(Entity entity, String name) {
        Object pv = vars(entity);
        Field f = field(pv, name);
        return f != null && f != MISSING && f.getType() == double.class;
    }

    public static boolean readBool(Entity entity, String name) {
        Object pv = vars(entity);
        Field f = field(pv, name);
        if (f == null || f == MISSING) {
            return false;
        }
        try {
            return f.getBoolean(pv);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean write(Entity entity, String name, double value) {
        Object pv = vars(entity);
        Field f = field(pv, name);
        if (f == null || f == MISSING) {
            return false;
        }
        try {
            f.setDouble(pv, value);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void syncDirty(Object pv) {
        if (pv == null) {
            return;
        }
        try {
            if (markSyncDirty == null) {
                init();
            }
            if (markSyncDirty != null) {
                markSyncDirty.invoke(pv);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 当前转数（本体 zhuanshu）。 */
    public static int zhuan(Player player) {
        return (int) Math.floor(read(player, "zhuanshu"));
    }

    /** 当前境界阶段（本体 jieduan）。 */
    public static int rank(Player player) {
        return (int) Math.floor(read(player, "jieduan"));
    }

    public static boolean available() {
        return init();
    }
}
