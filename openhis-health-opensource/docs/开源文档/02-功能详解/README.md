# 02 功能详解目录

每一页对应一个 `*AppService`。能力范围以该类的公开方法为准，由源码解析生成。

> 共 **259** 个应用服务。再生：`python _gen_from_code.py`
> 院点工程里的应用服务不收录。

返回 [功能清单](../02-功能清单.md)。

## 平台

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.001 | [审计日志](./02.001.审计日志.md) | `AuditLogAppService` | 平台 |
| 02.002 | [应用配置契约](./02.002.应用配置契约.md) | `IApplicationConfigurationAppService` | 平台 |
| 02.003 | [登录与会话](./02.003.登录与会话.md) | `AuthAppService` | 平台 |
| 02.004 | [组织单元](./02.004.组织单元.md) | `OrganizationUnitAppService` | 平台 |
| 02.005 | [角色](./02.005.角色.md) | `RoleAppService` | 平台 |
| 02.006 | [租户用户](./02.006.租户用户.md) | `TenantUserAppService` | 平台 |
| 02.007 | [用户](./02.007.用户.md) | `UserAppService` | 平台 |
| 02.008 | [定时任务](./02.008.定时任务.md) | `ScheduledJobAppService` | 平台 |
| 02.009 | [定时任务日志](./02.009.定时任务日志.md) | `ScheduledJobExecutionLogAppService` | 平台 |
| 02.010 | [菜单](./02.010.菜单.md) | `MenuAppService` | 平台 |
| 02.011 | [权限](./02.011.权限.md) | `PermissionAppService` | 平台 |
| 02.012 | [框架运行时](./02.012.框架运行时.md) | `FrameworkRuntimeAppService` | 平台 |
| 02.013 | [系统设置](./02.013.系统设置.md) | `SettingAppService` | 平台 |
| 02.014 | [租户](./02.014.租户.md) | `TenantAppService` | 平台 |
| 02.015 | [应用配置](./02.015.应用配置.md) | `ApplicationConfigurationAppService` | 平台 |

## 运行时

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.016 | [业务应用配置](./02.016.业务应用配置.md) | `HealthApplicationConfigurationAppService` | 运行时 |

## 门诊

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.017 | [门诊医嘱开立](./02.017.门诊医嘱开立.md) | `DoctorStationAdviceAppService` | 核心 |
| 02.018 | [门诊中医](./02.018.门诊中医.md) | `DoctorStationTcmAppService` | 核心 |
| 02.019 | [门诊诊断录入](./02.019.门诊诊断录入.md) | `DoctorStationDiagnosisAppService` | 核心 |
| 02.020 | [门诊就诊管理](./02.020.门诊就诊管理.md) | `DoctorStationEncounterManageAppService` | 核心 |
| 02.021 | [门诊住院申请](./02.021.门诊住院申请.md) | `DoctorStationInpatientAdmissionAppService` | 核心 |
| 02.022 | [门诊申请退费](./02.022.门诊申请退费.md) | `DoctorStationRefundApplicationAppService` | 核心 |
| 02.023 | [门诊收费](./02.023.门诊收费.md) | `OutpatientChargeAppService` | 核心 |
| 02.024 | [门诊日结](./02.024.门诊日结.md) | `OutpatientDailySettlementAppService` | 核心 |
| 02.025 | [门诊费用明细](./02.025.门诊费用明细.md) | `OutpatientFeeDetailAppService` | 核心 |
| 02.026 | [门诊退费](./02.026.门诊退费.md) | `OutpatientRefundAppService` | 核心 |
| 02.027 | [门诊挂号](./02.027.门诊挂号.md) | `OutpatientRegistrationAppService` | 核心 |
| 02.028 | [门诊护士站](./02.028.门诊护士站.md) | `OutpatientNurseStationPatientAppService` | 核心 |
| 02.029 | [门诊皮试](./02.029.门诊皮试.md) | `OutpatientNurseStationSkinTestAppService` | 核心 |
| 02.030 | [门诊处置](./02.030.门诊处置.md) | `OutpatientNurseStationTreatmentAppService` | 核心 |
| 02.031 | [门诊药房日结](./02.031.门诊药房日结.md) | `OutpatientPharmacyDailySettlementAppService` | 核心 |
| 02.032 | [门诊发药](./02.032.门诊发药.md) | `OutpatientPharmacyDispenseAppService` | 核心 |
| 02.033 | [门诊发退药记录](./02.033.门诊发退药记录.md) | `OutpatientPharmacyDispenseRecordAppService` | 核心 |
| 02.034 | [门诊处方查询](./02.034.门诊处方查询.md) | `OutpatientPharmacyPrescriptionQueryAppService` | 核心 |
| 02.035 | [门诊处方点评](./02.035.门诊处方点评.md) | `OutpatientPharmacyPrescriptionReviewAppService` | 核心 |
| 02.036 | [门诊退药](./02.036.门诊退药.md) | `OutpatientPharmacyReturnMedicineAppService` | 核心 |

