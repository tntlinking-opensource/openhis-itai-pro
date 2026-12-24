/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.command;

import com.zxplat.domain.share.command.BatchCommand;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 发起住院申请命令：由门诊发起拟收治科室、入院诊断与来源信息，INSERT 新住院就诊。
 */
@Getter
@Setter
public class RequestInpatientAdmissionCommand extends BatchCommand<RequestInpatientAdmissionCommand.RequestInpatientAdmissionItemCommand> {

    /** 操作人主键。 */
    private Long operatorId;

    /** 单条申请项。 */
    @Getter
    @Setter
    public static class RequestInpatientAdmissionItemCommand {
        /** 源门诊就诊主键（写入住院头表 {@code amb_encounter_id}）。 */
        private Long ambEncounterId;
        /** 患者主键。 */
        private Long patientId;
        /** 拟收治科室主键。 */
        private Long targetDepartmentId;
        /** 申请医师主键。 */
        private Long requestDoctorId;
        /**
         * 意向主治医生主键（可选）。
         *
         * <p>有值时落活动 {@code ATTENDING_DOCTOR}；空则仅申请医生 {@code ADMITTER}。</p>
         */
        private Long attendingDoctorId;
        /** 意向病区位置主键（{@code LocationForm.WARD}）。 */
        private Long wardId;
        /** 入院来源编码（转诊等）。 */
        private String admitSourceCode;
        /** 入院途径编码。 */
        private String inWayCode;
        /**
         * 治疗类别字典码（医保 {@code trt_type}：1 西医 / 2.1 中医 / 2.2 民族医 / 3 中西医）。
         *
         * <p>门诊转住院采集后写入住院线头表，供登记回显与病案首页 autoFill；可空表示未指定。</p>
         */
        private String trtTypeCode;
        /** 病情优先级编码。 */
        private String priorityCode;
        /**
         * 入院办理意向（{@code ChargeIntent} code：{@code INSURANCE}/{@code SELF_PAY}）。
         *
         * <p>仅写入住院线提示款台；可空表示医生未指定。</p>
         */
        private String chargeIntent;
        /** 入院诊断明细（一律为住院线新建关联）。 */
        private List<AdmissionConditionItem> admissionDiagnoses;
    }
}
