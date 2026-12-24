/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries;

import com.zxplat.domain.share.query.AbstractPageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * 住院就诊上下文分页入参（替代 RM {@code InpatientInfoPageQuery}，读主表/EncounterQueryService）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class InpatientEncounterPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 病区主键；护士站/医生站按管辖病区收窄时使用。 */
    private Long wardId;
    /**
     * 住院科室主键；登记/入院列表按就诊 {@code organization_id} 等值筛选。
     *
     * <p>与医生站会话科室收窄无关；仅当调用方显式传入时生效。</p>
     */
    private Long organizationId;
    /**
     * 住院科室主键集合；手麻工作站按配置「手麻科室」多选收窄（{@code organization_id IN}）。
     *
     * <p>与 {@link #organizationId} 并存时优先本集合；空则不按多科收窄。</p>
     */
    private List<Long> organizationIds;
    /** 患者主键；按患者精确检索时使用。 */
    private Long patientId;
    /** 就诊状态持久化码（{@code status_enum}）；单状态筛选。 */
    private String statusEnum;
    /** 登记列表状态（与挂号/登记读侧队列语义对齐）。 */
    private String registrationListStatus;
    /** 登记列表状态多选（与 {@link #registrationListStatus} 语义一致，优先于单值）。 */
    private List<String> registrationListStatuses;
    /** 入院日期（单日）；与 {@link #admissionDateFrom}/{@link #admissionDateTo} 互斥时优先区间。 */
    private LocalDate admissionDate;
    /**
     * 入院日起（含自然日）；与 {@link #admissionDateTo} 组成闭区间，过滤 {@code startTime}。
     * 仅一侧有值时表示开放边界。
     */
    private LocalDate admissionDateFrom;
    /** 入院日止（含自然日）；语义同 {@link #admissionDateFrom}。 */
    private LocalDate admissionDateTo;
    /**
     * 出院日起（含自然日）；与 {@link #dischargeDateTo} 组成闭区间，过滤 {@code endTime}。
     * 仅一侧有值时表示开放边界；无 {@code endTime} 的在院就诊不命中出院区间。
     */
    private LocalDate dischargeDateFrom;
    /** 出院日止（含自然日）；语义同 {@link #dischargeDateFrom}。 */
    private LocalDate dischargeDateTo;
    /**
     * 为 {@code true} 时仅返回预交金页左侧队列可见就诊
     * （资格态：在院四态 + COMPLETED + DISCHARGED + CANCELLED；
     * 不在院三态另须 EXISTS 已收口预交金流水）。
     */
    private Boolean prepayEligibleOnly;
    /**
     * 是否在上下文组装时加载诊断快照（{@code diagnosisJson}）。
     *
     * <p>{@code false} 时跳过逐条诊断 enrich（预交金/登记卡片队列等无需诊断列的场景，防 N+1）。</p>
     */
    private Boolean includeDiagnosisSnapshot;
    /** 为 {@code true} 时激活护士站专用队列过滤（EXISTS 任务/在院口径）。 */
    private Boolean nurseStationQueue;
    /** 为 {@code true} 时激活住院医生站在院队列过滤（IMP + 在科状态 + 科室收窄）。 */
    private Boolean doctorStationQueue;
    /** 病房（house）主键；按病房进一步收窄床位视图。 */
    private Long houseId;
    /** 当前用户管辖病区 id 集合；多病区护士/医生工作台收窄。 */
    private List<Long> managedWardIds;
    /** 护士站任务页签过滤码（待执行/已执行等，与 AS 队列 tab 对齐）。 */
    private String nurseStationTaskFilter;
    /** 护士站医嘱执行日期；按执行计划日过滤任务队列。 */
    private LocalDate nurseStationExecutionDate;
    /** 就诊主键白名单（{@code IN}）；批量卡片/勾选回显场景。 */
    private Collection<Long> encounterIdsIn;
    /**
     * 护士站列表状态筛选码（已废止）。
     *
     * <p>空=默认在院；历史 {@code SETTLED_DISCHARGED} 已迁出，应用层应置 null。</p>
     */
    private String nurseStationStatusFilter;
    /**
     * 就诊状态持久化码集合（{@code status_enum IN}）。
     *
     * <p>护士站由应用层预解析；预交金与资格态求交；手麻工作站由 {@code stayScope} 解析后传入
     * （通用 {@code pageInpatientEncounterContexts} 路径须消费本字段，不可忽略）。</p>
     */
    private Collection<String> statusEnumIn;
    /**
     * 手麻「有手术」门槛：非空时 EXISTS 手术本体 ServiceRequest，状态须落在本集合。
     *
     * <p>手术站典型 {@code ACTIVE}/{@code VERIFIED}/{@code COMPLETED}；
     * 麻醉站典型 {@code VERIFIED}/{@code COMPLETED}。谓词对齐手术本体
     * （{@code procedureDefinitionId} 非空 / 类目 24 / 类目 52+{@code entrust_type=SURGERY}）。
     * 禁止再先扫全历史 IMP 再灌全量 SR 实体。</p>
     */
    private Collection<String> surgeryPresenceStatusEnumIn;
    /** 为 {@code true} 时仅返回结算队列候选就诊。 */
    private Boolean settleQueue;
    /** 结算队列页签码（与 {@code domain.share.constants} 队列 tab 常量对齐）。 */
    private String settleQueueTab;
}
