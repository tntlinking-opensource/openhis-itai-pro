/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.advice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.outpatient.doctorstation.advice.dto.ServiceRequestDetailSummaryDto;
import com.zxplat.application.shared.advice.AdviceExtensionJsonParser.AdvicePackageChildItemDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * IF-IP-DOR-10：医生站医嘱统一列表行（与 AS-IP-DOR-003-SDD §3.2、AS BR-ORD-019 对齐）。
 *
 * <p>类型锚点：仅使用 {@code productDefinitionId} + {@code productTableName}（与 IF-IP-DOR-11 一致的三张<strong>定义表</strong>物理名），
 * 不下发 {@code MEDICATION}/{@code SERVICE} 等间接资源类型码。</p>
 *
 * <p>部分字段在底层实体尚未投影皮试结果、拆零比等时允许为 {@code null}，由装配层按域模型演进逐步补全。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "医生站医嘱统一列表行")
public class InpatientDoctorStationAdviceRowDto {

    /**
     * 稳定行键：{@code requestId} + U+0001(SOH) + {@code productTableName}（A.9.1）。
     * 前端表格 rowKey、勾选与签发目标定位均依赖此键，禁止仅用 requestId（药/诊表不同会碰撞）。
     */
    @Schema(description = "稳定行键：requestId + SOH(U+0001) + productTableName")
    private String listRowKey;

    /** 医嘱请求主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "医嘱请求主键")
    private Long requestId;

    /** 住院就诊主键（与列表/暂存请求 encounterId 一致，用于门控与收费锚点）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 就诊标识。 */
    @Schema(description = "就诊标识")
    private Long encounterId;

    /** 患者主键（与医生站患者卡片一致，AppService 须与读模型快照比对）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 患者标识。 */
    @Schema(description = "患者标识")
    private Long patientId;

    /** 与 IF-IP-DOR-11 对齐的目录定义主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 产品定义主键（与 productTableName 成对）。 */
    @Schema(description = "产品定义主键（与 productTableName 成对）")
    private Long productDefinitionId;

    /**
     * 定义层物理表名（住院医生站仅两张：{@code med_medication_definition}、{@code wkf_activity_definition}；
     * 与 IF-IP-DOR-11 目录、签发目标 {@code productTableName} 同口径，不下发间接资源类型码）。
     */
    @Schema(description = "产品定义表名：med_medication_definition / wkf_activity_definition")
    private String productTableName;

    /**
     * 产品业务编码（药品/诊疗目录 {@code bus_no}）。
     *
     * <p>诊疗内置项（皮试/代煎/采血费）前端按本字段识别，勿再依赖展示名。</p>
     */
    @Schema(description = "产品业务编码 bus_no")
    private String productBusNo;

    @Schema(description = "医嘱展示名")
    /** 规格或大小展示。 */
    private String adviceDisplayName;

    @Schema(description = "规格或大小展示")
    private String specificationText;

    @Schema(description = "请求数量")
    /** 请求数量。 */
    private BigDecimal quantity;

    /** 请求单位编码。 */
    @Schema(description = "请求单位编码")
    private String unitCode;

    /** 请求单位展示名。 */
    @Schema(description = "请求单位展示名")
    private String unitName;

    /** 计划执行次数（诊疗临嘱）。 */
    @Schema(description = "计划执行次数（诊疗临嘱）")
    private Integer executionCount;

    /**
     * 医技计划执行次数（仅执行科室 class=TECH 的诊疗行有值；口径同医技站 {@code plannedExecutionCount}，
     * 长嘱强制 1；非 TECH 行为 null）。
     */
    @Schema(description = "医技计划执行次数（仅 TECH 执行科诊疗）")
    private Integer techPlannedExecutionCount;

    /**
     * 医技侧已完成次数（{@code cln_procedure} 且 {@code org_id} 落在 SR 执行科共看可见轴内、
     * 状态 COMPLETED；未配置共看则仅本科；非 TECH 行为 null）。
     */
    @Schema(description = "医技侧已完成次数（仅 TECH 执行科诊疗）")
    private Integer techCompletedCount;

    /**
     * 医技侧已取消次数（同共看 TECH 轴；CANCEL/历史 ABORTED；非 TECH 行为 null）。
     */
    @Schema(description = "医技侧已取消次数（仅 TECH 执行科诊疗）")
    private Integer techCancelledCount;

    /** 单次剂量（药品）。 */
    @Schema(description = "单次剂量（药品）")
    private BigDecimal dose;

