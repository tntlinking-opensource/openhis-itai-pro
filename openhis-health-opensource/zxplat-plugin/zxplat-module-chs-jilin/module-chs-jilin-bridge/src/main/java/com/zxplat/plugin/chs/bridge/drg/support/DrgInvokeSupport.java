/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.drg.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.chs.domain.catalog.access.ChsInsuranceContractReader;
import com.zxplat.plugin.chs.domain.contract.ChsContractSnapshot;
import com.zxplat.plugin.chs.domain.drg.command.DrgQueryBaseCommand;
import com.zxplat.plugin.chs.domain.drg.command.QuerySettleListQc4104Command;
import com.zxplat.plugin.chs.domain.drg.constants.ChsDrgConstants;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.session.ChsSignCredentialResolver;
import com.zxplat.plugin.chs.gateway.support.ChsCurrentOperatorResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 【4104】结算清单质控查询出站公共支撑（吉林）。
 */
@Component
@RequiredArgsConstructor
public class DrgInvokeSupport {

    private final ChsInsuranceContractReader contractReader;
    private final ChsCurrentOperatorResolver currentOperatorResolver;
    private final ChsSignCredentialResolver signCredentialResolver;

    /**
     * 解析契约 bus_no。
     *
     * @param contractBusNo 契约编号
     * @param contractId    契约主键
     * @return 非空 bus_no
     */
    public String resolveBusNo(String contractBusNo, Long contractId) {
        ChsContractSnapshot contract = contractReader.requireContract(contractBusNo, contractId);
        return contractReader.requireContractBusNo(contract);
    }

    /**
     * 构建含签到凭证的出站上下文。
     *
     * @param command 查询命令
     * @return 出站上下文
     */
    public InvokeContext buildInvokeContext(DrgQueryBaseCommand command) {
        String insuplc = null;
        if (command != null) {
            insuplc = command.getInsuplcAdmdvs();
        }
        Long operatorId = currentOperatorResolver.requireOperatorId("请先登录后再查询医保质控信息");
        InvokeContext partial = InvokeContext.builder().operatorId(String.valueOf(operatorId)).build();
        String resolvedInsuplc = null;
        if (isNotEmpty(insuplc)) {
            resolvedInsuplc = insuplc.trim();
        }
        return InvokeContext.builder()
            .operatorId(signCredentialResolver.resolveOperatorId(partial))
            .operatorName(signCredentialResolver.resolveOperatorName(partial))
            .insuplcAdmdvs(resolvedInsuplc)
            .build();
    }

    /**
     * 校验并回填 4104 命令。
     *
     * @param command 4104 命令
     */
    public void validate4104(QuerySettleListQc4104Command command) {
        if (command == null) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "查询入参不能为空");
        }
        if (isEmpty(command.getSetlYm())) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "结算年月 setlYm 不能为空");
        }
        String trimmedYm = command.getSetlYm().trim();
        if (!trimmedYm.matches(ChsDrgConstants.SETL_YM_PATTERN)) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "结算年月格式应为 yyyyMM");
        }
        command.setSetlYm(trimmedYm);
        command.setPageNum(normalizePageNum(command.getPageNum()));
        command.setPageSize(normalizePageSize(command.getPageSize()));
        if (isNotEmpty(command.getSetlId())) {
            command.setSetlId(command.getSetlId().trim());
        }
        if (isNotEmpty(command.getPsnNo())) {
            command.setPsnNo(command.getPsnNo().trim());
        }
        if (isNotEmpty(command.getErrLv())) {
            command.setErrLv(command.getErrLv().trim());
        }
        if (isNotEmpty(command.getRetnFlag())) {
            command.setRetnFlag(command.getRetnFlag().trim());
        }
    }

    /**
     * 页码缺省回填。
     *
     * @param pageNum 调用方页码
     * @return 有效页码
     */
    private Integer normalizePageNum(Integer pageNum) {
        if (pageNum == null || pageNum < 1) {
            return ChsDrgConstants.DEFAULT_PAGE_NUM;
        }
        return pageNum;
    }

    /**
     * 页大小缺省回填。
     *
     * @param pageSize 调用方页大小
     * @return 有效页大小
     */
    private Integer normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return ChsDrgConstants.DEFAULT_PAGE_SIZE;
        }
        return pageSize;
    }
}
