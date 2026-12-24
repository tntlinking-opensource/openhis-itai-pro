/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.mapper;

import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterContext;
import com.zxplat.domain.infrastructure.integration.emr.EmrChsUploadAssembleExtension;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionIn.EmrChsUploadAssembleExtensionIn;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionOut.EmrChsUploadAssembleExtensionOut;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordHomepageDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案电子病历 → 医保 4701 入参映射。
 *
 * <p>正文取值全部来自 EMR 元数据 {@code chsKeys} 抽取结果（{@link EmrChsUploadAssembleExtension}），
 * 本类不猜测、不换算任何病历字段；仅把医保就诊标识 {@code mdtrt_id / psn_no / mdtrt_sn}
 * 以医保结算上下文为准覆盖进入院信息 {@code adminfo}。</p>
 */
@Component
@RequiredArgsConstructor
public class CaseRecord4701Mapper {

    private final EmrChsUploadAssembleExtension emrChsUploadAssembleExtension;
    private final CaseRecordHomepageDomainService homepageDomainService;

    /**
     * EMR 抽取能力是否已装配。
     *
     * @return 已启用则 true
     */
    public boolean isEmrAssembleEnabled() {
        return emrChsUploadAssembleExtension.isEnabled();
    }

    /**
     * 组装 4701 入参（节点名 → 单行 Map 或多行 List）；空节点不输出。
     *
     * @param record 病案主档（提供 patientId / encounterId）
     * @param insCtx 医保就诊上下文；可空（预览场景）
     * @return 4701 input 对象；{@code adminfo} 与各多行节点均无值时返回空 Map
     */
    public Map<String, Object> assemble(CaseRecord record, InsuranceEncounterContext insCtx) {
        EmrChsUploadAssembleExtensionOut emr = emrChsUploadAssembleExtension.assemble(
                new EmrChsUploadAssembleExtensionIn()
                        .setPatientId(record.getPatientId())
                        .setEncounterId(record.getEncounterId()));
        Map<String, Object> payload = new LinkedHashMap<>();
        Map<String, Object> adminfo = new LinkedHashMap<>(emr.getAdminfo());
        // 无已写病历、或已写病历未抽到任何医保键值时不出任何节点，避免只带就诊标识的空壳上传
        if (emr.getSourceDocumentCount() <= 0 || !hasExtractedContent(emr)) {
            return payload;
        }
        // 医保就诊标识以结算上下文为准；就医流水号缺省按 4401/4402 同口径（机构编码 + 住院号）
        if (insCtx != null) {
            putIfPresent(adminfo, "mdtrt_sn", resolveMdtrtSn(insCtx, record));
            putIfPresent(adminfo, "mdtrt_id", insCtx.getMdtrtId());
            putIfPresent(adminfo, "psn_no", insCtx.getPsnNo());
        }
        // 入院信息有值才输出该节点
        if (!adminfo.isEmpty()) {
            payload.put("adminfo", adminfo);
        }
        putRows(payload, "diseinfo", emr.getDiseinfo());
        putRows(payload, "coursrinfo", emr.getCoursrinfo());
        putRows(payload, "oprninfo", emr.getOprninfo());
        putRows(payload, "rescinfo", emr.getRescinfo());
        putRows(payload, "dieinfo", emr.getDieinfo());
        putRows(payload, "dscginfo", emr.getDscginfo());
        return payload;
    }

    /**
     * EMR 抽取结果是否含任一节点值。
     *
     * @param emr 抽取结果
     * @return 单行或多行节点任一非空则 true
     */
    private boolean hasExtractedContent(EmrChsUploadAssembleExtensionOut emr) {
        return !emr.getAdminfo().isEmpty()
                || !emr.getDiseinfo().isEmpty()
                || !emr.getCoursrinfo().isEmpty()
                || !emr.getOprninfo().isEmpty()
                || !emr.getRescinfo().isEmpty()
                || !emr.getDieinfo().isEmpty()
                || !emr.getDscginfo().isEmpty();
    }

    /**
     * 就医流水号：优先医保上下文，其次机构编码 + 住院号（与 4401/4402 同口径）。
     *
     * @param insCtx 医保就诊上下文
     * @param record 病案主档
     * @return 流水号；无法确定时 null
     */
    private String resolveMdtrtSn(InsuranceEncounterContext insCtx, CaseRecord record) {
        String fromCtx = trimToNull(insCtx.getMdtrtSn());
        // 上下文已带流水号，直接使用
        if (fromCtx != null) {
            return fromCtx;
        }
        String fixmedinsCode = trimToNull(insCtx.getFixmedinsCode());
        String iptNo = trimToNull(homepageDomainService.requireExistingByCaseRecordId(record.getId()).getIptNo());
        // 机构编码与住院号齐全才能拼出流水号，缺任一则交由校验层报缺
        if (fixmedinsCode == null || iptNo == null) {
            return null;
        }
        return fixmedinsCode + iptNo;
    }

    /**
     * 非空值才写入。
     *
     * @param target 目标 Map
     * @param key 参数码
     * @param value 值
     */
    private void putIfPresent(Map<String, Object> target, String key, String value) {
        String trimmed = trimToNull(value);
        // 空值不写入，避免覆盖 EMR 已抽到的值
        if (trimmed != null) {
            target.put(key, trimmed);
        }
    }

    /**
     * 多行节点非空才写入。
     *
     * @param target 4701 input
     * @param node 节点名
     * @param rows 行列表
     */
    private void putRows(Map<String, Object> target, String node, List<Map<String, Object>> rows) {
        // 无行的节点不输出
        if (rows != null && !rows.isEmpty()) {
            target.put(node, rows);
        }
    }
}
