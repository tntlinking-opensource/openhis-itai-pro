/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.procedure.queries;

import com.zxplat.domain.share.query.AbstractPageQuery;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 护士工作量统计读查询（DM-CLN-004 §6.2.10～6.2.11、DM-WKF-007 §6.2.20～6.2.22；AS-RPT-002）。
 *
 * <p>就诊 scope 与 SR/耗材定义 enrich 由
 * {@link com.zxplat.application.report.nurseworkload.support.NurseWorkloadLoader#prepareNurseWorkloadQueryScopes}
 * 预解析后写入本对象；Procedure/DeviceDispense QueryService 仅读本聚合表（B.6.4）。</p>
 */
@Getter
@Setter
public class NurseWorkloadPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 统计日起（闭区间；诊疗映射 {@code Procedure.recorded_time}，耗材映射业务时间自然日）。 */
    private LocalDate dateFrom;

    /** 统计日止（闭区间）。 */
    private LocalDate dateTo;

    /** 门诊/住院范围（{@link com.zxplat.domain.share.constants.NurseWorkloadConstants}）。 */
    private String encounterScope;

    /** 可选单护士：诊疗取 Procedure 主执行人；耗材取 preparer_id 或 performer_id（随开关）。优先于 {@link #practitionerIds}。 */
    private Long practitionerId;

    /**
     * 工作科室下人员主键集合（护士科室统计 / 选人钻取）。
     *
     * <p>{@code null} = 不按人员集合收窄；空列表 = 该科无人，读侧须返回空结果（禁止回落全院）。
     * 护士报表：普通护士按岗位 {@code adm_pr_assign.org_id}，巡回护士按登录科室
     * {@code Practitioner.org_id}（须 NS），剔平台 admin。
     * 医技报表选科<strong>不</strong>写本字段——改写 {@link #serviceRequestOrganizationIds}（申请执行科室）。</p>
     */
    private List<Long> practitionerIds;

    /**
     * 开立科室（{@code ChargeItem.requesting_org_id}）；非空时金额 enrich 仅匹配该科室账单行。
     *
     * <p>科室工作量按默认登录科室统计时由应用层置空，金额随执行护士归属汇总，不再按开立科室二次收窄。</p>
     */
    private Long requestingOrgId;

    /**
     * 解析后的就诊类别存储码（AMB / IMP）；由 Support 写入。
     *
     * <p>事实扫描优先按本字段做 Encounter.class EXISTS；有值时<strong>不</strong>依赖
     * {@link #resolvedEncounterScope} 巨型 IN。</p>
     */
    private String resolvedEncounterClassCode;

    /**
     * 显式就诊 id 集合（回落路径；护士工作量主路径通常为空列表）。
     *
     * <p>仅当未写 {@link #resolvedEncounterClassCode} 时 Criteria 才用本集合做 {@code encounter_id IN}。</p>
     */
    private List<Long> resolvedEncounterScope;

    /**
     * 耗材是否自动扣库（全局 {@code deviceAutoInventoryDeductSwich}）；由 Support 写入。
     *
     * <p>{@code false} → 统计 {@code PREPARED} + {@code preparer_id} + {@code prepare_time}；
     * {@code true} → {@code COMPLETED} + {@code performer_id} + {@code dispense_time}（空则回落 prepare_time）。</p>
     */
    private Boolean deviceAutoInventoryDeductEnabled;

    /**
     * {@code serviceRequestId → category_enum}；Support 按净执行事实 requestId 批量 enrich（禁月窗全就诊 SR）。
     */
    private Map<Long, String> categoryEnumByServiceRequestId;

    /** {@code deviceDefId → hvcm_flag}；Support 经 {@code DeviceDefinitionQueryService} 批量 enrich。 */
    private Map<Long, Boolean> hvcmFlagByDeviceDefId;

    /**
     * ServiceRequest 执行科 class 过滤模式（AS-RPT-002 / AS-RPT-019）。
     *
     * <p>{@link com.zxplat.domain.share.constants.NurseWorkloadConstants#SR_ORG_CLASS_MODE_EXCLUDE_TECH}：
     * 排除 {@code org_id} 属 TECH 的申请（护士工作量默认）。
     * {@link com.zxplat.domain.share.constants.NurseWorkloadConstants#SR_ORG_CLASS_MODE_ONLY_TECH}：
     * 仅保留 TECH 归属申请（医技工作量）。空则按排除 TECH 处理。</p>
     */
    private String serviceRequestOrgClassMode;

    /**
     * 医技已选工作科室时：按申请<strong>执行科室</strong> {@code ServiceRequest.org_id} 收窄。
     *
     * <p>{@code null} = 不按具体执行科再收窄（总览：凡 ONLY_TECH 即计）；
     * 非空 = {@code org_id ∈} 集合；空集合 = 恒空。
     * <strong>禁止</strong>用医技岗执行人集合冒充执行科室过滤（护士代执行仍归该执行科）。</p>
     */
    private Collection<Long> serviceRequestOrganizationIds;

    /**
     * 耗材发放房挂靠科室收窄（医技工作量选工作科室时）。
     *
     * <p>{@code null} = 不按挂靠科再收窄（总览：凡发放房挂靠/父科为 TECH 即计）；
     * 非空 = 发放房 {@code location.organization_id} 本级或父级命中集合；
     * 空集合 = 恒空结果。</p>
     *
     * <p>医技耗材归属轴是发放房挂靠科，<strong>禁止</strong>再套医技岗执行人集合
     * （护士在 TECH 房扣库仍归医技，不得进护士报表）。</p>
     */
    private Collection<Long> deviceDispenseLocationOrganizationIds;

    /**
     * 同窗内诊疗净执行事实缓存（{@code Procedure} 实体列表；{@code wkf_service_request}）。
     *
     * <p>由 {@link com.zxplat.domain.clinical.procedure.service.ProcedureQueryService}
     * 在首次加载后写入；同一次 HTTP 请求内汇总/页脚/卡片禁止重复扫库。禁止跨请求依赖。</p>
     */
    private transient List<?> cachedNetCompletedProceduresForRequest;

    /**
     * 同窗内药品执行净 COMPLETED 事实缓存（{@code request_table=med_medication_request}）。
     *
     * <p>与诊疗缓存分离，禁止混用；供药品合计独立块与页脚复用。</p>
     */
    private transient List<?> cachedNetCompletedMedicationProceduresForRequest;

    /**
     * 同窗内耗材候选发放事实缓存（{@code DeviceDispense} 实体列表）。
     *
     * <p>由 {@link com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService}
     * 写入；类型为 workflow 聚合实体，故用 {@code List<?>} 避免 clinical 包依赖 workflow 实体。</p>
     */
    private transient List<?> cachedNurseConsumableCandidatesForRequest;
}