## 住院

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.037 | [住院医嘱开立](./02.037.住院医嘱开立.md) | `InpatientDoctorStationAdviceAppService` | 核心 |
| 02.038 | [住院中医](./02.038.住院中医.md) | `InpatientDoctorStationTcmAppService` | 核心 |
| 02.039 | [住院诊断录入](./02.039.住院诊断录入.md) | `InpatientDoctorStationDiagnosisAppService` | 核心 |
| 02.040 | [住院就诊管理](./02.040.住院就诊管理.md) | `InpatientDoctorStationEncounterManageAppService` | 核心 |
| 02.041 | [住院手术麻醉](./02.041.住院手术麻醉.md) | `InpatientDoctorStationSurgeryAnesthAppService` | 核心 |
| 02.042 | [住院日结](./02.042.住院日结.md) | `InpatientDailySettlementAppService` | 核心 |
| 02.043 | [住院预交金](./02.043.住院预交金.md) | `InpatientPrepayAppService` | 核心 |
| 02.044 | [住院登记](./02.044.住院登记.md) | `InpatientRegistrationAppService` | 核心 |
| 02.045 | [住院结算](./02.045.住院结算.md) | `InpatientSettleAppService` | 核心 |
| 02.046 | [入出转管理](./02.046.入出转管理.md) | `NurseStationATDManagerAppService` | 核心 |
| 02.047 | [住院费用明细（护士站）](./02.047.住院费用明细（护士站）.md) | `NurseStationCostDetailAppService` | 核心 |
| 02.048 | [汇总领药](./02.048.汇总领药.md) | `NurseStationDispenseSummaryAppService` | 核心 |
| 02.049 | [住院患者管理](./02.049.住院患者管理.md) | `NurseStationEncounterManageAppService` | 核心 |
| 02.050 | [住院划价](./02.050.住院划价.md) | `NurseStationInpatientBillingAppService` | 核心 |
| 02.051 | [护理记录](./02.051.护理记录.md) | `NurseStationNursingRecordAppService` | 核心 |
| 02.052 | [医嘱校对](./02.052.医嘱校对.md) | `NurseStationOrderAuditAppService` | 核心 |
| 02.053 | [取消执行](./02.053.取消执行.md) | `NurseStationOrderCancelExecuteAppService` | 核心 |
| 02.054 | [医嘱执行](./02.054.医嘱执行.md) | `NurseStationOrderExecuteAppService` | 核心 |
| 02.055 | [住院皮试](./02.055.住院皮试.md) | `NurseStationSkinTestAppService` | 核心 |
| 02.056 | [手术麻醉执行](./02.056.手术麻醉执行.md) | `InpatientNurseStationSurgeryAnesthExecuteAppService` | 核心 |
| 02.057 | [体温单](./02.057.体温单.md) | `NurseStationTemperatureSheetAppService` | 核心 |
| 02.058 | [追溯码分配](./02.058.追溯码分配.md) | `NurseStationTraceAssignmentAppService` | 核心 |
| 02.059 | [住院药房日结](./02.059.住院药房日结.md) | `InpatientPharmacyDailySettlementAppService` | 核心 |
| 02.060 | [住院发药](./02.060.住院发药.md) | `InpatientPharmacyDispenseAppService` | 核心 |
| 02.061 | [住院退药](./02.061.住院退药.md) | `InpatientPharmacyReturnMedicineAppService` | 核心 |
| 02.062 | [住院汇总发药](./02.062.住院汇总发药.md) | `InpatientPharmacySummaryDispenseAppService` | 核心 |

## 医技

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.063 | [医技计费](./02.063.医技计费.md) | `MedicalTechChargingAppService` | 核心 |
| 02.064 | [医技执行](./02.064.医技执行.md) | `MedicalTechExecutionAppService` | 核心 |
| 02.065 | [医技费用清单](./02.065.医技费用清单.md) | `MedicalTechFeeListAppService` | 核心 |

