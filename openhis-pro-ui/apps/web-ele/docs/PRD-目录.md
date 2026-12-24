# ZXPlat web-ele 产品需求文档（PRD）目录

> 应用：`ZXPlat-UI/apps/web-ele` · 菜单来源：Flyway `zxplat_menus` 种子 + 前端静态兜底路由  
> **分页 PRD / 用户手册（代码自动生成）**：[产品文档中心](product/README.md)
> 统计基准（按路由 path 去重）：HIS 核心 **149** 个菜单页；可选插件 **36** 个；合计 **185** 个（种子 SQL 中另有少量重复 INSERT，已合并）。

---

## 1. 文档说明

1.1 文档目的与读者
1.2 术语与缩写（HIS / CHS / MRMS / PEIS / PRT 等）
1.3 范围与院点裁剪（`VITE_ENABLE_*`、项目 SQL、角色权限）
1.4 页面统计口径（`menu_type=menu` vs 隐藏路由 vs 工作站内 Tab）
1.5 关联文档（接口、库表、测试、部署）

## 2. 产品概述

2.1 产品定位与价值
2.2 用户角色（医生、护士、药师、库管、财务、病案、信息科等）
2.3 端到端业务流程总览
2.4 非功能需求（性能、安全、审计、打印、医保、多租户）

## 3. 信息架构与导航

3.1 登录与鉴权（`/auth/login`）
3.2 工作台 / 分析页（`/analytics`）
3.3 侧栏菜单与权限模型（后端 `mixed` 模式、`pageMap` 动态组件）
3.4 多页签、KeepAlive、隐藏菜单与静态路由

## 4. 功能需求（按业务域）

以下各节「页面清单」与种子菜单一致；每页 PRD 正文建议包含：目标用户、前置条件、主流程、异常与提示、权限点、关键接口、打印/医保等特殊说明。

### 4.1 医保管理（11 页）

- **事前提醒统计** — `/chs/detail-audit-stats`
- **事前提醒试调** — `/chs/detail-audit-try`
- **住院业务上报** — `/chs/medcas-ops`
- **医保信息查询** — `/chs/medical-info-query`
- **医保调用日志** — `/chs/invoke-log`
- **国家目录查询** — `/chs/national-catalog`
- **对账清算** — `/chs/reconciliation`
- **平台字典(1901)** — `/chs/platform-dict`
- **目录对码工作台** — `/chs/catalog-mapping-workbench`
- **目录文件下载** — `/chs/catalog-download`
- **进销存运维** — `/chs/inventory`

### 4.2 发药管理（10 页）

- **住院发药** — `/inpatient/dispense`
- **住院患者追溯码分配** — `/inpatient/dispense/trace-assignment`
- **住院药房日结** — `/inpatient/pharmacy/daily-settlement`
- **住院退药** — `/inpatient/return-medicine`
- **发药单据** — `/pharmacy/dispense/documents`
- **处方点评记录** — `/report/prescription-review`
- **门诊发药** — `/outpatient/dispense`
- **门诊处方查看** — `/report/outpatient-prescription-view`
- **门诊药房日结** — `/outpatient/pharmacy/daily-settlement`
- **门诊退药** — `/outpatient/return-medicine`

### 4.3 基础数据（27 页）

- **供应商管理** — `/basic/supplier`
- **医嘱组套** — `/basic/ordertemplate`
- **取药科室** — `/basic/servicelocation`
- **库存期初** — `/basic/inventory-opening`
- **库房药房** — `/basic/warehouse`
- **患者管理** — `/basic/patient`
- **手术** — `/basic/procedurecatalog`
- **打印日志** — `/basic/print-log`
- **打印模板** — `/basic/print-template`
- **打印模板配置** — `/basic/print-binding`
- **打印设计器** — `/basic/print-design`
- **执行地点** — `/basic/executelocation`
- **挂号类型管理** — `/basic/registrationtype`
- **样本管理** — `/basic/specimendefinition`
- **病区病房** — `/basic/wardbed`
- **病历模版** — `/basic/emr-canvas-template`
- **科室管理** — `/basic/department`
- **编码管理** — `/basic/code`
- **耗材管理** — `/basic/devicecatalog`
- **药品管理** — `/basic/medicationcatalog`
- **设备管理** — `/basic/labdevice`
- **诊断** — `/basic/diagnosiscatalog`
- **诊疗管理** — `/basic/servicecatalog`
- **诊疗耗材绑定** — `/basic/servicedevicebinding`
- **费用性质管理** — `/basic/chargetype`
- **部位管理** — `/basic/body`
- **频次管理** — `/basic/frequency`

### 4.4 报表中心（21 页）