    /** 剂量单位编码。 */
    @Schema(description = "剂量单位编码")
    private String doseUnitCode;

    /** 剂量单位展示名。 */
    @Schema(description = "剂量单位展示名")
    private String doseUnitName;

    /**
     * 单次剂量展示串：最小单位为主，必要时括号内附计量单位（如 {@code 1支(2ml)/次}）；
     * 计量与最小单位相同时无括号（如 {@code 1片/次}）。
     */
    @Schema(description = "单次剂量展示串（最小单位为主，括号附计量；单位相同时无括号）")
    private String dosageDisplay;

    /**
     * 日剂量友好展示（如 {@code 每日三片}；长期药且频次可解析每日次数时有值）。
     */
    @Schema(description = "日剂量展示（如 每日三片）")
    private String dailyDoseDisplay;

    /** 单次剂量对应的最小（拆零）单位数量；单位相同或无法换算时为 null。 */
    @Schema(description = "单次剂量对应的最小单位数量")
    private BigDecimal splitDose;

    /** 最小单位编码。 */
    @Schema(description = "最小单位编码")
    private String splitDoseUnitCode;

    /** 最小单位展示名。 */
    @Schema(description = "最小单位展示名")
    private String splitDoseUnitName;

    /**
     * 首日/首次用量（仅长期药品；可空；BR-IP-ORD-030）。
     */
    @Schema(description = "首日/首次用量（仅长期）")
    private BigDecimal firstDose;

    /** 首日用量单位编码。 */
    @Schema(description = "首日用量单位编码")
    private String firstDoseUnitCode;

    /** 首日用量单位展示名。 */
    @Schema(description = "首日用量单位展示名")
    private String firstDoseUnitName;

    /**
     * 分次剂量序列（计量、逗号分隔；仅长期药；可空；有值时剂量列走序列展示；BR-IP-ORD-037）。
     */
    @Schema(description = "分次剂量序列（计量；仅长期）")
    private String doseSchedule;

    /**
     * 分次用量序列（拆零、逗号分隔；与 {@link #doseSchedule} 同序；空=执行侧走 quantity）。
     */
    @Schema(description = "分次用量序列（拆零；仅长期）")
    private String quantitySchedule;

    /** 给药途径/用法编码。 */
    @Schema(description = "给药途径/用法编码")
    private String methodCode;

    /** 用法展示名。 */
    @Schema(description = "用法展示名")
    private String methodName;

    /** 用药频次编码。 */
    @Schema(description = "用药频次编码")
    private String rateCode;

    /** 频次展示名。 */
    @Schema(description = "频次展示名")
    private String rateName;

    /** 产品批号。 */
    @Schema(description = "产品批号")
    private String lotNumber;

    /** 用药天数。 */
    @Schema(description = "用药天数")
    private Integer dispensePerDuration;

    /**
     * 拆零比（目录 {@code package_unit_ratio}：1 包装 = N 拆零；未维护时为 null，禁止前端自行推算）。
     */
    @Schema(description = "拆零比（1包装=N拆零）")
    private BigDecimal partPercent;

    /**
     * 包装装量后缀（如 {@code 1片x100}；与规格拼接为 {@code 5mg1片x100}；缺数据时为 null）。
     */
    @Schema(description = "包装装量后缀（如 1片x100）")
    private String packageSplitRatioText;

    /**
     * 执行科室或发药库位主键：诊疗行优先 {@code ServiceRequest.org_id}（执行科室组织），
     * 无 org 时回落 {@code location_id}；药品行为 {@code perform_location}（库位）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "执行科室或发药库位主键（诊疗=组织，药品=库位）")
    private Long performLocationId;

    /**
     * 执行科室或发药库位展示名：诊疗行为组织名称（与门诊 IF-DOR-10 同口径，供列表扩展行展示执行科室）；
     * 药品行为库位名。
     */
    @Schema(description = "执行科室或发药库位展示名")
    private String performLocationName;

    /**
     * 护士执行后发放单主库位 id（同医嘱多条发放时取发放主键最小的一条；未执行或无发放时为 {@code null}）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "护士执行后发药库位 id（发放主键升序首条）")
    private Long fifoDispenseLocationId;

    @Schema(description = "护士执行后发药库位名称")
    /** 诊断定义名称。 */
    private String fifoDispenseLocationName;

    @Schema(description = "诊断定义名称")
    private String conditionDefinitionName;