## 财务

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.066 | [财务审批](./02.066.财务审批.md) | `FinanceApprovalAppService` | 核心 |
| 02.067 | [交账审批](./02.067.交账审批.md) | `CashierSettlementApprovalAppService` | 核心 |
| 02.068 | [价格调整](./02.068.价格调整.md) | `PriceAdjustmentAppService` | 核心 |
| 02.069 | [调价明细](./02.069.调价明细.md) | `PriceAdjustmentDetailAppService` | 核心 |

## 库存

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.070 | [科室领用单](./02.070.科室领用单.md) | `InventoryDepartmentDeptIssueAppService` | 核心 |
| 02.071 | [科室退领单](./02.071.科室退领单.md) | `InventoryDepartmentDeptIssueReturnAppService` | 核心 |
| 02.072 | [科室损益单](./02.072.科室损益单.md) | `InventoryDepartmentGainLossAppService` | 核心 |
| 02.073 | [科室采购申请单](./02.073.科室采购申请单.md) | `InventoryDepartmentPurchaseRequestAppService` | 核心 |
| 02.074 | [科室请领单](./02.074.科室请领单.md) | `InventoryDepartmentRequisitionAppService` | 核心 |
| 02.075 | [科室退库单](./02.075.科室退库单.md) | `InventoryDepartmentReturnToWarehouseAppService` | 核心 |
| 02.076 | [科室入库单](./02.076.科室入库单.md) | `InventoryDepartmentStockInAppService` | 核心 |
| 02.077 | [科室盘点单](./02.077.科室盘点单.md) | `InventoryDepartmentStocktakeAppService` | 核心 |
| 02.078 | [科室调入单](./02.078.科室调入单.md) | `InventoryDepartmentTransferInAppService` | 核心 |
| 02.079 | [科室调出单](./02.079.科室调出单.md) | `InventoryDepartmentTransferOutAppService` | 核心 |
| 02.080 | [单据详情报表](./02.080.单据详情报表.md) | `InventoryDocumentDetailAppService` | 核心 |
| 02.081 | [库存明细](./02.081.库存明细.md) | `InventoryWarehouseInventoryDetailAppService` | 核心 |
| 02.082 | [库房期初期末明细](./02.082.库房期初期末明细.md) | `InventoryPeriodBalanceDetailAppService` | 核心 |
| 02.083 | [药房损益单](./02.083.药房损益单.md) | `InventoryPharmacyGainLossAppService` | 核心 |
| 02.084 | [药房请领单](./02.084.药房请领单.md) | `InventoryPharmacyRequisitionAppService` | 核心 |
| 02.085 | [药房退库单](./02.085.药房退库单.md) | `InventoryPharmacyReturnToWarehouseAppService` | 核心 |
| 02.086 | [药房入库单](./02.086.药房入库单.md) | `InventoryPharmacyStockInAppService` | 核心 |
| 02.087 | [药房盘点单](./02.087.药房盘点单.md) | `InventoryPharmacyStocktakeAppService` | 核心 |
| 02.088 | [药房调入单](./02.088.药房调入单.md) | `InventoryPharmacyTransferInAppService` | 核心 |
| 02.089 | [药房调出单](./02.089.药房调出单.md) | `InventoryPharmacyTransferOutAppService` | 核心 |
| 02.090 | [药库损益单](./02.090.药库损益单.md) | `InventoryWarehouseGainLossAppService` | 核心 |
| 02.091 | [药库进货单](./02.091.药库进货单.md) | `InventoryWarehouseInboundReceiptAppService` | 核心 |
| 02.092 | [药库订货单](./02.092.药库订货单.md) | `InventoryWarehousePurchaseOrderAppService` | 核心 |
| 02.093 | [退库入库单](./02.093.退库入库单.md) | `InventoryWarehouseReturnStockInAppService` | 核心 |
| 02.094 | [药库退货单](./02.094.药库退货单.md) | `InventoryWarehouseReturnToSupplierAppService` | 核心 |
| 02.095 | [药库出库单](./02.095.药库出库单.md) | `InventoryWarehouseStockOutAppService` | 核心 |
| 02.096 | [药库盘点单](./02.096.药库盘点单.md) | `InventoryWarehouseStocktakeAppService` | 核心 |
| 02.097 | [药库调入单](./02.097.药库调入单.md) | `InventoryWarehouseTransferInAppService` | 核心 |
| 02.098 | [药库调出单](./02.098.药库调出单.md) | `InventoryWarehouseTransferOutAppService` | 核心 |

