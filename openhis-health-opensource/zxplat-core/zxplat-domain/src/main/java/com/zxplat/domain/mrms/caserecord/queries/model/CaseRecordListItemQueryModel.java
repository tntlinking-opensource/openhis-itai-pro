/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 病案列表行查询模型（DM-MRMS-001 §6）。
 *
 * <p>字段来自 {@code mrms_case_record} 列表冗余列，避免列表页 join 首页。</p>
 */
@Getter
@Setter
public class CaseRecordListItemQueryModel {

    /** 病案主档主键 {@code mrms_case_record.id}。 */
    private Long id;

    /** 住院就诊主键 {@code mrms_case_record.encounter_id}（列表 enrich 业务出院时间用）。 */
    private Long encounterId;

    /**
     * 患者主键 {@code mrms_case_record.patient_id}。
     *
     * <p>主档分页路径须带回，供病案首页「更多」打开病历/医嘱/费用清单等临床入口。</p>
     */
    private Long patientId;

    /** 院内病案号 {@code medcasno}，租户内唯一。 */
    private String medcasno;

    /** 患者姓名冗余 {@code psn_name}。 */
    private String psnName;

    /** 住院号冗余 {@code ipt_no}（{@code adm_encounter.bus_no}）。 */
    private String iptNo;

    /** 性别字典码冗余 {@code gend_code}。 */
    private String gendCode;

    /** 证件号码冗余 {@code certno}。 */
    private String certno;

    /** 入院时间冗余 {@code adm_time}。 */
    private LocalDateTime admTime;

    /** 出院时间冗余 {@code dscg_time}。 */
    private LocalDateTime dscgTime;

    /** 入院科室名称冗余 {@code adm_caty_name}。 */
    private String admCatyName;

    /** 出院科室名称冗余 {@code dscg_caty_name}。 */
    private String dscgCatyName;

    /** 主任/副主任医师姓名冗余 {@code chfdr_name}。 */
    private String chfdrName;

    /**
     * 出院主诊断名称摘要冗余 {@code main_diag_name}（来自首页 {@code discharge_main}）。
     *
     * <p>列表「出院诊断」优先首页诊断子表投影，本字段作回落；禁止入院诊断。</p>
     */
    private String mainDiagName;

    /** 病案工作流状态 code {@code status_code}。 */
    private String statusCode;

    /**
     * 最近更新人 {@code updated_by}。
     *
     * <p>待归档列表里即提交人，存 {@code zxplat_users.id}。</p>
     */
    private Long updatedBy;

    /** 4401 上传状态冗余 {@code chs_upload_status_code}（pending/success/failed/skipped；空表示未上传）。 */
    private String chsUploadStatusCode;

    /** 结算清单上传状态 {@code settle_upload_status_code}（0/1/2）。 */
    private String settleUploadStatusCode;

}
