/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.scheme.drg.assembler;

import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.domain.drg.command.QuerySettleListQc4104Command;
import com.zxplat.plugin.chs.gateway.scheme.drg.model.Med4104Input;

/**
 * 【4104】结算清单质控查询 {@code input.data} 组装（吉林基线）。
 */
public final class DrgPlatformInputAssembler {

    private DrgPlatformInputAssembler() {
    }

    /**
     * 组装 4104 入参。
     *
     * @param command 已回填分页缺省的命令
     * @return 平台 input
     */
    public static Med4104Input assemble4104(QuerySettleListQc4104Command command) {
        Med4104Input.Med4104Data data = new Med4104Input.Med4104Data()
            .setSetlYm(command.getSetlYm().trim())
            .setPageNum(command.getPageNum())
            .setPageSize(command.getPageSize());
        if (isNotEmpty(command.getSetlId())) {
            data.setSetlId(command.getSetlId().trim());
        }
        if (isNotEmpty(command.getPsnNo())) {
            data.setPsnNo(command.getPsnNo().trim());
        }
        if (isNotEmpty(command.getErrLv())) {
            data.setErrLv(command.getErrLv().trim());
        }
        if (isNotEmpty(command.getRetnFlag())) {
            data.setRetnFlag(command.getRetnFlag().trim());
        }
        Med4104Input input = new Med4104Input();
        input.setData(data);
        return input;
    }
}
