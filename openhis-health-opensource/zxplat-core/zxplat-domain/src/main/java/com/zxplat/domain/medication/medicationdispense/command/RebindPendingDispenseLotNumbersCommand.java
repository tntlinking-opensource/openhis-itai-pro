/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationdispense.command;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 待发/已汇总发放行批号重绑命令（汇总领药 / 汇总核发前同批净可用对账）。
 *
 * <p>仅允许 {@code PREPARATION}/{@code SUMMARIZED}；不改状态、不扣库。</p>
 */
@Getter
@Setter
public class RebindPendingDispenseLotNumbersCommand {

    /** 操作人标识（审计）。 */
    private Long operatorId;

    /** 待重绑行（发放主键 + 目标批号）。 */
    private List<Item> items = new ArrayList<>();

    /**
     * 单行批号重绑项。
     */
    @Getter
    @Setter
    public static class Item {
        /** 发放单主键。 */
        private Long dispenseId;
        /** 对账后锚定批号（非空 trim）。 */
        private String lotNumber;
    }
}
