/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.mapper;

import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookLineView;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeDataBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookLineBody;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * CQS 响应 data → 医生站 Hook 摘要视图。
 */
@Component
public class CqsHookSummaryMapper {

    /**
     * 成功体映射。
     *
     * @param data CQS data
     * @return 摘要
     */
    public OutpatientCompleteHookSummary toSummary(CqsHookInvokeDataBody data) {
        OutpatientCompleteHookSummary summary = new OutpatientCompleteHookSummary();
        if (data == null) {
            summary.setDegraded(true);
            summary.setErrorMessage("CQS 返回空 data");
            return summary;
        }
        summary.setIdempotencyKey(data.getIdempotencyKey());
        summary.setGateAdvice(data.getGateAdvice());
        summary.setComplianceCount(data.getComplianceCount());
        summary.setUnderGroupCount(data.getUnderGroupCount());
        summary.setBlockCount(data.getBlockCount());
        summary.setUnderGroupDisclaimer(data.getUnderGroupDisclaimer());
        summary.setReportId(data.getReportId());
        if (Boolean.TRUE.equals(data.getDegraded())) {
            summary.setDegraded(true);
        } else {
            summary.setDegraded(false);
        }
        summary.setComplianceLines(mapLines(data.getComplianceLines()));
        summary.setUnderGroupLines(mapLines(data.getUnderGroupLines()));
        return summary;
    }

    /**
     * 降级摘要。
     *
     * @param errorCode 错误码
     * @param message   说明
     * @return 摘要
     */
    public OutpatientCompleteHookSummary toDegraded(String errorCode, String message) {
        OutpatientCompleteHookSummary summary = new OutpatientCompleteHookSummary();
        summary.setDegraded(true);
        summary.setErrorCode(errorCode);
        summary.setErrorMessage(message);
        return summary;
    }

    /**
     * 行列表映射。
     *
     * @param lines CQS 行
     * @return 视图行
     */
    private static List<OutpatientCompleteHookLineView> mapLines(List<CqsHookLineBody> lines) {
        List<OutpatientCompleteHookLineView> result = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        for (CqsHookLineBody line : lines) {
            if (line == null) {
                continue;
            }
            OutpatientCompleteHookLineView view = new OutpatientCompleteHookLineView();
            // 映射：CQS severity → 医生站 level 展示字段
            view.setLevel(line.getSeverity());
            view.setRuleCode(line.getRuleCode());
            view.setMessage(line.getMessage());
            view.setExternalEncounterId(line.getExternalEncounterId());
            result.add(view);
        }
        return result;
    }
}