    /**
     * 绑定就诊诊断主键有序串（药品/诊疗请求均映射各自表的 {@code encounter_diagnosis_ids}；有序，首位为主诊断）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "绑定就诊诊断主键有序串")
    private String encounterDiagnosisIds;

    /** 是否皮试。 */
    @Schema(description = "是否皮试")
    private Boolean skinTestFlag;

    /** 皮试标志展示文案。 */
    @Schema(description = "皮试标志展示文案")
    private String skinTestFlagText;

    /**
     * 基药标识（药典 {@code basic_flag}；列表/编辑卡只读提示）。
     */
    @Schema(description = "是否基药（目录维护；开立只读提示）")
    private Boolean basicFlag;

    /** 是否注射或输液相关。 */
    @Schema(description = "是否注射或输液相关")
    private Boolean injectionFlag;

    /** 注射标志展示文案。 */
    @Schema(description = "注射标志展示文案")
    private String injectionFlagText;

    /** 皮试结果编码。 */
    @Schema(description = "皮试结果编码")
    private String skinTestOutcomeCode;

    /** 皮试结果展示文案。 */
    @Schema(description = "皮试结果展示文案")
    private String skinTestOutcomeText;

    /**
     * 是否建议换批追加皮试检查（长嘱皮试药：发放批号 ≠ 最新皮试登记批号）。
     * 仅软提示，不强制 IF-IP-DOR-27。
     */
    @Schema(description = "是否建议换批追加皮试检查")
    private Boolean needAppendSkinTestFlag;

    /**
     * companion「皮试检查」锚定的皮试药主键（{@code based_on → med_medication_request}）；
     * 药品行与非皮试诊疗行为 null。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "皮试检查关联的皮试药 requestId")
    private Long basedOnMedicationRequestId;

    /**
     * companion「皮试检查」关联皮试药展示标签（药名 + 规格，便于列表一眼看出给哪味药）；药品行为 null。
     */
    @Schema(description = "皮试检查关联的皮试药名称（可含规格）")
    private String skinTestLinkedMedicationName;

    /** 处方号。 */
    @Schema(description = "处方号")
    private String prescriptionNo;

    /** 药品成组号（同组展示相邻；仅药品行有效）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 药品成组号。 */
    @Schema(description = "药品成组号")
    private Long groupId;

    /**
     * 是否中药饮片行（{@code med_medication_request.tcm_flag}）。
     * <p>病案首页医嘱列表按此码把同方饮片合并为一行；禁止用展示文案判断。</p>
     */
    @Schema(description = "是否中药饮片行")
    private Boolean tcmFlag;

    /** 中药付数。 */
    @Schema(description = "中药付数")
    private Integer chineseHerbsDoseQuantity;

    /** 是否代煎。 */
    @Schema(description = "是否代煎")
    private Boolean decoctionDelegatedFlag;

    /** 用药说明编码。 */
    @Schema(description = "用药说明编码")
    private String dosageInstructionCode;

    /** 用药说明展示名。 */
    @Schema(description = "用药说明展示名")
    private String dosageInstructionText;

    /** 滴速编码。 */
    @Schema(description = "滴速编码")
    private String speedCode;

    /** 滴速展示名。 */
    @Schema(description = "滴速展示名")
    private String speedName;

    /** 前置诊疗申请主键（皮试等 based_on 锚定 wkf_service_request 时回填）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 前置服务申请主键。 */
    @Schema(description = "前置服务申请主键")
    private Long basedOnServiceRequestId;

    /** 备注。 */
    @Schema(description = "备注")
    private String remark;

    /**
     * 医嘱优先级 code（检验/检查加急为 {@code EM}；与门诊 {@code DoctorStationAdviceRowDto#priorityEnum} 同口径）。
     * <p>来源 {@code wkf_service_request.priority_enum}；护士站急采筛选与采血贴「急」依赖本字段（BR-IP-ORD-040）。</p>
     */
    @Schema(description = "医嘱优先级 code（加急=EM）")
    private String priorityEnum;

    /**
     * 嘱托医嘱正文（{@code wkf_service_request.entrust_content}）。
     * 嘱托行必填回显；前端医嘱内容列优先本字段（AS-IP-DOR-003 · BR-IP-ORD-028④）。
     */
    @Schema(description = "嘱托正文（嘱托行内容列优先）")
    private String entrustContent;

    /**
     * 嘱托细分类型（{@code wkf_service_request.entrust_type_enum}；
     * {@code SURGERY}/{@code SELF_BROUGHT_MED}；空=普通嘱托）。
     */
    @Schema(description = "嘱托细分类型")
    private String entrustTypeEnum;

