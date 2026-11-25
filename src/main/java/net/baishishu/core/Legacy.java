package net.baishishu.core;

import java.util.List;

/** 传承定义。id 为稳定标识，持久化只用 id，改文案不影响存档。 */
public record Legacy(
        String id,
        Kind kind,
        String name,
        int cost,
        String summary,
        String effect,
        String cost_,
        /** 需要的流派选择数（专修 1、三道 3、基础流派加成 1，其余 0）。 */
        int schoolPicks,
        /** 补给物品 "id|count" 列表，仅补给类使用。 */
        List<String> items,
        /** 是否仅在 11.22 {@code guzhenren_library} 可用时开放。 */
        boolean libraryOnly
) {
    public Legacy(
            String id,
            Kind kind,
            String name,
            int cost,
            String summary,
            String effect,
            String cost_,
            int schoolPicks,
            List<String> items
    ) {
        this(id, kind, name, cost, summary, effect, cost_, schoolPicks, items, false);
    }

    public enum Kind {
        SIGNATURE, BASIC
    }
}
