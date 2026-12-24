/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.loader;

import com.zxplat.plugin.chs.domain.inpatient.command.IpAdmissionCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpEncounterCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpEncounterPlatformCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpPreSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpRevokeFeeDetailCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;

/** 住院医保结算 HIS 上下文加载（bridge 实现） */
public interface IpSettleContextLoader {

    /**
     * 补全住院预结算编排上下文（2301/2303 前置）。
     *
     * @param command 调用方已填写的预结算命令
     * @return 补全后的结算上下文
     */
    IpSettleContext enrichPreSettle(IpPreSettleCommand command);

    /**
     * 组装出院办理上下文（2402/2405）：就诊、科室、诊断、参保身份。
     *
     * <p>不加载收费明细。2402 报文不含费用行，禁止走 {@link #enrichPreSettle} 的套餐/目录装载。</p>
     *
     * @param command 预结算快照上的就诊、契约、险种与结算模式
     * @return 费用行为空的出院上下文
     */
    IpSettleContext enrichDischargeForSettle(IpPreSettleCommand command);

    /**
     * 补全住院入院登记编排上下文（2401 前置）。
     *
     * @param command 调用方已填写的入院命令
     * @return 补全后的结算上下文
     */
    IpSettleContext enrichAdmission(IpAdmissionCommand command);

    /**
     * 补全住院就诊平台信息（2403 等前置）。
     *
     * @param command 调用方已填写的就诊命令
     * @return 补全后的平台就诊命令
     */
    IpEncounterPlatformCommand enrichEncounterPlatform(IpEncounterCommand command);

    /**
     * 补全住院费用撤销编排上下文（2302 前置）。
     *
     * @param command 调用方已填写的撤销命令
     * @return 补全后的撤销命令
     */
    IpRevokeFeeDetailCommand enrichRevokeFeeDetail(IpRevokeFeeDetailCommand command);
}