    /**
     * 麻醉方法字典码（手术嘱托回显）。
     */
    @Schema(description = "麻醉方法字典码（手术嘱托）")
    private String anesthesiaMethodCode;

    /**
     * 麻醉医师主键（手术嘱托回显）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "麻醉医师主键（手术嘱托）")
    private Long anesthetistId;

    /** 诊疗套餐子项列表。 */
    @Schema(description = "诊疗套餐子项列表")
    private List<AdvicePackageChildItemDto> packageChildren;

    /** 主展示收费明细 id。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 主展示用收费明细 id。 */
    @Schema(description = "主展示用收费明细 id")
    private Long primaryChargeItemId;

    /** 同一请求关联的全部收费明细 id。 */
    @Schema(description = "同一请求关联的全部收费明细 id")
    private List<Long> chargeItemIds;

    /** 行级展示单价（元，6 位小数；主展示收费行）。 */
    @Schema(description = "行级展示单价（元，6 位小数；主展示收费行）")
    private BigDecimal lineDisplayUnitPrice;

    /** 行级展示总价（元，6 位小数；同请求 total_price 汇总）。 */
    @Schema(description = "行级展示总价（元，6 位小数；同请求 total_price 汇总）")
    private BigDecimal lineDisplayTotalPrice;

    /**
     * 由本行请求数量 × {@link #lineDisplayUnitPrice} 推算的金额（与收费存证一致时可与 lineDisplayTotalPrice 对拍；
     * 多收费行或拆分时仅作参考）。
     */
    @Schema(description = "数量×单价推算金额（元，6 位小数）")
    private BigDecimal lineAmountByUnitAndQuantity;

    /**
     * 行级收费汇总态 code：同一 request 下多条 {@code adm_charge_item} 归并后的最高优先级状态
     * （草稿/计划/已结等，具体枚举以收费域为准）。
     */
    @Schema(description = "行级收费汇总态 code")
    private String chargeStatusEnum;

    @Schema(description = "行级收费汇总态展示文案")
    /** 请求状态 code。 */
    private String chargeStatusEnumText;

    @Schema(description = "请求状态 code")
    private String statusEnum;

    @Schema(description = "请求状态展示文案")
    /** 请求状态展示文案。 */
    private String statusEnumText;

    /** 列表状态列展示码（退费优先于请求态）。 */
    @Schema(description = "列表状态列展示码（退费优先于请求态）")
    private String displayStatusEnum;

    /** 列表状态列展示文案（退费优先于请求态）。 */
    @Schema(description = "列表状态列展示文案（退费优先于请求态）")
    private String displayStatusEnumText;

    /** 开立医师主键（药品取 requester/recorder，诊疗取 requester）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 开立者主键。 */
    @Schema(description = "开立者主键")
    private Long authoredById;

    /** 开立者姓名。 */
    @Schema(description = "开立者姓名")
    private String authoredByName;

    /** 停嘱人主键（{@code stopper_id}；未停嘱为 null）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "停嘱人主键")
    private Long stopperId;

    /** 停嘱人姓名（列表展示：停嘱时间后跟人名）。 */
    @Schema(description = "停嘱人姓名")
    private String stopperName;

    /**
     * 停嘱校对人主键（{@code stop_performer_check_id}）。
     * <p>非空表示护士已完成停嘱校对，前端应禁用「取消停嘱」。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "停嘱校对人主键；非空时禁止取消停嘱")
    private Long stopPerformerCheckId;

    /** 是否当前登录医师开立。 */
    @Schema(description = "是否当前登录医师开立")
    private Boolean isAuthoredByCurrentUser;

    /** 开立时间 ISO-8601 local（{@code req_opened_time}）。 */
    @Schema(description = "开立时间 ISO-8601 local（req_opened_time）")
    private String reqOpenedTime;

    /** 停嘱时间 ISO-8601 local（{@code stop_time}）。 */
    @Schema(description = "停嘱时间 ISO-8601 local（stop_time）")
    private String stopTime;

    /** 签署人主键（已签发且域投影时；未签发为 null）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 签署人主键。 */
    @Schema(description = "签署人主键")
    private Long signedById;

    /** 签发时间 ISO-8601 local（{@code req_authored_time}）。 */
    @Schema(description = "签发时间 ISO-8601 local（req_authored_time）")
    private String reqAuthoredTime;

