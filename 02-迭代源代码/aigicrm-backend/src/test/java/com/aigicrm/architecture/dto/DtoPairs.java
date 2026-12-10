package com.aigicrm.architecture.dto;

import java.util.List;

/**
 * 「实体 ↔ Request / Response」的登记簿（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 每清掉一个控制器，就在 {@link #REGISTERED} 里加一行，{@link DtoShapePinTest} 的三枚钉逐行跑。
 * 加一行就把 {@link #AT_LEAST} 加一：它只增不减，免得哪一行被悄悄删掉、钉变成空跑。
 */
public final class DtoPairs {

    /** 已登记的条数下限：现在是 1（只有自检用的那一行）；样板三个控制器清掉后是 4 */
    static final int AT_LEAST = 1;

    private static final List<DtoPair> REGISTERED = List.of(
            // 第一行是钉自检用的样例，一直在
            ShapeSamples.correct()
    );

    private DtoPairs() {
    }

    public static List<DtoPair> all() {
        return REGISTERED;
    }
}
