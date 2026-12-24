/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.settlement.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleChargeLine;
import com.zxplat.plugin.chs.domain.medicalinfo.result.MedicalInfoQueryResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 2301 多行批撞平台重复主键后的快速恢复：按 5204 已有流水分割「已在平台 / 仍待传」。
 *
 * <p>全量重复时旧二分会打满近 2N 次出站；一次 5204 即可本地对齐已存在行，只补缺失。</p>
 */
public final class ChsIp2301DuplicateRecoverySupport {

    private ChsIp2301DuplicateRecoverySupport() {
    }

    /**
     * 按平台已有 feedetl_sn 分割待传批。
     *
     * @param batchLines  撞重复的待传行
     * @param platformSns 5204 查到的流水集合；可空
     * @return 已在平台行 + 仍待传行
     */
    public static Partition partitionByPlatformFeedetlSns(
        List<IpSettleChargeLine> batchLines,
        Set<String> platformSns) {
        List<IpSettleChargeLine> onPlatform = new ArrayList<>();
        List<IpSettleChargeLine> missing = new ArrayList<>();
        // Gate：无平台集合 → 全部视为待传（交回调用方兜底）
        if (platformSns == null || platformSns.isEmpty()) {
            if (batchLines != null) {
                for (IpSettleChargeLine line : batchLines) {
                    if (line != null) {
                        missing.add(line);
                    }
                }
            }
            return new Partition(onPlatform, missing);
        }
        // Gate：无待传行
        if (batchLines == null || batchLines.isEmpty()) {
            return new Partition(onPlatform, missing);
        }
        for (IpSettleChargeLine line : batchLines) {
            // 跳过空行
            if (line == null || isEmpty(line.getFeedetlSn())) {
                continue;
            }
            String sn = line.getFeedetlSn().trim();
            // Asm：平台已有 → 本地对齐；否则仍出站
            if (platformSns.contains(sn)) {
                onPlatform.add(line);
            } else {
                missing.add(line);
            }
        }
        return new Partition(onPlatform, missing);
    }

    /**
     * 从 5204 行结果抽取 feedetl_sn 集合。
     *
     * @param result 5204 查询结果；可空
     * @return 非空流水号集合；无行时为空集
     */
    public static Set<String> extractFeedetlSns(MedicalInfoQueryResult result) {
        Set<String> sns = new HashSet<>();
        // Gate：无结果
        if (result == null || result.getRows() == null || result.getRows().isEmpty()) {
            return sns;
        }
        for (Map<String, Object> row : result.getRows()) {
            // 跳过空行
            if (row == null || row.isEmpty()) {
                continue;
            }
            String sn = firstNonBlank(
                row.get("feedetl_sn"),
                row.get("feedetlSn"),
                row.get("FEEDETL_SN"));
            // Gate：无流水号
            if (isEmpty(sn)) {
                continue;
            }
            sns.add(sn.trim());
        }
        return sns;
    }

    /**
     * 取第一个非空白字符串。
     *
     * @param values 候选值
     * @return 修剪后的串；全空则 null
     */
    private static String firstNonBlank(Object... values) {
        // Gate：无候选
        if (values == null) {
            return null;
        }
        for (Object value : values) {
            // 跳过空
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (isNotEmpty(text) && !"null".equalsIgnoreCase(text)) {
                return text;
            }
        }
        return null;
    }

    /**
     * 5204 分割结果。
     *
     * @param onPlatform 平台已有、仅须本地标 UPLOADED
     * @param missing    平台没有、仍须 2301
     */
    public record Partition(
        List<IpSettleChargeLine> onPlatform,
        List<IpSettleChargeLine> missing) {
    }
}
