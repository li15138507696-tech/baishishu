package net.baishishu.settle;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 转世结算事务的阶段（B1-01 状态机）。
 *
 * <p>持久化用的是 {@link #id()}，<b>不是</b> {@code ordinal()}：枚举顺序将来若调整，
 * 旧 WAL 记录仍然可读。改动枚举时只许新增，不许改已有 id 的数字。
 *
 * <p>状态机约束：
 * <ul>
 *   <li>正常路径只能相邻前进，禁止倒退；</li>
 *   <li>任何非终态都可以因为「无法证明数据一致」进入 {@link #NEEDS_REVIEW}；</li>
 *   <li>{@link #NEEDS_REVIEW} 只能由管理员按证据恢复到某个结算阶段，<b>不允许直接跳到
 *       {@link #COMPLETED}</b>——那等于绕过实际结算（规则 10）；</li>
 *   <li>{@link #CANCELLED} 只在「可证明本体未发生转世」时使用，且是终态。</li>
 * </ul>
 */
public enum SettlementPhase {
    CAPTURED(1),
    RESET_CONFIRMED(2),
    REWARDS_PREPARED(3),
    REWARDS_COMMITTED(4),
    NEW_LIFE_STARTED(5),
    COMPLETED(6),
    NEEDS_REVIEW(7),
    CANCELLED(8);

    /** 正常路径（不含异常分支）。 */
    public static final List<SettlementPhase> HAPPY_PATH = List.of(
            CAPTURED, RESET_CONFIRMED, REWARDS_PREPARED, REWARDS_COMMITTED, NEW_LIFE_STARTED, COMPLETED);

    private static final Map<SettlementPhase, Set<SettlementPhase>> ALLOWED;

    static {
        EnumMap<SettlementPhase, Set<SettlementPhase>> m = new EnumMap<>(SettlementPhase.class);
        m.put(CAPTURED, EnumSet.of(RESET_CONFIRMED, NEEDS_REVIEW, CANCELLED));
        m.put(RESET_CONFIRMED, EnumSet.of(REWARDS_PREPARED, NEEDS_REVIEW));
        m.put(REWARDS_PREPARED, EnumSet.of(REWARDS_COMMITTED, NEEDS_REVIEW));
        m.put(REWARDS_COMMITTED, EnumSet.of(NEW_LIFE_STARTED, NEEDS_REVIEW));
        m.put(NEW_LIFE_STARTED, EnumSet.of(COMPLETED, NEEDS_REVIEW));
        m.put(COMPLETED, EnumSet.of(NEEDS_REVIEW));
        // 管理员恢复：只能回到"某个结算阶段"或作废，不能直接 COMPLETED。
        m.put(NEEDS_REVIEW, EnumSet.of(RESET_CONFIRMED, REWARDS_PREPARED, REWARDS_COMMITTED,
                NEW_LIFE_STARTED, CANCELLED));
        m.put(CANCELLED, EnumSet.noneOf(SettlementPhase.class));
        ALLOWED = Collections.unmodifiableMap(m);
    }

    private final int id;

    SettlementPhase(int id) {
        this.id = id;
    }

    /** 持久化编号（WAL 用这个，不用 ordinal）。 */
    public int id() {
        return id;
    }

    /** COMPLETED 与 CANCELLED 是终态；NEEDS_REVIEW 不算终态（可被管理员恢复）。 */
    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }

    /**
     * 是否阻止同一玩家开新事务。
     * NEEDS_REVIEW 也阻止：规则要求「防止同一玩家同时存在两笔未完成转世事务」。
     */
    public boolean blocksNewTransaction() {
        return !isTerminal();
    }

    public Set<SettlementPhase> allowedNext() {
        return ALLOWED.get(this);
    }

    public boolean canAdvanceTo(SettlementPhase target) {
        if (target == null) {
            return false;
        }
        if (target == this) {
            // 幂等：重复写同一阶段是允许的（崩溃后重放会重复落一条记录）。
            return true;
        }
        return ALLOWED.get(this).contains(target);
    }

    public static SettlementPhase byId(int id) {
        for (SettlementPhase p : values()) {
            if (p.id == id) {
                return p;
            }
        }
        throw new IllegalArgumentException("未知的结算阶段 id：" + id);
    }
}
