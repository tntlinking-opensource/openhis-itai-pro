# EMR 入院记录 — 结构化诊断与入院病情示例

> **用途**：供 MRMS 病案首页「导入诊断」时，从 EMR 文书自动回填 `admCondCode`（入院病情）  
> **消费方**：`EmrAdmissionConditionExtension`（`zxplat-plugin/zxplat-module-emr` bridge）  
> **现行状态（2026-11-23）**：正文唯一格式为 Canvas 信封；服务端按 `conceptId` 解析入院病情**尚未实现**，扩展当前恒返回空映射。入院病情以病案首页表单手工/HIS 诊断为主。  
> **关联**：[03-病案首页-详细设计.md](./03-病案首页-详细设计.md) §5.3

---

## 1. 入院病情字典（adm_cond_type / 4401 adm_cond_code）

与术语 `ter_code_system.id = 434`（入院病情类型）对齐，病案首页存 **code 字符串**：

| code | 含义 |
|------|------|
| `1` | 有 |
| `2` | 临床未确定 |
| `3` | 情况不明 |
| `4` | 无 |

MRMS 按 **ICD-10 编码（大写）** 与诊断行匹配，例如 `J18.9` → `1`。

---

## 2. 规划中的 Canvas 约定（待服务端解析落地）

建议在入院记录模板中预留控件 `conceptId`（与元数据 `fieldKey` 对齐），值存 JSON 数组字符串，例如：

```json
[
  {
    "diagCode": "J18.900",
    "diagName": "肺炎，未特指",
    "admCondCode": "1"
  },
  {
    "diagCode": "I10.x00",
    "diagName": "原发性高血压",
    "admCondCode": "2"
  }
]
```

**字段别名**（落地解析器时建议识别）：`diagCode` / `icdCode` / `conditionCode`；`admCondCode` / `admCond` / `adm_cond_code` / `admCondType` / `adm_cond_type`。

Canvas 信封形态见 `docs/模块/zxplat-module-emr/18-Canvas病历与content契约.md`。

---

## 3. 文书类型优先级（查询侧）

**文书类型**：`document_type_code = ADMISSION_RECORD`（优先；其次 `DISCHARGE_SUMMARY`，再其余同就诊文书）。

---

## 4. 变更记录

| 日期 | 说明 |
|------|------|
| 2026-11-23 | 移除旧编辑器节点示例；标明 Canvas + 服务端解析占位 |