- **住院医保费用明细** — `/report/insurance-fee-detail/inpatient`
- **住院患者入出明细** — `/report/inpatient-in-out-detail`
- **住院耗材使用明细** — `/report/consumable-usage/inpatient`
- **住院药品使用明细** — `/report/medication-dispense/inpatient`
- **住院费用明细** — `/report/fee-detail/inpatient`
- **库房期初期末明细** — `/report/period-balance-detail`
- **护士工作量** — `/report/nurse-workload`
- **科室医生工作量** — `/report/practitioner-workload`
- **科室单据详情** — `/report/document-detail/department`
- **药品结余留用** — `/report/surplus-retention`
- **药库单据详情** — `/report/document-detail/warehouse`
- **药房单据详情** — `/report/document-detail/pharmacy`
- **调价明细** — `/finance/price-adjustment-detail`
- **追溯码查询** — `/report/trace-number`
- **重点药品使用统计** — `/report/key-medication-usage`
- **门诊医保费用明细** — `/report/insurance-fee-detail/outpatient`
- **门诊处方抽查** — `/report/prescription-spot-check`
- **门诊挂号明细** — `/report/outpatient-registration-detail`
- **门诊耗材使用明细** — `/report/consumable-usage/outpatient`
- **门诊药品使用明细** — `/report/medication-dispense/outpatient`
- **门诊费用明细** — `/report/fee-detail/outpatient`

### 4.5 报表管理（8 页）

- **临床报表** — `/reports/clinical`
- **外系统报告** — `/health/external-document`
- **报表中心** — `/reports/center`
- **报表模板** — `/reports/report-template`
- **报表设计器** — `/reports/designer`
- **财务报表** — `/reports/finance`
- **院长** — `/reports/dean`
- **首页** — `/reports/home`

### 4.6 排班预约（11 页）

- **体检号源日历** — `/booking/health-checkup`
- **候诊叫号** — `/booking/queue-board`
- **医技预约** — `/booking/med-tech`
- **叫号大屏** — `/booking/queue-display`
- **号源日历** — `/booking/slot-calendar`
- **床位预约** — `/booking/bed`
- **排班设置** — `/booking/schedule-template`
- **渠道配置** — `/booking/channel`
- **门诊排班** — `/booking/outpatient-schedule`
- **门诊预约** — `/booking/outpatient-register`
- **预约策略** — `/booking/policy`

### 4.7 收费工作站（9 页）

- **住院日结** — `/inpatient/charge/daily-settlement`
- **住院登记** — `/inpatient/charge/register`
- **住院结算** — `/inpatient/charge/settle`
- **住院费用管理** — `/inpatient/charge/fee`
- **门诊挂号** — `/outpatient/charge/register`
- **门诊收费** — `/outpatient/charge/charge`
- **门诊日结** — `/outpatient/charge/daily-settlement`
- **门诊退费** — `/outpatient/charge/refund`
- **预交金管理** — `/inpatient/charge/prepay`

### 4.8 病案管理（7 页）

- **住院病例查询** — `/mrms/inpatient-emr`
- **借阅复印** — `/mrms/borrow`
- **卷宗预览** — `/mrms/volume/:caseRecordId`
- **归档审批** — `/mrms/archive-approval`
- **病案首页** — `/mrms/homepage`
- **质控工作台** — `/mrms/qc-workbench`
- **门诊病历查询** — `/mrms/outpatient-emr`

### 4.9 科室单据管理（7 页）

- **科室入库单** — `/inventory/department/stock-in`
- **科室请领单** — `/inventory/department/requisition`
- **科室调入单** — `/inventory/department/transfer-in`
- **科室调出单** — `/inventory/department/transfer-out`
- **科室退领单** — `/inventory/department/dept-issue-return`
- **科室采购申请单** — `/inventory/department/purchase-request`
- **科室领用单** — `/inventory/department/dept-issue`

### 4.10 系统管理（7 页）

- **定时任务** — `/system/job`
- **权限管理** — `/system/user/permission`
- **用户管理** — `/system/user`
- **租户管理** — `/system/tenant`
- **菜单管理** — `/system/menu`
- **角色管理** — `/system/user/role`
- **设置管理** — `/system/settings`

### 4.11 药库单据管理（14 页）

- **库存明细** — `/inventory/stock-list`
- **科室损益单** — `/inventory/department/gain-loss`
- **科室盘点单** — `/inventory/department/stocktake`
- **科室退库** — `/inventory/department/dept-return`
- **药库出库单** — `/inventory/warehouse/stock-out`
- **药库损益单** — `/inventory/warehouse/gain-loss`
- **药库盘点单** — `/inventory/warehouse/stocktake`
- **药库订货单** — `/inventory/warehouse/purchase-order`
- **药库调入单** — `/inventory/warehouse/transfer-in`
- **药库调出单** — `/inventory/warehouse/transfer-out`
- **药库进货单** — `/inventory/warehouse/purchase-inbound`
- **药库退货单** — `/inventory/warehouse/return-to-supplier`
- **药房损益单** — `/inventory/pharmacy/gain-loss`
- **退货入库** — `/inventory/warehouse/return-stock-in`

