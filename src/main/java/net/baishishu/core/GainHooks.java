package net.baishishu.core;

import net.baishishu.data.PlayerScroll;
import net.minecraft.world.entity.player.Player;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 熟练度写入钩子。被生成的 mixin 在「已分类为正常收益」的 putfield 处调用。
 *
 * 只做三件事：
 *  1. 把增量 delta = value - old 交给功绩记账（未乘倍率）；
 *  2. 按本世快照倍率缩放增量后写回（保留原生门槛：只缩放本次增量，不改旧值）；
 *  3. 找不到玩家身份时按原值写入（安全回退，不放大也不拦截）。
 */
public final class GainHooks {
    private static final Map<Object, WeakReference<Player>> OWNERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private GainHooks() {
    }

    public static void bind(Object playerVariables, Player player) {
        if (playerVariables != null && player != null) {
            OWNERS.put(playerVariables, new WeakReference<>(player));
        }
    }

    public static Player ownerOf(Object playerVariables) {
        WeakReference<Player> ref = OWNERS.get(playerVariables);
        return ref == null ? null : ref.get();
    }

    /** 供生成代码使用：按倍率写回一个 double 字段。 */
    public static void write(Object pv, String field, double value) {
        Player player = ownerOf(pv);
        if (player == null) {
            setRaw(pv, field, value);
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            // 创造/旁观不计进度：原值写入，不记账、不缩放。
            setRaw(pv, field, value);
            return;
        }
        double old = getRaw(pv, field);
        double delta = value - old;
        if (delta <= 0) {
            // 负增量、重置、管理员赋值：原样保留，不拦不改，也不记功绩。
            setRaw(pv, field, value);
            return;
        }
        SchoolId school = SchoolId.of(field);
        if (school == null) {
            setRaw(pv, field, value);
            return;
        }
        PlayerScroll scroll = ScrollService.peek(player);
        if (scroll != null) {
            scroll.addGain(school.id(), delta);
        }
        double mult = ScrollService.multiplier(player, school.id());
        setRaw(pv, field, old + delta * mult);
    }

    private static double getRaw(Object pv, String field) {
        try {
            java.lang.reflect.Field f = pv.getClass().getField(field);
            return f.getDouble(pv);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void setRaw(Object pv, String field, double value) {
        try {
            java.lang.reflect.Field f = pv.getClass().getField(field);
            f.setDouble(pv, value);
        } catch (Throwable ignored) {
        }
    }

    /** 字段名 → 流派 id（liupai_jiandao → jiandao）。 */
    public record SchoolId(String id) {
        public static SchoolId of(String field) {
            if (field == null || !field.startsWith("liupai_") && !field.startsWith("Liupai_")) {
                return null;
            }
            Schools.School s = Schools.byField(field);
            return s == null ? null : new SchoolId(s.id());
        }
    }
}