## 基础数据

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.099 | [部位](./02.099.部位.md) | `BodyAppService` | 核心 |
| 02.100 | [收费优惠配置](./02.100.收费优惠配置.md) | `ChargeDiscountConfigAppService` | 核心 |
| 02.101 | [收费类别](./02.101.收费类别.md) | `ChargeTypeAppService` | 核心 |
| 02.102 | [编码字典](./02.102.编码字典.md) | `CodeAppService` | 核心 |
| 02.103 | [科室管理](./02.103.科室管理.md) | `DepartmentAppService` | 核心 |
| 02.104 | [耗材目录](./02.104.耗材目录.md) | `DeviceCatalogAppService` | 核心 |
| 02.105 | [诊断目录](./02.105.诊断目录.md) | `DiagnosisCatalogAppService` | 核心 |
| 02.106 | [执行科室](./02.106.执行科室.md) | `ExecuteLocationAppService` | 核心 |
| 02.107 | [频次](./02.107.频次.md) | `FrequencyAppService` | 核心 |
| 02.108 | [库存期初](./02.108.库存期初.md) | `BasicInventoryOpeningAppService` | 核心 |
| 02.109 | [检验设备](./02.109.检验设备.md) | `LabDeviceAppService` | 核心 |
| 02.110 | [药品目录](./02.110.药品目录.md) | `MedicationCatalogAppService` | 核心 |
| 02.111 | [组套模板](./02.111.组套模板.md) | `OrderTemplateAppService` | 核心 |
| 02.112 | [患者档案](./02.112.患者档案.md) | `PatientAppService` | 核心 |
| 02.113 | [岗位](./02.113.岗位.md) | `PositionAppService` | 核心 |
| 02.114 | [职工](./02.114.职工.md) | `PractitionerAppService` | 核心 |
| 02.115 | [手术操作目录](./02.115.手术操作目录.md) | `ProcedureCatalogAppService` | 核心 |
| 02.116 | [号别](./02.116.号别.md) | `RegistrationTypeAppService` | 核心 |
| 02.117 | [诊疗目录](./02.117.诊疗目录.md) | `ServiceCatalogAppService` | 核心 |
| 02.118 | [诊疗耗材绑定](./02.118.诊疗耗材绑定.md) | `ServiceDeviceBindingAppService` | 核心 |
| 02.119 | [执行地点模板](./02.119.执行地点模板.md) | `ServiceLocationTemplateAppService` | 核心 |
| 02.120 | [标本定义](./02.120.标本定义.md) | `SpecimenDefinitionAppService` | 核心 |
| 02.121 | [标本合管](./02.121.标本合管.md) | `SpecimenTubeMergeAppService` | 核心 |
| 02.122 | [供应商](./02.122.供应商.md) | `SupplierAppService` | 核心 |
| 02.123 | [病区床位](./02.123.病区床位.md) | `WardBedAppService` | 核心 |
| 02.124 | [库房](./02.124.库房.md) | `WarehouseAppService` | 核心 |

## 临床共用

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.125 | [过敏史](./02.125.过敏史.md) | `PatientAllergyHistoryAppService` | 核心 |

