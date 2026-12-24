/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.dto;

import com.zxplat.application.outpatient.doctorstation.advice.dto.ServiceRequestDetailSummaryDto;
import com.zxplat.application.shared.advice.AdviceExtensionJsonParser.AdvicePackageChildItemDto;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 医嘱执行列表行（IF-IP-EXE-01，BR-IP-EXE-009/012）。
 *
 * <p>每行对应一条 VERIFIED 药/诊医嘱；四类槽位字段同构，列表按 {@code executeTab} 仅回传
 * 当前 Tab 对应类别且 {@code planTime ≤ executionDeadline} 的计划点，其余三类为空数组；
 * 医嘱展示字段与 bindItems 不因 Tab 切换而变化。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "医嘱执行列表行")
public class NurseStationOrderExecuteRowDto {

    /** 稳定行键：orderId + SOH + orderType。 */
    @Schema(description = "稳定行键")
    private String listRowKey;

    /** 医嘱/申请主键。 */
    @Schema(description = "医嘱/申请主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long orderId;

    /** 医嘱类型：MED_REQUEST / SERVICE_REQUEST。 */
    @Schema(description = "医嘱类型")
    private String orderType;

    /** 就诊主键。 */
    @Schema(description = "就诊主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long encounterId;

    /** 患者主键。 */
    @Schema(description = "患者主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long patientId;

    /** 请求状态 code。 */
    @Schema(description = "请求状态 code")
    private String statusEnum;

    /** 请求状态展示。 */
    @Schema(description = "请求状态展示")
    private String statusEnumText;

    /** 长临 code。 */
    @Schema(description = "长临 code")
    private String therapyEnum;

    /** 长临展示。 */
    @Schema(description = "长临展示")
    private String therapyEnumText;

    /** 诊疗类目 code（护理级别 26、嘱托 52 等；药品行 null）。 */
    @Schema(description = "诊疗类目 code；药品行 null")
    private String categoryEnum;

    /**
     * 类型列展示：药品/检验/检查/治疗/手术/麻醉/出院/转科/护理/嘱托等（与校对 OrderView 同源）。
     */
    @Schema(description = "类型列展示：药品/检验/检查/治疗/手术/麻醉/出院/转科/护理/嘱托等")
    private String orderKindDisplay;

    /** 医嘱展示摘要。 */
    @Schema(description = "医嘱展示摘要")
    private String adviceDisplayName;

    /**
     * 医嘱备注（药嘱/诊嘱 {@code remark}；护士站随医嘱内容展示）。
     */
    @Schema(description = "医嘱备注")
    private String remark;

    /** 规格展示。 */
    @Schema(description = "规格展示")
    private String specificationText;

    /**
     * 拆零比（目录 {@code package_unit_ratio}：1 包装 = N 拆零；仅药嘱；未维护时为 null）。
     */
    @Schema(description = "拆零比（1包装=N拆零）")
    private BigDecimal partPercent;

    /**
     * 包装装量后缀（如 {@code 1片x100}；仅药嘱；缺数据时为 null）。
     */
    @Schema(description = "包装装量后缀（如 1片x100）")
    private String packageSplitRatioText;

    /**
     * 包装单位展示名（目录包装单位术语；仅药嘱；缺数据时为 null）。
     * <p>摆药单等按一盒一点整包装计总量时使用，禁止前端写死「盒」。</p>
     */
    @Schema(description = "包装单位展示名（目录）")
    private String packageUnitDisplay;

    /** 剂量/数量展示（药嘱优先单次 dose）。 */
    @Schema(description = "剂量/数量展示（优先单次 dose）")
    private String dosageDisplay;

    /**
     * 开立总量展示（数量+单位；仅临时/出院带药有值；长期为 null）。
     * <p>摆药单/用药单「总量」列优先用本字段，禁止用 {@link #dosageDisplay}（每次量）冒充总量。</p>
     */
    @Schema(description = "开立总量展示（临时/出院带药）")
    private String quantityDisplay;

    /**
     * 日剂量友好展示（如 {@code 每日三片}；长期药且频次可解析每日次数时有值）。
     */
    @Schema(description = "日剂量展示（如 每日三片）")
    private String dailyDoseDisplay;

    /**
     * 首日/首次用量（仅长期药品；空=首次槽用常规单次量，BR-IP-ORD-030 / BR-IP-EXE-012）。
     * 库内为最小/拆零单位数量（执行首次槽与常规长嘱同路径）。
     */
    @Schema(description = "首日/首次用量（仅长期药品）")
    private BigDecimal firstDose;

    /** 首日用量单位编码（与 {@link #firstDose} 成对；最小/拆零单位码）。 */
    @Schema(description = "首日用量单位编码")
    private String firstDoseUnitCode;

    /** 首日用量单位展示名。 */
    @Schema(description = "首日用量单位展示名")
    private String firstDoseUnitName;

    /**
     * 分次剂量序列（计量、逗号分隔；可空；有值时剂量列可拼序列；BR-IP-EXE-012/040）。
     */
    @Schema(description = "分次剂量序列（计量）")
    private String doseSchedule;

    /**
     * 分次用量序列（拆零、逗号分隔；与 {@link #doseSchedule} 同序；BR-IP-EXE-012/040）。
     *
     * <p>空=执行侧走 {@code quantity}；有值仅改正算量（分槽取段），不改变执行/取消/不执行槽位集合规则。</p>
     */
    @Schema(description = "分次用量序列（拆零）")
    private String quantitySchedule;

    /** 用法展示。 */
    @Schema(description = "用法展示")
    private String usageDisplay;

    /**
     * 给药途径/用法编码（药嘱 {@code med_medication_request.method_code}；诊嘱为 null）。
     * <p>供前端按 code 筛选输液等途径，禁止依赖 {@link #usageDisplay} 文案分支。</p>
     */
    @Schema(description = "给药途径/用法编码（仅药嘱）")
    private String methodCode;

    /**
     * 是否输液/注射相关（药嘱 {@code med_medication_request.infusion_flag}；诊嘱为 null）。
     */
    @Schema(description = "是否输液/注射相关（仅药嘱）")
    private Boolean infusionFlag;

    /** 频次展示。 */
    @Schema(description = "频次展示")
    private String frequencyDisplay;

    /**
     * 频次编码（药嘱/诊嘱 {@code rate_code}；瓶签按每日次数拆张用，禁止前端用 frequencyDisplay 推断）。
     */
    @Schema(description = "频次编码（仅药/诊嘱）")
    private String rateCode;

    /**
     * 输液滴速编码（药嘱 {@code med_medication_request.speed_code}；诊嘱为 null）。
     */
    @Schema(description = "输液滴速编码（仅药嘱）")
    private String speedCode;

    /**
     * 输液滴速展示名（术语 {@code speed_code}；无码为空）。
     */
    @Schema(description = "输液滴速展示（仅药嘱）")
    private String speedDisplay;

    /** 开立时间（{@code req_opened_time}）。 */
    @Schema(description = "开立时间（req_opened_time）")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime reqOpenedTime;

    /** 签发时间（{@code req_authored_time}；仅追溯，列表按开立倒序）。 */
    @Schema(description = "签发时间（req_authored_time）")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime reqAuthoredTime;

    /** 停嘱时间（{@code stop_time}）。 */
    @Schema(description = "停嘱时间（stop_time）")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime stopTime;

    /** 开立医生姓名。 */
    @Schema(description = "开立医生姓名")
    private String requesterName;

    /** 停嘱人主键（{@code stopper_id}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "停嘱人主键")
    private Long stopperId;

    /** 停嘱人姓名。 */
    @Schema(description = "停嘱人姓名")
    private String stopperName;

    /**
     * 校对科室展示名（校对人岗位绑定病区 → {@code organization_id} 解析；**BR-IP-EXE-029**）。
     */
    @Schema(description = "校对科室展示名（执行科室）")
    private String performerCheckOrgDisplay;

    /**
     * 诊疗执行科室组织主键（{@code wkf_service_request.org_id}；空则回落 locationId；药嘱为空）。
     * <p>与医生站申请单「执行科室」同口径；打印中心检查/检验单按本字段去重筛选。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "诊疗执行科室组织主键")
    private Long executionOrgId;

    /**
     * 诊疗执行科室展示名（组织名；与 {@link #executionOrgId} 成对）。
     */
    @Schema(description = "诊疗执行科室展示名")
    private String executionOrgName;

    /**
     * 医技计划执行次数（仅执行科室=TECH 的诊疗行；非 TECH 为 null；BR-IP-ORD-038）。
     */
    @Schema(description = "医技计划执行次数（仅 TECH 诊疗）")
    private Integer techPlannedExecutionCount;

    /** 医技侧已完成次数（Procedure.org_id 落 TECH 共看轴）。 */
    @Schema(description = "医技侧已完成次数")
    private Integer techCompletedCount;

    /** 医技侧已取消次数（同 TECH 轴）。 */
    @Schema(description = "医技侧已取消次数")
    private Integer techCancelledCount;

    /** 药品成组号（{@code med_medication_request.group_id}；同组前端相邻展示；仅药嘱行有效，诊嘱为 null）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "药品成组号（仅药嘱）")
    private Long groupId;

    /**
     * companion「皮试检查」锚定的皮试药主键；药品行与无关诊疗为 null。
     * <p>仅用于列表与皮试药聚邻展示；执行/取消执行仍按本行 orderId 独立操作。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "皮试检查关联的皮试药 requestId")
    private Long basedOnMedicationRequestId;

    /**
     * 术前嘱托锚定的术式 ServiceRequest 主键；非挂靠术式嘱托为 null。
     * <p>仅用于列表与主术式聚邻展示；执行仍按本行 orderId 独立操作。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "术前嘱托关联的术式 requestId")
    private Long basedOnServiceRequestId;

    /**
     * 嘱托细分类型（{@code entrust_type_enum}；SURGERY=手术嘱托，走「手术」筛选）。
     * <p>非嘱托行为 null；前端项目类型分轨用，禁止仅靠 orderKindDisplay 判断。</p>
     */
    @Schema(description = "嘱托细分类型（SURGERY / SELF_BROUGHT_MED）")
    private String entrustTypeEnum;

    /** 待执行槽位。 */
    @Schema(description = "待执行槽位")
    private List<NurseStationOrderExecuteSlotDto> pendingSlots;

    /** 已执行槽位。 */
    @Schema(description = "已执行槽位")
    private List<NurseStationOrderExecuteSlotDto> executedSlots;

    /** 不执行槽位。 */
    @Schema(description = "不执行槽位")
    private List<NurseStationOrderExecuteSlotDto> skippedSlots;

    /** 已取消执行槽位。 */
    @Schema(description = "已取消执行槽位")
    private List<NurseStationOrderExecuteSlotDto> cancelledSlots;

    /** 绑定项；无模板时为 []。 */
    @Schema(description = "绑定项")
    private List<NurseStationOrderExecuteBindItemDto> bindItems;

    /**
     * 诊疗套餐子项（活动定义子表；检查/检验申请单打印「明细」列）。
     * <p>页面医嘱执行列表不展示；仅供打印等下游消费。</p>
     */
    @Schema(description = "诊疗套餐子项（打印用，列表不展示）")
    private List<AdvicePackageChildItemDto> packageChildren;

    /**
     * 服务申请明细摘要（部位/标本；检查/检验申请单打印）。
     * <p>页面医嘱执行列表不展示；仅供打印等下游消费。</p>
     */
    @Schema(description = "服务申请明细摘要（打印用，列表不展示）")
    private List<ServiceRequestDetailSummaryDto> serviceRequestDetails;

    /** 是否中药饮片方。 */
    @Schema(description = "是否中药饮片方")
    private Boolean tcmFlag;

    /** 处方号。 */
    @Schema(description = "处方号")
    private String prescriptionNo;

    /**
     * 申请业务号（药/诊 {@code bus_no}）。
     *
     * <p>检验采血贴条码与 LIS 外发 {@code applyNo} 同源：优先本字段，缺省回落 {@link #orderId}。</p>
     */
    @Schema(description = "申请业务号（采血贴/LIS applyNo）")
    private String busNo;

    /** 方内全部药品申请 id（整方执行扩行）。 */
    @Schema(description = "方内药品申请 id 列表")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> lineRequestIds;

    /** 代煎标志。 */
    @Schema(description = "代煎标志")
    private Boolean sufferingFlag;

    /** 中药付数。 */
    @Schema(description = "中药付数")
    private java.math.BigDecimal chineseHerbsDoseQuantity;

    /**
     * 是否命中单位领用剩余规则（BR-IP-EXE-038：一盒一点或拆零下限）；未命中为 false/null。
     */
    @Schema(description = "是否命中单位领用剩余规则（一盒一点/拆零下限）")
    private Boolean oralPackageBatchInventoryApplied;

    /**
     * 已吃拆零量（当前领用单位口径；BR-IP-EXE-038：单次领入 − min(剩余, 单次领入)）。
     */
    @Schema(description = "已吃拆零量（当前领用单位）")
    private BigDecimal oralPackageConsumedSplitQuantity;

    /** 剩余拆零量。 */
    @Schema(description = "剩余拆零量")
    private BigDecimal oralPackageRemainSplitQuantity;

    /** 拆零单位展示（目录拆零单位 code/名）。 */
    @Schema(description = "拆零单位展示")
    private String oralPackageSplitUnitDisplay;

    /** 预计下次领用日（下一盒/下一拆零单位）；无可空。 */
    @Schema(description = "预计下次领用日")
    @JsonFormat(pattern = GeneralSharedConstants.DATE_DISPLAY_PATTERN)
    private java.time.LocalDate oralPackageNextClaimDate;

    /** 诊疗活动定义主键（检验行；供采血贴合管分组）。 */
    @Schema(description = "诊疗活动定义主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long activityDefinitionId;

    /**
     * 诊疗目录业务编码（{@code wkf_activity_definition.bus_no}；药嘱为空）。
     *
     * <p>采血费等内置项前端按本字段识别，勿与申请 {@link #busNo}（LIS applyNo）混淆。</p>
     */
    @Schema(description = "诊疗目录业务编码（与申请 busNo 不同）")
    private String catalogBusNo;

    /** 合管检验设备主键；未配置合管时为 null。 */
    @Schema(description = "合管检验设备主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long specimenTubeMergeDeviceId;

    /** 合管组序号（从1起；未合管为null）。 */
    @Schema(description = "合管组序号（从1起；未合管为null）")
    private Integer specimenTubeMergeGroupNo;

    /**
     * 合管耗材对应的采血管颜色文案（如「紫」；来自合管配置耗材名，供采血贴标记）。
     */
    @Schema(description = "采血管颜色文案（合管耗材）")
    private String tubeColorText;

    /**
     * 医嘱优先级 code（加急为 {@code EM}；采血贴印「急」用）。
     */
    @Schema(description = "医嘱优先级 code（加急=EM）")
    private String priorityEnum;

    /**
     * 是否皮试药（仅药嘱；{@code med_medication_request.skin_test_flag}）。
     */
    @Schema(description = "是否皮试药（仅药嘱）")
    private Boolean skinTestFlag;

    /**
     * 皮试临床状态 code（仅皮试药且护士已登记时有值；如 {@code active}=阳性）。
     */
    @Schema(description = "皮试临床状态 code（仅皮试药）")
    private String skinTestOutcomeCode;

    /**
     * 皮试临床状态展示文案（如 阳性 / 阴性）；列表跟在药名后展示。
     */
    @Schema(description = "皮试临床状态展示文案（仅皮试药）")
    private String skinTestOutcomeText;

    /**
     * 手术本体只读（巡回护士工作站负责校执；普通护士站签发后即可见但不可执行）。
     *
     * <p>true 时前端禁选执行槽；术前嘱托等关联行恒为 false/null。</p>
     */
    @Schema(description = "手术本体只读（普通护士站不可执行）")
    private Boolean surgeryBodyReadOnly;
}
