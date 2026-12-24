# wkf_service_request

| 项 | 说明 |
|----|------|
| 表名 | `wkf_service_request` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 service request |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 69 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `bus_no` | `varchar(255)` | 是 |  | 业务编号 |
| `prescription_no` | `varchar(255)` | 是 |  | 处方编号 |
| `based_on_table` | `varchar(255)` | 是 |  | 依据表名 |
| `based_on_id` | `int8` | 是 |  | basedon标识 |
| `requisition_id` | `int8` | 是 |  | requisition标识 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `intent_enum` | `varchar(255)` | 是 |  | intent枚举值 |
| `category_enum` | `varchar(255)` | 否 |  | category枚举值 |
| `group_id` | `int8` | 是 |  | 分组标识 |
| `priority_enum` | `varchar(255)` | 是 |  | priority枚举值 |
| `perform_flag` | `bool` | 是 |  | perform标志位 |
| `activity_id` | `int8` | 否 |  | 活动标识 |
| `quantity` | `numeric(18,2)` | 否 |  | 数量 |
| `unit_code` | `varchar(255)` | 否 |  | 单元编码 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `req_opened_time` | `timestamptz(6)` | 是 |  | 开立时间（首次建草稿） |
| `req_authored_time` | `timestamptz(6)` | 是 |  | 签发时间 |
| `requester_id` | `int8` | 否 |  | requester标识 |
| `performer_type_code` | `varchar(255)` | 是 |  | performer类型编码 |
| `performer_id` | `int8` | 是 |  | performer标识 |
| `performer_check_id` | `int8` | 是 |  | performercheck标识 |
| `check_time` | `timestamptz(6)` | 是 |  | check时间 |
| `stop_performer_check_id` | `int8` | 是 |  | 停嘱校对人（护士 Practitioner）；空表示停嘱待校或未停嘱 |
| `stop_check_time` | `timestamptz(6)` | 是 |  | 停嘱校对时间；与 stop_performer_check_id 成对 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `reason_text` | `varchar(255)` | 是 |  | 原因文本 |
| `contract_id` | `int8` | 是 |  | 合同标识 |
| `occurrence_start_time` | `timestamptz(6)` | 是 |  | occurrence开始时间 |
| `occurrence_end_time` | `timestamptz(6)` | 是 |  | 计划结束时间 |
| `stop_time` | `timestamptz(6)` | 是 |  | 停嘱时间 |
| `stopper_id` | `int8` | 是 |  | 停嘱人（医务人员主键） |
| `relevant_history_id` | `int8` | 是 |  | relevanthistory标识 |
| `refund_service_id` | `int8` | 是 |  | refund服务标识 |
| `content_json` | `varchar(255)` | 是 |  | 内容JSON |
| `yb_class_enum` | `varchar(255)` | 是 |  | 医保class枚举值 |
| `print_count` | `int4` | 是 |  | 打印count |
| `encounter_diagnosis_ids` | `varchar(2000)` | 是 |  | 绑定就诊诊断主键 CSV（有序，首位为主诊断 adm_encounter_diagnosis.id） |
| `therapy_enum` | `varchar(255)` | 是 |  | therapy枚举值 |
| `rate_code` | `varchar(255)` | 是 |  | rate编码 |
| `parent_id` | `int8` | 是 |  | parent标识 |
| `generate_source_enum` | `varchar(255)` | 是 |  | generate来源枚举值 |
| `remark` | `varchar(255)` | 是 |  | 备注 |
| `entrust_content` | `varchar(255)` | 是 |  | 嘱托内容 |
| `sort_number` | `int4` | 是 |  | 排序号 |
| `execution_count` | `int4` | 是 |  | 服务申请聚合根（非药品医嘱） |
| `main_procedure_flag` | `bool` | 是 |  | 主手术标志（医师申请）；空则病案首页补；非护士执行职责 |
| `procedure_level_code` | `varchar(64)` | 是 |  | 手术级别字典码（医师申请/目录）；空则病案首页补；非护士执行职责 |
| `incision_type_code` | `varchar(64)` | 是 |  | 切口类别字典码（医师申请可预填） |
| `anesthesia_method_code` | `varchar(64)` | 是 |  | 麻醉方法字典码（医师申请可预填；真源宜麻醉侧/首页） |
| `procedure_time` | `timestamptz(6)` | 是 |  | 手术时间（医师申请可填；执行拷贝至 cln_procedure.procedure_time，护士可改；非 occurrence_time） |
| `surgeon_id` | `int8` | 是 |  | 主刀医师（申请预填；执行写入 cln_procedure_performer） |
| `first_assistant_id` | `int8` | 是 |  | 一助（申请预填；执行写入 performer） |
| `second_assistant_id` | `int8` | 是 |  | 二助（申请预填；执行写入 performer） |
| `nurse_id` | `int8` | 是 |  | 配合护士（申请预填；执行护士可改写，真源 cln_procedure_performer） |
| `anesthetist_id` | `int8` | 是 |  | 麻醉医师（申请预填；执行写入 performer） |
| `nested_anesthesia_prescription_no` | `varchar(64)` | 是 |  | 嵌套麻醉申请单号（手术 AR 关联麻醉 AR；可空） |
| `procedure_definition_id` | `int8` | 是 |  | 国临手术定义主键（cln_procedure_definition.id）；术式行必填，加收/麻醉行为空；临床真源，非计费锚 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