## 报表

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.126 | [住院耗材使用报表](./02.126.住院耗材使用报表.md) | `InpatientConsumableUsageReportAppService` | 核心 |
| 02.127 | [门诊耗材使用报表](./02.127.门诊耗材使用报表.md) | `OutpatientConsumableUsageReportAppService` | 核心 |
| 02.128 | [住院费用明细报表](./02.128.住院费用明细报表.md) | `InpatientFeeDetailReportAppService` | 核心 |
| 02.129 | [门诊费用明细报表](./02.129.门诊费用明细报表.md) | `OutpatientFeeDetailReportAppService` | 核心 |
| 02.130 | [住院患者入出明细](./02.130.住院患者入出明细.md) | `InpatientInOutDetailReportAppService` | 核心 |
| 02.131 | [住院医保费用明细](./02.131.住院医保费用明细.md) | `InpatientInsuranceFeeDetailReportAppService` | 核心 |
| 02.132 | [门诊医保费用明细](./02.132.门诊医保费用明细.md) | `OutpatientInsuranceFeeDetailReportAppService` | 核心 |
| 02.133 | [重点药品使用报表](./02.133.重点药品使用报表.md) | `KeyMedicationUsageReportAppService` | 核心 |
| 02.134 | [住院发药报表](./02.134.住院发药报表.md) | `InpatientMedicationDispenseReportAppService` | 核心 |
| 02.135 | [门诊发药报表](./02.135.门诊发药报表.md) | `OutpatientMedicationDispenseReportAppService` | 核心 |
| 02.136 | [护士工作量统计](./02.136.护士工作量统计.md) | `NurseWorkloadReportAppService` | 核心 |
| 02.137 | [科室医生工作量统计](./02.137.科室医生工作量统计.md) | `PractitionerWorkloadAppService` | 核心 |
| 02.138 | [处方抽查报表](./02.138.处方抽查报表.md) | `PrescriptionSpotCheckReportAppService` | 核心 |
| 02.139 | [门诊挂号明细报表](./02.139.门诊挂号明细报表.md) | `OutpatientRegistrationDetailReportAppService` | 核心 |
| 02.140 | [结余留存报表](./02.140.结余留存报表.md) | `SurplusRetentionReportAppService` | 核心 |
| 02.141 | [追溯码查询报表](./02.141.追溯码查询报表.md) | `TraceNumberReportAppService` | 核心 |

## 打印

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.142 | [打印绑定](./02.142.打印绑定.md) | `PrintBindingAppService` | 核心 |
| 02.143 | [打印任务](./02.143.打印任务.md) | `PrintJobAppService` | 核心 |
| 02.144 | [打印日志](./02.144.打印日志.md) | `PrintLogAppService` | 核心 |
| 02.145 | [打印模板](./02.145.打印模板.md) | `PrintTemplateAppService` | 核心 |

## 病案

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.146 | [病案归档审批](./02.146.病案归档审批.md) | `MrmsRecordArchiveApprovalAppService` | 核心 |
| 02.146a | [病例病案自动提交归档](./02.146a.病例病案自动提交归档.md) | `MrmsRecordAutoArchiveSubmitAppService` | 核心 |
| 02.147 | [病案借阅](./02.147.病案借阅.md) | `MrmsCaseRecordBorrowAppService` | 核心 |
| 02.148 | [病案编码](./02.148.病案编码.md) | `MrmsCaseRecordCodingAppService` | 核心 |
| 02.149 | [病案首页](./02.149.病案首页.md) | `MrmsCaseRecordHomepageAppService` | 核心 |
| 02.150 | [病案编目](./02.150.病案编目.md) | `MrmsCaseRecordVolumeAppService` | 核心 |
| 02.151 | [住院病历查询](./02.151.住院病历查询.md) | `MrmsInpatientEmrQueryAppService` | 核心 |
| 02.152 | [门诊病历查询](./02.152.门诊病历查询.md) | `MrmsOutpatientEmrQueryAppService` | 核心 |
| 02.153 | [病案质控](./02.153.病案质控.md) | `MrmsCaseRecordQcAppService` | 核心 |
| 02.154 | [病案编辑](./02.154.病案编辑.md) | `MrmsRecordEditFacadeAppService` | 核心 |
| 02.155 | [结算清单预览](./02.155.结算清单预览.md) | `MrmsSettleListPreviewAppService` | 核心 |
| 02.156 | [HQMS导出](./02.156.HQMS导出.md) | `MrmsHqmsExportAppService` | 核心 |
| 02.157 | [病案上传](./02.157.病案上传.md) | `MrmsCaseRecordUploadAppService` | 核心 |
| 02.158 | [卫统导出](./02.158.卫统导出.md) | `MrmsWeistatExportAppService` | 核心 |

## 共用编排

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.159 | [支付渠道订正](./02.159.支付渠道订正.md) | `PaymentChannelReviseAppService` | 核心 |

