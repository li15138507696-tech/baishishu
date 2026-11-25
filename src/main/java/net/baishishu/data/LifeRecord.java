package net.baishishu.data;

import java.util.LinkedHashMap;
import java.util.Map;

/** 一世的历史摘要。只存摘要，不存逐刻数据；分页同步由界面负责。 */
public final class LifeRecord {
    public long life;
    public String reason = "";
    /** 结算时的修为境界（本体 jieduan）。 */
    public int rank;
    /** 结算时的转数（本体 zhuanshu）。 */
    public int zhuan;
    /** 本世有效新增熟练度（按流派，拦截时累加，未乘百世书倍率）。 */
    public final Map<String, Double> schoolGain = new LinkedHashMap<>();
    /** 本世功绩明细（条目→分数）。 */
    public final Map<String, Integer> merit = new LinkedHashMap<>();
    public int meritTotal;
    public String challenge = "";
    public boolean challengeDone;
    public String signature = "";
    public String basics = "";
    public final Map<String, Integer> pointAllocation = new LinkedHashMap<>();
    public long settledAt;
    /** 结算定格的五域生平（未接入五域库时保持空默认值）。 */
    public LifeBio bio = new LifeBio();
    /** 古风结世评语。 */
    public String epitaph = "";

    public String topSchool() {
        String best = null;
        double bestV = 0;
        for (Map.Entry<String, Double> e : schoolGain.entrySet()) {
            if (e.getValue() > bestV) {
                best = e.getKey();
                bestV = e.getValue();
            }
        }
        return best == null ? "" : best;
    }
}
