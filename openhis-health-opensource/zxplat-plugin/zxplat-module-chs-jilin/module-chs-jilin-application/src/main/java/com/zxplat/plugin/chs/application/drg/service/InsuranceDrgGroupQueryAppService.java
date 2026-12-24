/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.drg.service;

import com.zxplat.plugin.chs.domain.drg.access.Med4104QueryInvoker;
import com.zxplat.plugin.chs.domain.drg.command.QuerySettleListQc4104Command;
import com.zxplat.plugin.chs.domain.drg.result.DrgPlatformQueryResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 结算清单质控查询应用服务（{@code POST /api/app/insuranceDrgGroupQuery/*}）。
 *
 * <p>吉林基线仅提供 【4104】；内蒙古分组付费 3604–3607 见通辽模块同名服务。</p>
 */
@Service
@RequiredArgsConstructor
public class InsuranceDrgGroupQueryAppService {

    private final Med4104QueryInvoker med4104QueryInvoker;

    /**
     * 【4104】查询医疗保障基金结算清单质控结果。
     *
     * @param request 结算年月必填；可筛 setlId/psnNo/errLv/retnFlag
     * @return 质控行（含 detailinfo）
     */
    public DrgPlatformQueryResult querySettleQc4104(QuerySettleListQc4104Command request) {
        // Gate：setlYm / 分页由 bridge 校验回填
        // Cmd：出站 4104
        return med4104QueryInvoker.invoke(request);
    }
}