## 体检

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.160 | [体检公告](./02.160.体检公告.md) | `PeisAnnouncementAppService` | 可选插件 |
| 02.161 | [体检健康档案](./02.161.体检健康档案.md) | `PeisHealthArchiveAppService` | 可选插件 |
| 02.162 | [体检目录](./02.162.体检目录.md) | `PeisCatalogConfigAppService` | 可选插件 |
| 02.163 | [体检诊断配置](./02.163.体检诊断配置.md) | `PeisDiagnosisConfigAppService` | 可选插件 |
| 02.164 | [体检参数](./02.164.体检参数.md) | `PeisModuleSettingsAppService` | 可选插件 |
| 02.165 | [分科诊台](./02.165.分科诊台.md) | `PeisDeptExamDeskAppService` | 可选插件 |
| 02.166 | [体检收费](./02.166.体检收费.md) | `PhysicalExamChargeAppService` | 可选插件 |
| 02.167 | [体检日结](./02.167.体检日结.md) | `PhysicalExamDailySettlementAppService` | 可选插件 |
| 02.168 | [团检收费](./02.168.团检收费.md) | `PhysicalExamGroupChargeAppService` | 可选插件 |
| 02.169 | [团检管理](./02.169.团检管理.md) | `PeisGroupCheckAdminAppService` | 可选插件 |
| 02.170 | [体检历史](./02.170.体检历史.md) | `PeisExamHistoryAppService` | 可选插件 |
| 02.171 | [总检诊台](./02.171.总检诊台.md) | `PeisMasterReviewDeskAppService` | 可选插件 |
| 02.172 | [体检复查](./02.172.体检复查.md) | `PeisRecheckManageAppService` | 可选插件 |
| 02.173 | [个检登记](./02.173.个检登记.md) | `PeisPersonalRegistrationAppService` | 可选插件 |
| 02.174 | [体检报告发放](./02.174.体检报告发放.md) | `PeisReportGrantAppService` | 可选插件 |
| 02.175 | [体检报告打印](./02.175.体检报告打印.md) | `PeisReportPrintAppService` | 可选插件 |

## 影像

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.176 | [影像设备](./02.176.影像设备.md) | `PacsDeviceConfigAppService` | 可选插件 |
| 02.177 | [影像模态](./02.177.影像模态.md) | `PacsModalityConfigAppService` | 可选插件 |
| 02.178 | [影像系统参数](./02.178.影像系统参数.md) | `PacsSystemConfigAppService` | 可选插件 |
| 02.179 | [影像报告模板](./02.179.影像报告模板.md) | `PacsReportTemplateConfigAppService` | 可选插件 |
| 02.180 | [影像检查执行](./02.180.影像检查执行.md) | `PacsExamExecutionAppService` | 可选插件 |
| 02.181 | [影像集成日志](./02.181.影像集成日志.md) | `PacsIntegrationLogAppService` | 可选插件 |
| 02.182 | [影像报告路径](./02.182.影像报告路径.md) | `PacsReportPathAppService` | 可选插件 |
| 02.183 | [影像登记](./02.183.影像登记.md) | `PacsRegistrationAppService` | 可选插件 |
| 02.184 | [影像报告审核](./02.184.影像报告审核.md) | `PacsReportAuditAppService` | 可选插件 |
| 02.185 | [影像报告书写](./02.185.影像报告书写.md) | `PacsReportComposeAppService` | 可选插件 |
| 02.186 | [影像报告查询](./02.186.影像报告查询.md) | `PacsReportQueryAppService` | 可选插件 |
| 02.187 | [影像采图](./02.187.影像采图.md) | `PacsImageCaptureAppService` | 可选插件 |
| 02.188 | [阅片地址](./02.188.阅片地址.md) | `PacsViewerUrlConfigAppService` | 可选插件 |
| 02.189 | [影像阅片](./02.189.影像阅片.md) | `PacsViewerAppService` | 可选插件 |

## 电子病历

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.190 | [病历文书](./02.190.病历文书.md) | `DocumentAppService` | 可选插件 |
| 02.191 | [病历文书类型](./02.191.病历文书类型.md) | `DocumentTypeAppService` | 可选插件 |
| 02.192 | [病历就诊元数据](./02.192.病历就诊元数据.md) | `EncounterMetadataAppService` | 可选插件 |
| 02.193 | [病历元数据字段](./02.193.病历元数据字段.md) | `MetadataFieldAppService` | 可选插件 |
| 02.194 | [病历模板](./02.194.病历模板.md) | `TemplateAppService` | 可选插件 |

