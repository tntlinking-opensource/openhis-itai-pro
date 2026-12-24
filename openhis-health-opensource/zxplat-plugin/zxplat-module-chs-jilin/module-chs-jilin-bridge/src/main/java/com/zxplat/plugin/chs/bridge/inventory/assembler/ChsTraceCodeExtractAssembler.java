/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inventory.assembler;

import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberRecordQueryModel;
import com.zxplat.domain.share.constants.GeneralSharedConstants;

import java.util.ArrayList;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * CHS 进销存上报追溯码提取静态辅助（无 IO、无 Spring 依赖）。
 *
 * <p>3505/3506 的 {@code drugtracinfo} <strong>只认</strong>追溯子表已落库的 OUT/IN 流水
 * （BR-INV-TRC-005）：禁止用发放行 {@code trace_no} 冒充已出库，避免主档未扣仍上传。</p>
 */
public final class ChsTraceCodeExtractAssembler {

    /**
     * 禁止实例化。
     */
    private ChsTraceCodeExtractAssembler() {
    }

    /**
     * 提取 OUT 方向追溯码（3505 销售）。
     *
     * <p>{@code traceNoFromDispense} 仅保留调用方兼容参数，<strong>不再参与取码</strong>；
     * 真源为子表 OUT 流水（按方向/单号过滤）。</p>
     *
     * @param traceNoFromDispense 发放行逗号串（兼容保留，忽略）
     * @param flowRecords         子表流水读模型
     * @param flowDirectionOut    OUT 方向 code
     * @param busNo               业务单号（可空则不过滤）
     * @return 已出库流水上的追溯码列表；无流水则空列表
     */
    public static List<String> extractOutboundCodes(
        String traceNoFromDispense,
        List<TraceNumberRecordQueryModel> flowRecords,
        String flowDirectionOut,
        String busNo
    ) {
        // traceNoFromDispense 故意忽略：3505 只认子表 OUT，禁止业务行冒充已出库
        return filterFlowRecordTraceNos(flowRecords, flowDirectionOut, null, busNo);
    }

    /**
     * 提取退药 IN 方向追溯码（3506 销售退货）。
     *
     * <p>同 3505：只认退药 IN 流水，不用发放行码冒充已回库。</p>
     *
     * @param traceNoFromDispense 发放行逗号串（兼容保留，忽略）
     * @param flowRecords         子表流水
     * @param flowDirectionIn     IN 方向 code
     * @param returnOperationType 退药操作类型 code
     * @param busNo               业务单号
     * @return 已回库流水上的追溯码列表；无流水则空列表
     */
    public static List<String> extractReturnInCodes(
        String traceNoFromDispense,
        List<TraceNumberRecordQueryModel> flowRecords,
        String flowDirectionIn,
        String returnOperationType,
        String busNo
    ) {
        // traceNoFromDispense 故意忽略：3506 只认子表 IN
        return filterFlowRecordTraceNos(flowRecords, flowDirectionIn, returnOperationType, busNo);
    }

    /**
     * 逗号串拆码（清床合并等仍可能读发放行净码时复用）。
     *
     * @param traceNoCommaString 逗号串
     * @return 非空码列表
     */
    public static List<String> splitTraceNoCommaString(String traceNoCommaString) {
        List<String> codes = new ArrayList<>();
        if (isEmpty(traceNoCommaString)) {
            return codes;
        }
        String[] parts = traceNoCommaString.split(GeneralSharedConstants.COMMA);
        for (String part : parts) {
            String normalized = trimToNull(part);
            if (normalized != null) {
                codes.add(normalized);
            }
        }
        return codes;
    }

    /**
     * 按方向/操作类型/单号过滤子表流水追溯码。
     *
     * @param flowRecords   流水读模型
     * @param flowDirection 轨迹方向（可空则不过滤）
     * @param operationType 操作类型（可空则不过滤）
     * @param busNo         业务单号（可空则不过滤）
     * @return 追溯码列表
     */
    private static List<String> filterFlowRecordTraceNos(
        List<TraceNumberRecordQueryModel> flowRecords,
        String flowDirection,
        String operationType,
        String busNo
    ) {
        List<String> codes = new ArrayList<>();
        if (flowRecords == null || flowRecords.isEmpty()) {
            return codes;
        }
        for (TraceNumberRecordQueryModel row : flowRecords) {
            if (row == null || isEmpty(row.getTraceNo())) {
                continue;
            }
            // 方向不符：跳过本行流水
            if (isNotEmpty(flowDirection)
                && !flowDirection.equals(row.getRecordDirectionEnum())) {
                continue;
            }
            // 操作类型不符：跳过本行流水
            if (isNotEmpty(operationType)
                && !operationType.equals(row.getOperationType())) {
                continue;
            }
            // 单号不符：跳过本行流水
            if (isNotEmpty(busNo) && !busNo.equals(row.getBusNo())) {
                continue;
            }
            codes.add(row.getTraceNo().trim());
        }
        return codes;
    }
}