    /**
     * 治疗类型 code（{@link com.zxplat.domain.share.enums.TherapyType}：
     * LONG_TERM / TEMPORARY / DISCHARGE_MEDICATION）。
     * 写路径三种 therapy 均仅 Request；费用与发放由护士执行落库（BR-IP-ORD-005/006/029）。
     */
    @Schema(description = "治疗类型 code：LONG_TERM / TEMPORARY / DISCHARGE_MEDICATION")
    private String therapyTypeCode;

    /** 治疗类型展示名（如「长期医嘱」「临时医嘱」「出院带药」）。 */
    @Schema(description = "治疗类型展示名")
    private String therapyTypeText;

    @Schema(description = "医生站主表展示排序号")
    private Integer sortNumber;

    @Schema(description = "窄列摘要（不得作为唯一医嘱内容来源）")
    /** 窄列摘要（不得作为唯一医嘱内容来源）。 */
    private String contentSummary;

    /** 目录分类编码（定义主数据 category_code）。 */
    @Schema(description = "目录分类编码（定义主数据 category_code）")
    private String catalogCategoryCode;

    /** 目录分类展示名。 */
    @Schema(description = "目录分类展示名")
    private String catalogCategoryName;

    /**
     * 医保项目等级码（目录 {@code chrgitm_lv} / 术语 {@code CHRGITM_LV}；与 yb_type 一致：1自费/2甲/3乙/4丙）。
     */
    @Schema(description = "医保项目等级码（CHRGITM_LV，与 yb_type 一致）")
    private Integer chrgitmLv;

    /** 医保项目等级展示（自费/甲类/乙类/丙类）。 */
    @Schema(description = "医保项目等级展示（自费/甲类/乙类/丙类）")
    private String chrgitmLvText;

    /** 诊疗活动类型编码（检验/检查/…，仅 productTableName=wkf_activity_definition 时有值）。 */
    @Schema(description = "诊疗活动类型编码（检验/检查/…，仅 productTableName=wkf_activity_definition 时有值）")
    private String activityTypeCode;

    /** 诊疗活动类型展示名。 */
    @Schema(description = "诊疗活动类型展示名")
    private String activityTypeName;

    /**
     * 诊疗服务申请类目 code（如出院 {@code 34}、转科 {@code 32}；常规诊疗行通常为空或由活动定义推导）。
     */
    @Schema(description = "诊疗服务类目 code（出院/转科等特殊医嘱）")
    private String serviceCategoryEnum;

    @Schema(description = "出院方式 code")
    /** 出院方式展示名。 */
    private String outWayCode;

    @Schema(description = "出院方式展示名")
    private String outWayName;

    @Schema(description = "出院原因")
    /** 出院原因。 */
    private String reasonText;

    /** 计划出院时间 ISO-8601 local。 */
    @Schema(description = "计划出院时间 ISO-8601 local")
    private String plannedDischargeTime;

    /** 服务申请明细摘要（申请单行）。 */
    @Schema(description = "服务申请明细摘要（申请单行）")
    private List<ServiceRequestDetailSummaryDto> serviceRequestDetails;

    /**
     * 改量链 based_on 表名（药嘱→药嘱时为 {@code med_medication_request}）；非改量可空。
     */
    @Schema(description = "改量链 based_on 表名")
    private String basedOnTable;

    /**
     * 改量链 based_on 源嘱主键；与皮试 companion 的 basedOnMedicationRequestId 语义不同。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "改量链 based_on 源嘱主键")
    private Long basedOnId;

    /** 是否命中单位领用剩余规则（BR-IP-EXE-038：一盒一点或拆零下限）。 */
    @Schema(description = "是否命中单位领用剩余规则（一盒一点/拆零下限）")
    private Boolean oralPackageBatchInventoryApplied;

    /**
     * 已吃拆零量（当前领用单位口径；与护士站 BR-IP-EXE-038 同源）。
     */
    @Schema(description = "已吃拆零量（当前领用单位）")
    private BigDecimal oralPackageConsumedSplitQuantity;

    /** 剩余拆零量。 */
    @Schema(description = "剩余拆零量")
    private BigDecimal oralPackageRemainSplitQuantity;

    /** 拆零单位展示。 */
    @Schema(description = "拆零单位展示")
    private String oralPackageSplitUnitDisplay;

    /** 预计下次领用日（下一盒/下一拆零单位）。 */
    @Schema(description = "预计下次领用日")
    @JsonFormat(pattern = com.zxplat.domain.share.constants.GeneralSharedConstants.DATE_DISPLAY_PATTERN)
    private java.time.LocalDate oralPackageNextClaimDate;
}
