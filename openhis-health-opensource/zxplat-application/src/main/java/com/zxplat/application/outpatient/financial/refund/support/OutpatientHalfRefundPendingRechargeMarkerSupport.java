/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.support;

import com.zxplat.application.outpatient.financial.refund.support.OutpatientHalfRefundPreservedClinicalSyncSupport.PreservedClinicalRedoPlan;
import com.zxplat.application.outpatient.financial.refund.support.OutpatientHalfRefundPreservedLineRegenerator.PreservedSourceSpec;
import com.zxplat.domain.share.constants.OutpatientRefundConstants;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 医保半退第一步完成后，把「待重收保留源 + 自动再发计划」编码进逆向单 {@code issuer_enum}，
 * 供第二步重收（自动重开+收费）解析；禁止医生手开。
 */
@Component
public class OutpatientHalfRefundPendingRechargeMarkerSupport {

    /**
     * 编码待重收标记。
     *
     * @param preservedSpecs 保留源规格
     * @param redoPlan       整行保留自动再发/再执行计划；可空
     * @return 非空标记串；无保留源时返回 null
     */
    public String encode(
        List<PreservedSourceSpec> preservedSpecs,
        PreservedClinicalRedoPlan redoPlan
    ) {
        // Gate：无保留源则不写待重收标记。
        if (preservedSpecs == null || preservedSpecs.isEmpty()) {
            return null;
        }
        StringBuilder preservedPart = new StringBuilder();
        for (PreservedSourceSpec spec : preservedSpecs) {
            if (spec == null || spec.getSourceChargeItemId() == null) {
                continue;
            }
            if (preservedPart.length() > 0) {
                preservedPart.append(',');
            }
            preservedPart.append(spec.getSourceChargeItemId());
            // Asm：数量半退保留量挂在源主键后，整行复刻省略。
            if (spec.getPreservedQuantity() != null) {
                preservedPart.append(':');
                preservedPart.append(spec.getPreservedQuantity().toPlainString());
            }
        }
        if (preservedPart.length() == 0) {
            return null;
        }
        StringBuilder marker = new StringBuilder();
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_PENDING_PREFIX);
        marker.append(preservedPart);
        // Asm：再发计划三段，便于重收步无需重放临床撤销。
        Set<Long> medIds = null;
        Set<Long> deviceIds = null;
        Set<Long> serviceIds = null;
        // Pre：无计划则三段为空串，重收步仍可只做重开+收费。
        if (redoPlan != null) {
            medIds = redoPlan.getSourceIdsNeedMedRedispensed();
            deviceIds = redoPlan.getSourceIdsNeedDeviceReexecute();
            serviceIds = redoPlan.getSourceIdsNeedServiceReexecute();
        }
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SEGMENT_SEP);
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_MED_PREFIX);
        marker.append(this.joinIds(medIds));
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SEGMENT_SEP);
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_DEVICE_PREFIX);
        marker.append(this.joinIds(deviceIds));
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SEGMENT_SEP);
        marker.append(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SERVICE_PREFIX);
        marker.append(this.joinIds(serviceIds));
        return marker.toString();
    }

    /**
     * 是否为医保半退待重收标记。
     *
     * @param issuerEnum 逆向单 issuer_enum
     * @return true=待重收
     */
    public boolean isPendingMarker(String issuerEnum) {
        if (StringUtils.isEmpty(issuerEnum)) {
            return false;
        }
        return issuerEnum.startsWith(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_PENDING_PREFIX);
    }

    /**
     * 解析保留源规格。
     *
     * @param issuerEnum 逆向单 issuer_enum
     * @return 规格列表；非待重收标记时为空
     */
    public List<PreservedSourceSpec> parsePreservedSpecs(String issuerEnum) {
        ParsedMarker parsed = this.parse(issuerEnum);
        if (parsed == null) {
            return Collections.emptyList();
        }
        return parsed.preservedSpecs;
    }

    /**
     * 解析自动再发/再执行计划。
     *
     * @param issuerEnum 逆向单 issuer_enum
     * @return 计划；非待重收标记时为空计划
     */
    public PreservedClinicalRedoPlan parseRedoPlan(String issuerEnum) {
        ParsedMarker parsed = this.parse(issuerEnum);
        if (parsed == null) {
            return new PreservedClinicalRedoPlan();
        }
        return parsed.redoPlan;
    }

    /**
     * 解析完整标记。
     *
     * @param issuerEnum 逆向单 issuer_enum
     * @return 解析结果；非标记时 null
     */
    private ParsedMarker parse(String issuerEnum) {
        // Gate：前缀不匹配则不是待重收标记。
        if (!this.isPendingMarker(issuerEnum)) {
            return null;
        }
        String body = issuerEnum.substring(OutpatientRefundConstants.ISSUER_HALF_RECHARGE_PENDING_PREFIX.length());
        String[] segments = body.split("\\" + OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SEGMENT_SEP, -1);
        if (segments.length == 0 || StringUtils.isEmpty(segments[0])) {
            return null;
        }
        List<PreservedSourceSpec> specs = new ArrayList<>();
        String[] sourceTokens = segments[0].split(",");
        for (String token : sourceTokens) {
            if (StringUtils.isEmpty(token)) {
                continue;
            }
            String trimmed = token.trim();
            int colon = trimmed.indexOf(':');
            // Asm：无冒号=整行复刻；有冒号=数量半退保留量。
            if (colon < 0) {
                Long sourceId = this.parseLongOrNull(trimmed);
                if (sourceId != null) {
                    specs.add(new PreservedSourceSpec(sourceId, null));
                }
                continue;
            }
            Long sourceId = this.parseLongOrNull(trimmed.substring(0, colon));
            BigDecimal qty = this.parseDecimalOrNull(trimmed.substring(colon + 1));
            if (sourceId != null) {
                specs.add(new PreservedSourceSpec(sourceId, qty));
            }
        }
        if (specs.isEmpty()) {
            return null;
        }
        PreservedClinicalRedoPlan plan = new PreservedClinicalRedoPlan();
        if (segments.length > 1) {
            plan.getSourceIdsNeedMedRedispensed().addAll(
                this.parseIdSet(segments[1], OutpatientRefundConstants.ISSUER_HALF_RECHARGE_MED_PREFIX));
        }
        if (segments.length > 2) {
            plan.getSourceIdsNeedDeviceReexecute().addAll(
                this.parseIdSet(segments[2], OutpatientRefundConstants.ISSUER_HALF_RECHARGE_DEVICE_PREFIX));
        }
        if (segments.length > 3) {
            plan.getSourceIdsNeedServiceReexecute().addAll(
                this.parseIdSet(segments[3], OutpatientRefundConstants.ISSUER_HALF_RECHARGE_SERVICE_PREFIX));
        }
        ParsedMarker parsed = new ParsedMarker();
        parsed.preservedSpecs = specs;
        parsed.redoPlan = plan;
        return parsed;
    }

    /**
     * 解析带前缀的 id 列表段。
     *
     * @param segment 段文本
     * @param prefix  期望前缀
     * @return id 集合
     */
    private Set<Long> parseIdSet(String segment, String prefix) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (StringUtils.isEmpty(segment) || StringUtils.isEmpty(prefix) || !segment.startsWith(prefix)) {
            return ids;
        }
        String body = segment.substring(prefix.length());
        if (StringUtils.isEmpty(body)) {
            return ids;
        }
        String[] tokens = body.split(",");
        for (String token : tokens) {
            Long id = this.parseLongOrNull(token);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * 拼接 id 列表（空则空串）。
     *
     * @param ids id 集合
     * @return 逗号串
     */
    private String joinIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    /**
     * 解析 Long；非法时 null。
     *
     * @param raw 文本
     * @return Long 或 null
     */
    private Long parseLongOrNull(String raw) {
        if (StringUtils.isEmpty(raw)) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 解析 BigDecimal；非法时 null。
     *
     * @param raw 文本
     * @return BigDecimal 或 null
     */
    private BigDecimal parseDecimalOrNull(String raw) {
        if (StringUtils.isEmpty(raw)) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 标记解析结果。
     */
    private static final class ParsedMarker {
        /** 保留源规格。 */
        private List<PreservedSourceSpec> preservedSpecs = Collections.emptyList();
        /** 自动再发计划。 */
        private PreservedClinicalRedoPlan redoPlan = new PreservedClinicalRedoPlan();
    }
}