### 4.12 药房单据管理（6 页）

- **药房入库单** — `/inventory/pharmacy/stock-in`
- **药房盘点单** — `/inventory/pharmacy/stocktake`
- **药房请领单** — `/inventory/pharmacy/requisition`
- **药房调入单** — `/inventory/pharmacy/transfer-in`
- **药房调出单** — `/inventory/pharmacy/transfer-out`
- **药房退库单** — `/inventory/pharmacy/return-to-warehouse`

### 4.13 财务管理（3 页）

- **交账审批** — `/finance/cashier-settlement-approval`
- **调价管理** — `/finance/price-adjustment`
- **财务审批** — `/finance/approval`

### 4.14 配置管理（2 页）

- **合管配备** — `/config/specimentubemerge`
- **收费折扣配置** — `/config/chargediscountconfig`

### 4.15 一级功能（无上级目录）（6 页）

- **住院医生站** — `/inpatient/doctor-station`
- **住院护士站** — `/inpatient/nurse-station`
- **医技工作站** — `/medical-tech/workstation`
- **工作台** — `/analytics`
- **门诊医生站** — `/outpatient/doctor-station`
- **门诊护士站** — `/outpatient/nurse-station`

## 5. 可选插件（按院点装配）

5.1 装配说明与环境变量

### 5.x PEIS（15 页）

- **体检收费** — `/peis/charge`
- **体检日结** — `/peis/daily-settlement`
- **体检登记** — `/peis/personal-register`
- **体检目录** — `/peis/config/catalog`
- **体检记录** — `/peis/history`
- **分科诊台** — `/peis/dept-desk`
- **团检合同对账** — `/peis/report/contract-reconciliation`
- **团检筹备** — `/peis/group-check`
- **复查管理** — `/peis/recheck`
- **小程序首页公告** — `/peis/config/announcement`
- **总检诊台** — `/peis/master-review`
- **报告发放** — `/peis/report/grant`
- **报告打印** — `/peis/report/print`
- **系统参数** — `/peis/config/settings`
- **诊断与表达式** — `/peis/config/diagnosis`

### 5.x 预约 Booking（2 页）

- **体检号源日历** — `/booking/health-checkup`
- **窗口体检预约** — `/booking/health-checkup-register`

### 5.x 电子发票（6 页）

- **待补偿开票** — `/finance/einvoice/compensation`
- **手动冲红** — `/finance/einvoice/writeoff`
- **收费对照维护** — `/finance/einvoice/contrast`
- **电子发票查询** — `/finance/einvoice/list`
- **财务日结核对** — `/finance/einvoice/reconcile`
- **通用票开具** — `/finance/einvoice/common`

### 5.x 码上放心（2 页）

- **上传运维** — `/msfx/ops`
- **供应商对照** — `/msfx/supplier-map`

### 5.x Campus（10 页）

- **公费配置** — `/campus/gf/config`
- **学生档案** — `/campus/student`
- **学院管理** — `/campus/org/college`
- **教职工档案** — `/campus/staff`
- **校区管理** — `/campus/org/campus`
- **比例审批** — `/campus/gf/todo`
- **申请记录** — `/campus/gf/record`
- **目录比例** — `/campus/gf/ratio-catalog`
- **部门管理** — `/campus/org/department`
- **项目比例** — `/campus/gf/ratio-item`

### 5.x 银联（1 页）

- **银联订单查询** — `/finance/unionpay-bpc/orders`

## 6. 非菜单与附属页面

6.1 个人中心（`/profile`）
6.2 病案：病案详情、结算清单预览、卷宗预览（部分与菜单重复注册）
6.3 电子发票：金额调整页（`/finance/einvoice/document/:id/amount`）
6.4 预约：叫号大屏（`/booking/queue-display`，无 Layout）
6.5 医保：CHS 静态兜底路由（Flyway 未生效时）
6.6 系统：403 / 404

## 7. 跨域能力

7.1 打印（模板、设计器、绑定、日志）
7.2 报表（清单报表、报表设计器、外系统报告）
7.3 医保对接（CHS）
7.4 追溯码 / 码上放心（可选）
7.5 银联 / 电子发票（可选）

## 8. 数据与集成

8.1 主数据与编码体系
8.2 与 zxplat 后端 AppService 映射
8.3 外部系统（LIS/PACS、医保平台、发票平台等）

## 9. 验收与发布

9.1 按角色冒烟用例
9.2 菜单与权限回归
9.3 院点差异检查清单

## 附录

附录 A：HIS 核心菜单全量表（见本文第 4 章）
附录 B：插件菜单全量表（见本文第 5 章）
附录 C：路由与组件路径对照
附录 D：变更记录