## 预约

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.195 | [床位预约](./02.195.床位预约.md) | `BedBookingAppService` | 可选插件 |
| 02.196 | [号源日历例外](./02.196.号源日历例外.md) | `CalendarExceptionAppService` | 可选插件 |
| 02.197 | [渠道预约](./02.197.渠道预约.md) | `ChannelBookingAppService` | 可选插件 |
| 02.198 | [体检预约](./02.198.体检预约.md) | `HealthCheckupBookingAppService` | 可选插件 |
| 02.199 | [体检号源日历](./02.199.体检号源日历.md) | `HealthCheckupSlotCalendarAppService` | 可选插件 |
| 02.200 | [体检号源占用](./02.200.体检号源占用.md) | `HealthCheckupSlotOccupyAppService` | 可选插件 |
| 02.201 | [医技预约](./02.201.医技预约.md) | `MedTechBookingAppService` | 可选插件 |
| 02.202 | [门诊排班](./02.202.门诊排班.md) | `OutpatientScheduleAppService` | 可选插件 |
| 02.203 | [预约策略](./02.203.预约策略.md) | `BookingPolicyAppService` | 可选插件 |
| 02.204 | [叫号大屏](./02.204.叫号大屏.md) | `QueueBoardAppService` | 可选插件 |
| 02.205 | [预约挂号](./02.205.预约挂号.md) | `BookingRegisterAppService` | 可选插件 |
| 02.206 | [号源管理](./02.206.号源管理.md) | `SlotManageAppService` | 可选插件 |
| 02.207 | [排班模板](./02.207.排班模板.md) | `ScheduleTemplateAppService` | 可选插件 |

## 校医院

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.208 | [校务档案查询](./02.208.校务档案查询.md) | `CampusArchiveQueryAppService` | 可选插件 |
| 02.209 | [学院](./02.209.学院.md) | `CampusCollegeAppService` | 可选插件 |
| 02.210 | [校内部门](./02.210.校内部门.md) | `CampusDepartmentAppService` | 可选插件 |
| 02.211 | [公费审批](./02.211.公费审批.md) | `CampusGfApprovalAppService` | 可选插件 |
| 02.212 | [公费计费](./02.212.公费计费.md) | `CampusGfChargeCalcAppService` | 可选插件 |
| 02.213 | [公费参数](./02.213.公费参数.md) | `CampusGfConfigAppService` | 可选插件 |
| 02.214 | [公费开放接口](./02.214.公费开放接口.md) | `CampusGfOpenApiAppService` | 可选插件 |
| 02.215 | [公费比例目录](./02.215.公费比例目录.md) | `CampusGfRatioCatalogAppService` | 可选插件 |
| 02.216 | [公费比例项目](./02.216.公费比例项目.md) | `CampusGfRatioItemAppService` | 可选插件 |
| 02.217 | [公费申请记录](./02.217.公费申请记录.md) | `CampusGfRequestRecordAppService` | 可选插件 |
| 02.218 | [校区](./02.218.校区.md) | `CampusSiteAppService` | 可选插件 |
| 02.219 | [教职工档案](./02.219.教职工档案.md) | `CampusStaffAppService` | 可选插件 |
| 02.220 | [学生档案](./02.220.学生档案.md) | `CampusStudentAppService` | 可选插件 |

## 小程序

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.221 | [小程序登录](./02.221.小程序登录.md) | `MiniappAuthAppService` | 可选插件 |
| 02.222 | [小程序体检](./02.222.小程序体检.md) | `MiniappPeisAppService` | 可选插件 |

