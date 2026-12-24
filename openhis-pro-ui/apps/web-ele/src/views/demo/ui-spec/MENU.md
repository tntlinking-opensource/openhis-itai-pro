# UI 样式典型 · 库菜单配置

前端**不**注册静态菜单 / `router/routes/modules`。  
组件已由 `import.meta.glob('../views/**/*.vue')` 收录；由 **`zxplat_menus` + 权限授权** 挂载。

约定与现网种子一致：`component` 形如 `/demo/ui-spec/.../index`（对应 `apps/web-ele/src/views/demo/ui-spec/.../index.vue`）。

> **本地库写入**：`node apps/web-ele/src/views/demo/ui-spec/_seed_ui_spec_menus.mjs`（需本机 Postgres `zxplat`）。  
> 目录「UI 样式典型」`code=ui_spec_demo`；`ROLE_ADMIN`（provider_key=`1`）授 `Navigation.UiSpec*`。重新登录后侧栏可见。

## 目录

| 显示名 | code | path | component | menu_type |
|--------|------|------|-----------|-----------|
| UI 样式典型 | `ui_spec_demo` | `/demo/ui-spec` | （空） | `directory` |

## 子菜单（叶子 · 按规范对照序）

| 显示名 | 基线 | code | path | component | 真实业务源 |
|--------|------|------|------|-----------|------------|
| L2 门诊挂号 | L2 嵌工作台 | `UiSpecL2OutpatientRegister` | `/demo/ui-spec/l2-outpatient-register` | `/demo/ui-spec/l2-outpatient-register/index` | `/outpatient/charge/register` |
| L2 住院登记 | L2 嵌工作台 | `UiSpecL2InpatientRegister` | `/demo/ui-spec/l2-inpatient-register` | `/demo/ui-spec/l2-inpatient-register/index` | `/inpatient/charge/register` |
| L2 频次 | L2 | `UiSpecL2Frequency` | `/demo/ui-spec/l2-frequency` | `/demo/ui-spec/l2-frequency/index` | `/basic/frequency` |
| L2 供应商 | L2 | `UiSpecL2Supplier` | `/demo/ui-spec/l2-supplier` | `/demo/ui-spec/l2-supplier/index` | `/basic/supplier` |
| L2 诊断目录 | L2 树表 | `UiSpecL2DiagnosisCatalog` | `/demo/ui-spec/l2-diagnosis-catalog` | `/demo/ui-spec/l2-diagnosis-catalog/index` | `/basic/diagnosiscatalog` |
| L2 药品目录 | L2 大表 | `UiSpecL2MedicationCatalog` | `/demo/ui-spec/l2-medication-catalog` | `/demo/ui-spec/l2-medication-catalog/index` | `/basic/medicationcatalog` |
| L3 药库单据详情 | L3 | `UiSpecL3WarehouseDocDetail` | `/demo/ui-spec/l3-warehouse-document-detail` | `/demo/ui-spec/l3-warehouse-document-detail/index` | `/report/document-detail/warehouse` |
| L3 护士工作量 | L3 | `UiSpecL3NurseWorkload` | `/demo/ui-spec/l3-nurse-workload` | `/demo/ui-spec/l3-nurse-workload/index` | `/report/nurse-workload` |
| L4 药库订货单 | L4 | `UiSpecL4PurchaseOrder` | `/demo/ui-spec/l4-purchase-order` | `/demo/ui-spec/l4-purchase-order/index` | `/inventory/warehouse/purchase-order` |
| L4 护士站划价弹窗 | L4 | `UiSpecL4NursePricingDialog` | `/demo/ui-spec/l4-nurse-pricing-dialog` | `/demo/ui-spec/l4-nurse-pricing-dialog/index` | 护士站 `BatchPricingDialog` |
| L4 取药科室配置 | L4 | `UiSpecL4DispenseDeptConfig` | `/demo/ui-spec/l4-dispense-dept-config` | `/demo/ui-spec/l4-dispense-dept-config/index` | `/basic/servicelocation` |
| L1 挂号明细 | L1b（细皮待定） | `UiSpecL1RegistrationDetail` | `/demo/ui-spec/l1-registration-detail` | `/demo/ui-spec/l1-registration-detail/index` | `/report/outpatient-registration-detail` |

权限：`Navigation.UiSpec*`；需能访问对应真实业务接口的账号。

## 说明

- **L2 列表金标**：`l2-medication-catalog`（`L2ListShell` + `L2QueryBar` + `L2QueryField` 左 label）。  
  频次 / 供应商 / 诊断 / 门诊挂号历史 / 住院登记列表均按此同构自研壳；**禁止**再只叠 TableLayout 表皮。  
- 门诊挂号 / 住院登记 demo：列表壳对齐 L2；完整挂号/登记弹窗点工具条进生产页。  
- L3 / L4：报表壳 / 行编辑叠皮。  
- L1s 选择器无独立路由，在挂号/开立里点选弹层即可。  
- 插入菜单后给角色授权并**重新登录**（或刷新权限）才会出现侧栏。
