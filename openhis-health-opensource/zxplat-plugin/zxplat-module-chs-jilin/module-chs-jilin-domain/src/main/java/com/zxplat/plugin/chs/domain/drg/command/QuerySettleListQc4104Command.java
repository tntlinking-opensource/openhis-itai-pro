/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.drg.command;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 【4104】医疗保障基金结算清单质控结果查询命令。
 *
 * <p>相对 3607 多 {@code psn_no}/{@code err_lv}/{@code retn_flag} 筛选；明细节点为 {@code detailinfo}。</p>
 */
@Data
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
public class QuerySettleListQc4104Command extends DrgQueryBaseCommand {

    /** 结算年月，格式 yyyyMM（规范必填）。 */
    private String setlYm;

    /** 结算 ID（可选）。 */
    private String setlId;

    /** 人员编号（可选）。 */
    private String psnNo;

    /** 错误等级（可选）。 */
    private String errLv;

    /** 回退标志（可选）。 */
    private String retnFlag;

    /** 当前页数；空则回填默认页码。 */
    private Integer pageNum;

    /** 本页数据量；空则回填默认页大小。 */
    private Integer pageSize;
}