## 吉林医保

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.223 | [医保明细审核门禁](./02.223.医保明细审核门禁.md) | `InsuranceDetailAuditGateAppService` | 可选插件 |
| 02.224 | [医保明细审核统计](./02.224.医保明细审核统计.md) | `InsuranceDetailAuditStatsAppService` | 可选插件 |
| 02.225 | [医保明细审核试算](./02.225.医保明细审核试算.md) | `InsuranceDetailAuditTryAppService` | 可选插件 |
| 02.226 | [医保目录下载](./02.226.医保目录下载.md) | `InsuranceCatalogDownloadAppService` | 可选插件 |
| 02.227 | [医保目录对照](./02.227.医保目录对照.md) | `InsuranceCatalogMappingAppService` | 可选插件 |
| 02.228 | [国家医保目录](./02.228.国家医保目录.md) | `InsuranceNationalCatalogAppService` | 可选插件 |
| 02.229 | [医保目录工作台](./02.229.医保目录工作台.md) | `InsuranceCatalogWorkbenchAppService` | 可选插件 |
| 02.230 | [医保人员信息](./02.230.医保人员信息.md) | `InsurancePersonAppService` | 可选插件 |
| 02.231 | [医保平台字典](./02.231.医保平台字典.md) | `InsurancePlatformDictAppService` | 可选插件 |
| 02.232 | [医保签到](./02.232.医保签到.md) | `InsuranceSignAppService` | 可选插件 |
| 02.233 | [医保进销存上传](./02.233.医保进销存上传.md) | `InsuranceInventoryAppService` | 可选插件 |
| 02.234 | [医保调用日志](./02.234.医保调用日志.md) | `InsuranceInvokeLogAppService` | 可选插件 |
| 02.235 | [医保就诊信息查询](./02.235.医保就诊信息查询.md) | `InsuranceMedicalInfoQueryAppService` | 可选插件 |
| 02.236 | [医保目录通知](./02.236.医保目录通知.md) | `InsuranceCatalogNoticeAppService` | 可选插件 |
| 02.237 | [医保对账](./02.237.医保对账.md) | `InsuranceReconciliationAppService` | 可选插件 |
| 02.244 | [医保冲正](./02.244.医保冲正.md) | `InsuranceSettlementCorrectionAppService` | 可选插件 |

## 吉林工伤

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.238 | [工伤出站调用](./02.238.工伤出站调用.md) | `WorkInjuryInvokeAppService` | 可选插件 |
| 02.239 | [工伤模块](./02.239.工伤模块.md) | `WorkInjuryModuleAppService` | 可选插件 |
| 02.240 | [工伤对账](./02.240.工伤对账.md) | `WorkInjuryReconAppService` | 可选插件 |
| 02.241 | [工伤登记](./02.241.工伤登记.md) | `WorkInjuryRegisterAppService` | 可选插件 |
| 02.242 | [工伤收费](./02.242.工伤收费.md) | `WorkInjuryChargeAppService` | 可选插件 |
| 02.243 | [工伤退费](./02.243.工伤退费.md) | `WorkInjuryRefundAppService` | 可选插件 |

## 电子处方

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.244 | [电子处方目录检索](./02.244.电子处方目录检索.md) | `ElepCatalogSearchAppService` | 可选插件 |
| 02.245 | [电子处方](./02.245.电子处方.md) | `ElepPrescriptionAppService` | 可选插件 |

## 财政电子票据

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.246 | [电子票据收费](./02.246.电子票据收费.md) | `EinvoiceBossCashierAppService` | 可选插件 |
| 02.247 | [电子票据公共](./02.247.电子票据公共.md) | `EinvoiceBossCommonAppService` | 可选插件 |
| 02.248 | [电子票据补偿](./02.248.电子票据补偿.md) | `EinvoiceBossCompensationAppService` | 可选插件 |
| 02.249 | [电子票据对照](./02.249.电子票据对照.md) | `EinvoiceBossContrastAppService` | 可选插件 |
| 02.250 | [电子票据单据](./02.250.电子票据单据.md) | `EinvoiceBossDocumentAppService` | 可选插件 |
| 02.251 | [电子票据列表](./02.251.电子票据列表.md) | `EinvoiceBossListAppService` | 可选插件 |
| 02.252 | [电子票据对账](./02.252.电子票据对账.md) | `EinvoiceBossReconcileAppService` | 可选插件 |
| 02.253 | [电子票据冲红](./02.253.电子票据冲红.md) | `EinvoiceBossWriteOffAppService` | 可选插件 |

## 银联 BPC

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.254 | [银联BPC支付](./02.254.银联BPC支付.md) | `UnionPayBpcAppService` | 可选插件 |

## 码上放心

| 编号 | 功能 | 应用服务 | 交付 |
|------|------|----------|------|
| 02.255 | [码上放心箱码](./02.255.码上放心箱码.md) | `MsfxBoxExpandAppService` | 可选插件 |
| 02.256 | [码上放心企业](./02.256.码上放心企业.md) | `MsfxEnterpriseAppService` | 可选插件 |
| 02.257 | [码上放心上游入库](./02.257.码上放心上游入库.md) | `MsfxInboundUpstreamAppService` | 可选插件 |
| 02.258 | [码上放心供应商对照](./02.258.码上放心供应商对照.md) | `MsfxSupplierMapAppService` | 可选插件 |
| 02.259 | [码上放心上传](./02.259.码上放心上传.md) | `MsfxUploadWorkbenchAppService` | 可选插件 |
