# -*- coding: utf-8 -*-
"""从 ZXPlat 源码再生开源文档中的表设计与功能详解。

只读 Flyway DDL 与 *AppService.java，不读取院点 project-H* 脚本。
在本目录执行：python _gen_from_code.py
"""
from __future__ import annotations

import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]  # zxplat/
OUT = Path(__file__).resolve().parent
TABLE_DIR = OUT / "05.表设计说明"
FEATURE_DIR = OUT / "02-功能详解"

SKIP_DIR_PARTS = {
    "project-h22010202493",
    "project-h22010402403",
    "project-h22010200596",
    "project-openhis",
    "health-dev",
    "_templates",
    "target",
}

AUDIT_ID_COLS = {
    "id",
    "tenant_id",
    "created_by",
    "updated_by",
    "deleted_by",
    "org_id",
    "organization_id",
}

PREFIX_ORDER = [
    ("zxplat_qrtz_", "调度（Quartz）"),
    ("zxplat_", "平台"),
    ("adm_", "行政管理（ADM）"),
    ("cln_", "临床（CLN）"),
    ("fin_", "财务（FIN）"),
    ("med_", "药品（MED）"),
    ("wkf_", "工作流与供应（WKF）"),
    ("ter_", "术语（TER）"),
    ("cus_", "自定义（CUS）"),
    ("mrms_", "病案（MRMS）"),
    ("prt_", "打印（PRT）"),
    ("peis_", "体检（PEIS）"),
    ("bkg_", "预约（BKG）"),
    ("emr_", "电子病历（EMR）"),
    ("yb_", "医保（YB）"),
    ("lis_", "检验（LIS）"),
    ("pacs_", "影像（PACS）"),
    ("img_", "影像存储（Imaging）"),
    ("campus_", "校务（Campus）"),
    ("cmp_", "校务（Campus）"),
    ("einv_", "电子票据"),
    ("upc_", "银联 BPC"),
    ("bpc_", "银联 BPC"),
    ("msfx_", "码上放心"),
    ("map_", "小程序"),
    ("wi_", "工伤"),
    ("dia_", "诊断与体征"),
    ("doc_", "单据快照"),
    ("inventory_", "库存锁定"),
]

SEG = {
    "outpatient": "门诊",
    "inpatient": "住院",
    "financial": "财务",
    "finance": "财务",
    "registration": "挂号",
    "pharmacy": "药房",
    "nursestation": "护士站",
    "doctorstation": "医生站",
    "dispense": "发药",
    "summarydispense": "汇总发药",
    "returnmedicine": "退药",
    "dispenserecord": "发退药记录",
    "prescriptionquery": "处方查询",
    "prescriptionreview": "处方点评",
    "dailysettlement": "日结",
    "daysettlement": "日结",
    "charge": "收费",
    "refund": "退费",
    "settle": "结算",
    "unsettle": "反结",
    "reversesettle": "反结",
    "deposit": "预交金",
    "prepayment": "预交金",
    "encounter": "就诊",
    "encountermanage": "患者管理",
    "diagnosis": "诊断",
    "order": "医嘱",
    "orderentry": "医嘱开立",
    "orderexecute": "医嘱执行",
    "ordercancelexecute": "取消执行",
    "orderaudit": "医嘱校对",
    "refundapplication": "申请退费",
    "admissionrequest": "住院申请",
    "tcm": "中医",
    "chinesemedicine": "中医",
    "emr": "病历",
    "record": "病历",
    "atdmanager": "入出转",
    "inpatientbilling": "划价",
    "billing": "计费",
    "costdetail": "费用明细",
    "feedetail": "费用明细",
    "dispensesummary": "汇总领药",
    "autocount": "自动计费",
    "autocharge": "自动计费",
    "temperature": "体温单",
    "nursing": "护理",
    "trace": "追溯码",
    "tracenumber": "追溯码",
    "approval": "审批",
    "handover": "交账",
    "priceadjustment": "调价",
    "priceadjustdetail": "调价明细",
    "inventory": "库存",
    "inventorydetail": "库存明细",
    "inventoryopening": "库存期初",
    "warehouse": "药库",
    "whs": "药库",
    "purchase": "进货",
    "purchaseorder": "订货",
    "stockin": "入库",
    "stockout": "出库",
    "returnsupplier": "退货",
    "stocktake": "盘点",
    "gainloss": "损益",
    "transferin": "调入",
    "transferout": "调出",
    "requisition": "请领",
    "issue": "出库",
    "department": "科室",
    "dep": "科室",
    "pha": "药房",
    "basic": "基础",
    "medicationcatalog": "药品目录",
    "devicecatalog": "耗材目录",
    "servicecatalog": "诊疗目录",
    "catalog": "目录",
    "patient": "患者",
    "ordertemplate": "组套模板",
    "template": "模板",
    "print": "打印",
    "printdesign": "打印设计",
    "printtask": "打印任务",
    "printlog": "打印日志",
    "report": "报表",
    "workload": "工作量",
    "medicationdispense": "发药报表",
    "consumableusage": "耗材使用",
    "mrms": "病案",
    "caserecord": "病案",
    "homepage": "病案首页",
    "peis": "体检",
    "physicalexam": "体检",
    "pacs": "影像",
    "lis": "检验",
    "insurance": "医保",
    "miniapp": "小程序",
    "medicaltech": "医技",
    "execution": "执行",
    "chargeitem": "费用",
    "shared": "共用",
    "payment": "支付",
    "clinical": "临床",
    "config": "配置",
    "settings": "参数",
    "system": "系统参数",
    "device": "设备",
    "modality": "模态",
    "registrationdesk": "登记",
    "deptdesk": "分科诊台",
    "masterreview": "总检",
    "group": "团检",
    "groupcharge": "团检收费",
    "recheck": "复查",
    "archive": "健康档案",
    "history": "历史",
    "grant": "报告发放",
    "diagnosisconfig": "诊断配置",
    "upload": "上传",
    "inbound": "入库",
    "boxexpand": "箱码",
    "document": "文书",
    "invoke": "调用",
    "audit": "审核",
    "orderingress": "接单",
    "sampling": "采样",
    "result": "结果",
    "specimen": "标本",
    "labdevice": "检验设备",
    "booking": "预约",
    "campus": "校务",
    "schedule": "号源",
    "queue": "叫号",
    "identity": "身份",
    "student": "师生",
    "staff": "职工",
    "catalogmatch": "目录对照",
    "settlement": "结算",
    "recon": "对账",
    "person": "人员",
    "prescription": "处方",
    "invoice": "票据",
    "unionpay": "银联",
    "bpc": "BPC",
    "msfx": "码上放心",
    "workinjury": "工伤",
    "wi": "工伤",
    "chs": "医保",
    "elep": "电子处方",
    "einvoice": "电子票据",
    "boss": "财政票据",
    "query": "查询",
    "manage": "管理",
    "admin": "管理",
    "opening": "期初",
    "detail": "明细",
    "summary": "汇总",
    "cancel": "取消",
    "return": "退",
    "apply": "申请",
    "request": "申请",
    "surgeryanesth": "手术麻醉",
    "surgery": "手术",
    "anesth": "麻醉",
    "vitalsign": "生命体征",
    "nurserecord": "护理记录",
    "bed": "床位",
    "transfer": "转科",
    "discharge": "出院",
    "admission": "入院",
    "window": "窗口",
    "cashier": "收费",
    "dayend": "日结",
    "dailyclose": "日结",
    "closeshift": "交账",
    "shift": "交班",
    "account": "交账",
    "reconcile": "对账",
    "importing": "导入",
    "batchimport": "批量导入",
    "gate": "门禁",
    "editgate": "编辑门禁",
    "three": "三大目录",
    "definition": "定义",
    "supplier": "供应商",
    "location": "库房",
    "organization": "机构",
    "practitioner": "人员",
    "terminology": "术语",
    "frequency": "频次",
    "contract": "费用性质",
    "menu": "菜单",
    "user": "用户",
    "role": "角色",
    "permission": "权限",
    "tenant": "租户",
    "job": "任务",
    "runtime": "运行时",
    "task": "任务",
    "log": "日志",
    "design": "设计",
    "workbench": "工作台",
    "personal": "个检",
    "dept": "分科",
    "master": "总检",
    "review": "总检",
    "desk": "诊台",
    "exam": "检查",
    "reportprint": "报告打印",
    "reportgrant": "报告发放",
    "healtharchive": "健康档案",
    "module": "模块",
    "settingsapp": "参数",
    "fee": "费用清单",
    "feelist": "费用清单",
    "chg": "计费",
    "exe": "执行",
    "nur": "护士站",
    "dor": "医生站",
    "pha": "药房",
    "fin": "财务",
    "inv": "库存",
    "bas": "基础",
    "rpt": "报表",
    "op": "门诊",
    "ip": "住院",
    "mt": "医技",
    "patientlist": "患者列表",
    "medication": "药品",
    "consumable": "耗材",
    "usage": "使用",
    "inout": "入出",
    "movement": "入出",
    "statistic": "统计",
    "statistics": "统计",
    "doctor": "医生",
    "nurse": "护士",
    "workloadstat": "工作量统计",
    "channel": "渠道",
    "revise": "订正",
    "paymentchannel": "支付渠道",
    "specimenmerge": "标本合管",
    "merge": "合管",
    "tube": "合管",
    "mapping": "对照",
    "itemmapping": "项目对照",
    "critical": "危急值",
    "instrument": "仪器",
    "collect": "采集",
    "sendout": "外送",
    "barcode": "条码",
    "sample": "样本",
    "verify": "审核",
    "publish": "发布",
    "image": "影像",
    "study": "检查",
    "modalityconfig": "模态",
    "deviceconfig": "设备",
    "systemconfig": "系统参数",
    "reporttemplate": "报告模板",
    "reportaudit": "报告审核",
    "reportquery": "报告查询",
    "examexecution": "检查执行",
    "box": "箱码",
    "expand": "展开",
    "supplier map": "供应商对照",
    "suppliermap": "供应商对照",
    "download": "下载",
    "notice": "通知",
    "sign": "签到",
    "clearing": "清算",
    "feedback": "反馈",
    "presettle": "预结算",
    "feeupload": "费用上传",
    "catalogdownload": "目录下载",
    "detailaudit": "明细审核",
    "gateaudit": "审核门禁",
    "call": "叫号",
    "slot": "号源",
    "policy": "号别",
    "source": "号源",
    "bedbooking": "床位预约",
    "appointment": "预约",
    "identitybind": "身份绑定",
    "auth": "登录",
    "session": "会话",
    "studentarchive": "师生档案",
    "publicfund": "公费医疗",
    "campusorg": "校务组织",
    "documentwrite": "文书书写",
    "templatedesign": "模板设计",
    "homepageupload": "首页上传",
    "weistat": "卫统",
    "hqms": "HQMS",
    "coding": "编码",
    "borrow": "借阅",
    "quality": "质控",
    "catalogedit": "目录维护",
    "importcatalog": "目录导入",
    "three catalog": "三大目录",
    "threecatalog": "三大目录",
    "editlock": "编辑门禁",
    "lock": "门禁",
    "openingstock": "库存期初",
    "stock": "库存",
    "check": "盘点",
    "loss": "损益",
    "profit": "损益",
    "allocate": "调拨",
    "allotin": "调入",
    "allotout": "调出",
    "applybuy": "采购申请",
    "receive": "领用",
    "giveback": "退领",
    "initial": "期初",
    "balance": "结存",
    "period": "期间",
    "flow": "流转",
    "traceflow": "追溯码流转",
    "tracequery": "追溯码查询",
    "adjustprice": "调价",
    "adjustdetail": "调价明细",
    "financeapproval": "财务审批",
    "submitapproval": "交账审批",
    "dayreport": "日结",
    "ipday": "住院日结",
    "opday": "门诊日结",
    "phaday": "药房日结",
    "medusage": "药品使用",
    "patientmed": "患者用药",
    "cancelreg": "退号",
    "reprint": "补打",
    "correctdept": "改科室",
    "followup": "复诊",
    "duplicate": "重复挂号",
    "benefit": "优惠",
    "contractmatch": "费用性质",
    "receipt": "回执",
    "slip": "凭条",
    "list": "列表",
    "page": "查询",
    "save": "保存",
    "submit": "提交",
    "confirm": "确认",
    "init": "初始化",
    "options": "下拉",
    "lookup": "检索",
    "search": "检索",
    "create": "新建",
    "update": "修改",
    "delete": "删除",
    "get": "查询",
    "find": "查询",
    "load": "加载",
    "export": "导出",
    "import": "导入",
    "printpreview": "打印预览",
    "preview": "预览",
    "bind": "绑定",
    "unbind": "解绑",
    "assign": "分配",
    "execute": "执行",
    "stop": "停止",
    "void": "作废",
    "red": "冲红",
    "offset": "冲抵",
    "pay": "支付",
    "refundpay": "退款",
    "close": "结账",
    "open": "打开",
    "enable": "启用",
    "disable": "停用",
    "copy": "复制",
    "sort": "排序",
    "move": "移动",
    "finish": "完成",
    "start": "开始",
    "pause": "暂停",
    "resume": "恢复",
    "sync": "同步",
    "pull": "拉取",
    "push": "推送",
    "callback": "回调",
    "notify": "通知",
    "signon": "签到",
    "signoff": "签退",
    "readcard": "读卡",
    "settlepay": "结算支付",
    "presettle": "预结算",
    "uploadfee": "费用上传",
    "downloadcatalog": "目录下载",
    "matchcatalog": "目录对照",
    "reversal": "冲正",
    "correction": "冲正",
    "dailyrecon": "日对账",
    "detailrecon": "明细对账",
    "clearapply": "清算申请",
    "feedbackaudit": "审核反馈",
    "personinfo": "人员信息",
    "encountermap": "就诊对照",
    "funddetail": "基金分项",
    "prescriptionupload": "处方上传",
    "prescriptionundo": "处方撤销",
    "invoiceissue": "开票",
    "invoicereverse": "冲红票据",
    "invoicequery": "票据查询",
    "orderpay": "下单支付",
    "orderquery": "支付查询",
    "orderrefund": "支付退款",
    "traceupload": "追溯上传",
    "billupload": "单据上传",
    "codeexpand": "箱码展开",
    "login": "登录",
    "bindpatient": "绑定患者",
    "appointmentreg": "预约挂号",
    "reportlist": "报告列表",
    "payorder": "缴费",
    "queuecall": "叫号",
    "takesource": "取号",
    "releasesource": "放号",
    "stopsource": "停诊",
    "bedreserve": "床位预约",
    "orgsync": "组织同步",
    "identitysync": "身份同步",
    "quota": "额度",
    "write": "书写",
    "signdoc": "签名",
    "submitdoc": "提交文书",
    "printdoc": "打印文书",
    "templatemgr": "模板管理",
    "element": "元素",
    "snippet": "片段",
    "outline": "大纲",
    "qc": "质控",
    "borrowrecord": "借阅",
    "cataloging": "编目",
    "uploadmrms": "病案上传",
    "seal": "封存",
    "unseal": "解封",
    "recall": "召回",
    "archivecase": "归档",
    "reject": "退回",
    "accept": "接收",
    "dispensebatch": "汇总发药",
    "returndrug": "退药",
    "senddrug": "发药",
    "makeup": "补发",
    "withhold": "预扣",
    "releasewithhold": "释放预扣",
    "traceassign": "追溯码分配",
    "skintest": "皮试",
    "infusion": "输液",
    "treatment": "处置",
    "execorder": "执行医嘱",
    "prooforder": "校对医嘱",
    "stoporder": "停止医嘱",
    "cancelorder": "取消医嘱",
    "addorder": "开立医嘱",
    "saveorder": "保存医嘱",
    "signdiag": "签署诊断",
    "savediag": "保存诊断",
    "receivepatient": "接诊",
    "cancelreceive": "取消接诊",
    "finishvisit": "诊毕",
    "callnext": "叫号",
    "regfee": "挂号费",
    "changdept": "改科室",
    "changedoctor": "改医生",
    "cancelregno": "退号",
    "reprintslip": "补打",
    "buildpatient": "建档",
    "findpatient": "检索患者",
    "selectslot": "选号",
    "confirmreg": "确认挂号",
    "payreg": "缴挂号费",
    "ipregister": "住院登记",
    "ipdeposit": "预交金",
    "ipsettle": "住院结算",
    "ipunsettle": "住院反结",
    "ipdayend": "住院日结",
    "opdayend": "门诊日结",
    "phadayend": "药房日结",
    "opcharge": "门诊收费",
    "oprefund": "门诊退费",
    "opfeedetail": "门诊费用明细",
    "ipfeedetail": "住院费用明细",
    "opdispense": "门诊发药",
    "opreturn": "门诊退药",
    "ipdispense": "住院发药",
    "ipreturn": "住院退药",
    "ipsummary": "住院汇总发药",
    "oprecord": "门诊发退药记录",
    "iprecord": "住院发退药记录",
    "oprxquery": "门诊处方查询",
    "oprxreview": "门诊处方点评",
    "inusep": "患者用药",
    "nursework": "护士工作量",
    "doctorwork": "医生工作量",
    "opconsumable": "门诊耗材",
    "ipconsumable": "住院耗材",
    "opdispensereport": "门诊发药报表",
    "ipdispensereport": "住院发药报表",
    "ipinout": "住院入出明细",
    "billdetail": "单据明细",
    "stockperiod": "期初期末",
    "tracequeryrpt": "追溯码查询",
    "tracemove": "追溯码流转",
    "whspurchase": "药库订货",
    "whsreceipt": "药库进货",
    "whsissue": "药库出库",
    "whsreturn": "药库退货",
    "whsreturnin": "退库入库",
    "whscheck": "药库盘点",
    "whsloss": "药库损益",
    "whsin": "药库调入",
    "whsout": "药库调出",
    "phain": "药房入库",
    "phareq": "药房请领",
    "phareturnwhs": "药房退库",
    "phacheck": "药房盘点",
    "phaloss": "药房损益",
    "phainallot": "药房调入",
    "phaoutallot": "药房调出",
    "depreq": "科室请领",
    "depissue": "科室领用",
    "depreturn": "科室退领",
    "depcheck": "科室盘点",
    "deploss": "科室损益",
    "depapply": "科室采购申请",
    "depstock": "科室库存",
    "openstock": "库存期初",
    "stockline": "库存明细",
    "priceadj": "价格调整",
    "priceadjline": "调价明细",
    "finapprove": "财务审批",
    "shiftapprove": "交账审批",
    "cataloggate": "三大目录编辑门禁",
    "drugimport": "药品目录批量导入",
    "orderset": "组套模板",
    "printdesigner": "打印设计",
    "printjob": "打印任务",
    "printjournal": "打印日志",
    "peisreg": "个检登记",
    "peisdept": "分科诊台",
    "peismaster": "总检诊台",
    "peisgroup": "团检管理",
    "peischarge": "体检收费",
    "peisgroupcharge": "团检收费",
    "peisreport": "体检报告",
    "peisgrant": "报告发放",
    "peisrecheck": "复查",
    "peisarchive": "健康档案",
    "peiscatalog": "体检目录",
    "peisdiag": "体检诊断",
    "peissetting": "体检参数",
    "peishistory": "体检历史",
    "lisbench": "采样工作台",
    "lisaudit": "结果审核",
    "lisingress": "HIS接单",
    "lisconfig": "LIS参数",
    "pacsreg": "PACS登记",
    "pacsexe": "PACS执行",
    "pacsaudit": "PACS报告审核",
    "pacsquery": "PACS报告查询",
    "pacsmodality": "PACS模态",
    "pacsdevice": "PACS设备",
    "pacstemplate": "PACS报告模板",
    "pacssetting": "PACS参数",
    "emrwrite": "电子病历书写",
    "emrtemplate": "电子病历模板",
    "bookreg": "预约挂号",
    "bookbed": "床位预约",
    "bookcall": "叫号",
    "chsgate": "医保明细审核",
    "wijilin": "吉林工伤",
    "elepjilin": "吉林电子处方",
    "einvboss": "财政电子票据",
    "upbpc": "银联BPC",
    "msfxup": "码上放心上传",
    "msfxbox": "码上放心箱码",
    "miniappauth": "小程序登录",
    "campusext": "校医院",
    "mrmshome": "病案首页",
    "labdevice": "检验设备",
    "specimentube": "标本合管",
    "mtfee": "医技费用清单",
    "mtchg": "医技计费",
    "mtexe": "医技执行",
    "channelrevise": "支付渠道订正",
    "ipmeduse": "住院患者药品使用",
    "oprxcomment": "门诊处方点评",
    "nursestation": "护士站",
    "doctorstation": "医生站",
    "ordermanage": "医嘱",
    "patientmanage": "患者管理",
    "cost": "费用",
    "autoexec": "自动计费",
    "cancelexecute": "取消执行",
    "executeorder": "医嘱执行",
    "auditorder": "医嘱校对",
    "adt": "入出转",
    "atd": "入出转",
    "manager": "管理",
    "anesthesia": "麻醉",
    "operation": "手术",
    "procedure": "手术",
    "homepageproc": "手术",
    "diagnosisentry": "诊断录入",
    "visitmanage": "就诊管理",
    "medicalrecord": "病历",
    "herbal": "中医",
    "western": "西医",
    "applyip": "住院申请",
    "applyrefund": "申请退费",
    "rx": "处方",
    "commentrx": "处方点评",
    "queryrx": "处方查询",
    "recorddispense": "发退药记录",
    "dayclose": "日结",
    "pharmacyday": "药房日结",
    "chargeday": "收费日结",
    "settleday": "结算日结",
    "prepay": "预交金",
    "advance": "预交金",
    "countersettle": "反结",
    "finalsettle": "结算",
    "registerip": "住院登记",
    "registerop": "门诊挂号",
    "outpatientcharge": "门诊收费",
    "outpatientrefund": "门诊退费",
    "inpatientsettle": "住院结算",
    "inpatientdeposit": "住院预交金",
    "inpatientregister": "住院登记",
    "inpatientreturn": "住院退药",
    "inpatientdispense": "住院发药",
    "outpatientdispense": "门诊发药",
    "outpatientreturn": "门诊退药",
    "summarysend": "汇总发药",
    "warehouseorder": "药库订货单",
    "warehousereceipt": "药库进货单",
    "warehouseissue": "药库出库单",
    "warehousereturn": "药库退货单",
    "warehousecheck": "药库盘库单",
    "warehouseloss": "药库损益单",
    "pharmacyin": "药房入库单",
    "pharmacyreq": "药房请领单",
    "pharmacyreturn": "药房退库单",
    "pharmacycheck": "药房盘点单",
    "pharmacyloss": "药房损益单",
    "deptreq": "科室请领单",
    "deptissue": "科室领用单",
    "deptreturn": "科室退领单",
    "deptcheck": "科室盘点单",
    "deptloss": "科室损益单",
    "deptapply": "科室采购申请单",
    "stockdetail": "库存明细",
    "stockopen": "库存期初",
    "billreport": "单据详情报表",
    "periodstock": "库房期初期末",
    "trace report": "追溯码查询报表",
    "workloaddoctor": "科室医生工作量",
    "workloadnurse": "护士工作量",
    "feedetailop": "门诊费用明细报表",
    "feedetailip": "住院费用明细报表",
    "consumableop": "门诊耗材使用报表",
    "consumableip": "住院耗材使用报表",
    "dispensereportop": "门诊发药报表",
    "dispensereportip": "住院发药报表",
    "inoutip": "住院患者入出明细",
    "regreport": "门诊挂号明细",
    "cataloglock": "三大目录编辑门禁",
    "drugbatchimport": "药品目录批量导入",
    "settemplate": "组套模板",
    "printstudio": "打印设计",
    "printruntime": "打印任务运行时",
    "printaudit": "打印日志",
    "specimencfg": "标本合管配置",
    "serviceitem": "诊疗项目",
    "drugitem": "药品目录",
    "deviceitem": "耗材目录",
    "patientfile": "患者档案",
    "orgunit": "科室病区",
    "stafffile": "职工",
    "dict": "字典",
    "code": "编码",
    "param": "参数",
    "option": "选项",
    "tree": "树",
    "line": "明细行",
    "header": "单头",
    "body": "表体",
    "item": "项目",
    "items": "项目",
    "row": "行",
    "rows": "行",
    "info": "信息",
    "data": "数据",
    "view": "查看",
    "edit": "编辑",
    "maintain": "维护",
    "maintenance": "维护",
    "setup": "设置",
    "preference": "参数",
    "rule": "规则",
    "policyset": "策略",
    "windowcfg": "窗口配置",
    "locationcfg": "执行科室",
    "autogen": "自动生成",
    "binding": "绑定",
    "children": "子项",
    "parent": "上级",
    "actor": "参与者",
    "identifier": "标识",
    "performer": "执行人",
    "observation": "观察",
    "condition": "诊断",
    "proceduredef": "手术定义",
    "activity": "活动",
    "supply": "供应",
    "delivery": "发放",
    "requestform": "申请单",
    "dispenseform": "发放单",
    "inventoryitem": "库存项",
    "definitioncat": "目录",
    "chargeitemdef": "收费项目",
    "healthcareservice": "医疗服务",
    "medicationdef": "药品定义",
    "devicedef": "耗材定义",
    "activitydef": "诊疗定义",
    "encounterdiag": "就诊诊断",
    "accountbill": "账户",
    "invoicebill": "票据",
    "paymentrec": "支付流水",
    "contractdef": "合同",
    "supplierfile": "供应商",
    "traceno": "追溯码",
    "tracerecord": "追溯记录",
    "priceticket": "调价单",
    "frequencydef": "频次",
    "ordersetdef": "组套",
    "locationrule": "执行科室规则",
    "codemap": "编码对照",
    "concepts": "概念",
    "codesystem": "代码系统",
    "printtpl": "打印模板",
    "printtaskrow": "打印任务",
    "casemain": "病案主档",
    "homepagefee": "首页费用",
    "homepagediag": "首页诊断",
    "homepageop": "首页手术",
    "peisext": "体检扩展",
    "groupbatch": "团检批次",
    "groupcompany": "团检单位",
    "groupcontract": "团检合同",
    "grouproster": "团检名单",
    "rechecktask": "复查任务",
    "commonresult": "常见结果",
    "autoexpress": "自动诊断",
    "reportgrant": "报告发放",
    "bkgpolicy": "号源策略",
    "bkgslot": "号源时段",
    "bkgqueue": "候诊队列",
    "emrdoc": "病历文书",
    "emrtpl": "病历模板",
    "ybsettle": "医保结算",
    "ybperson": "医保人员",
    "ybcatalog": "医保目录",
    "ybupload": "医保上传",
    "ybrecon": "医保对账",
    "lissample": "检验样本",
    "lisresult": "检验结果",
    "lisitem": "检验项目",
    "pacsstudy": "检查申请",
    "pacsreport": "检查报告",
    "pacsdevice": "检查设备",
    "imagingstudy": "影像检查",
    "campusstudent": "师生",
    "campusquota": "公费额度",
    "miniappuser": "小程序用户",
    "miniappbind": "小程序绑定",
    "einvbill": "电子票据",
    "bpcorder": "银联订单",
    "msfxrecord": "码上放心上传",
    "msfxmap": "码上放心对照",
    "wisession": "工伤会话",
    "wipresettle": "工伤预结算",
    "eleprx": "电子处方",
    "workitem": "工作项",
    "workitemorder": "工作项医嘱",
    "imaging": "影像",
    "storage": "存储",
    "series": "序列",
    "instance": "实例",
    "grantreport": "发放",
    "personalreg": "个检登记",
    "deptreview": "分科",
    "finalreview": "总检",
    "groupadmin": "团检",
    "healthfile": "健康档案",
    "examhistory": "检查历史",
    "moduleconfig": "模块参数",
    "diagconfig": "诊断配置",
    "catalogconfig": "目录配置",
    "systemparam": "系统参数",
    "devicemgr": "设备",
    "modalitymgr": "模态",
    "tplconfig": "模板配置",
    "regwork": "登记工作台",
    "examwork": "执行工作台",
    "auditwork": "审核工作台",
    "querywork": "查询",
    "uploadwork": "上传工作台",
    "boxwork": "箱码",
    "invokeapi": "出站调用",
    "auditservice": "审核",
    "docservice": "文书",
    "tplservice": "模板",
    "payservice": "支付",
    "authservice": "认证",
    "groupfinance": "团检收费",
    "personalfinance": "个检收费",
    "reportprintsvc": "报告打印",
    "reportgrantsvc": "报告发放",
    "recheckmgr": "复查管理",
    "archivemgr": "档案",
    "historymgr": "历史",
    "settingsmgr": "参数",
    "diagnosismgr": "诊断维护",
    "catalogmgr": "目录维护",
}

APP_GROUP = {
    "outpatient": "门诊",
    "inpatient": "住院",
    "finance": "财务",
    "financial": "财务",
    "inventory": "库存",
    "basic": "基础数据",
    "clinical": "临床共用",
    "medicaltech": "医技",
    "report": "报表",
    "print": "打印",
    "mrms": "病案",
    "peis": "体检",
    "physicalexam": "体检",
    "pacs": "影像",
    "lis": "检验",
    "insurance": "医保编排",
    "miniapp": "小程序",
    "shared": "共用编排",
}

PLUGIN_GROUP = {
    "emr": "电子病历",
    "booking": "预约",
    "campus": "校医院",
    "miniapp": "小程序",
    "pacs": "影像",
    "peis": "体检",
    "lis": "检验",
    "chs-jilin": "吉林医保",
    "work-injury": "吉林工伤",
    "elep-jilin": "电子处方",
    "einvoice-boss": "财政电子票据",
    "unionpay-bpc": "银联 BPC",
    "mashangfangxin": "码上放心",
}

CLASS_TITLE = {
    "OutpatientRegistrationAppService": "门诊挂号",
    "OutpatientChargeAppService": "门诊收费",
    "OutpatientRefundAppService": "门诊退费",
    "OutpatientDaySettlementAppService": "门诊日结",
    "OutpatientFeeDetailAppService": "门诊费用明细",
    "DoctorStationEncounterAppService": "门诊就诊管理",
    "DoctorStationDiagnosisAppService": "门诊诊断录入",
    "DoctorStationOrderAppService": "门诊医嘱开立",
    "DoctorStationRefundApplicationAppService": "门诊申请退费",
    "DoctorStationAdmissionRequestAppService": "门诊住院申请",
    "DoctorStationTcmAppService": "门诊中医",
    "DoctorStationEmrAppService": "门诊病历",
    "OutpatientNurseStationPatientAppService": "门诊护士站",
    "OutpatientPharmacyDispenseAppService": "门诊发药",
    "OutpatientPharmacyReturnAppService": "门诊退药",
    "OutpatientPharmacyDispenseRecordAppService": "门诊发退药记录",
    "OutpatientPharmacyPrescriptionQueryAppService": "门诊处方查询",
    "OutpatientPharmacyPrescriptionReviewAppService": "门诊处方点评",
    "OutpatientPharmacyDaySettlementAppService": "门诊药房日结",
    "InpatientRegistrationAppService": "住院登记",
    "InpatientDepositAppService": "住院预交金",
    "InpatientSettleAppService": "住院结算",
    "InpatientReverseSettleAppService": "住院反结",
    "InpatientDaySettlementAppService": "住院日结",
    "InpatientDoctorStationEncounterAppService": "住院就诊管理",
    "InpatientDoctorStationDiagnosisAppService": "住院诊断录入",
    "InpatientDoctorStationOrderAppService": "住院医嘱开立",
    "InpatientDoctorStationEmrAppService": "住院病历",
    "InpatientDoctorStationTcmAppService": "住院中医",
    "InpatientDoctorStationSurgeryAnesthAppService": "住院手术麻醉",
    "NurseStationEncounterManageAppService": "住院患者管理",
    "NurseStationATDManagerAppService": "入出转管理",
    "NurseStationOrderAuditAppService": "医嘱校对",
    "NurseStationOrderExecuteAppService": "医嘱执行",
    "NurseStationOrderCancelExecuteAppService": "取消执行",
    "NurseStationInpatientBillingAppService": "住院划价",
    "NurseStationCostDetailAppService": "住院护士站费用明细",
    "NurseStationDispenseSummaryAppService": "汇总领药",
    "NurseStationAutoChargeAppService": "住院自动计费",
    "InpatientPharmacyDispenseAppService": "住院发药",
    "InpatientPharmacySummaryDispenseAppService": "住院汇总发药",
    "InpatientPharmacyReturnMedicineAppService": "住院退药",
    "InpatientPharmacyDispenseRecordAppService": "住院发退药记录",
    "InpatientPharmacyMedicationUsageAppService": "住院患者药品使用",
    "InpatientPharmacyDaySettlementAppService": "住院药房日结",
    "FinanceApprovalAppService": "财务审批",
    "ShiftApprovalAppService": "交账审批",
    "PriceAdjustmentAppService": "价格调整",
    "PriceAdjustmentDetailAppService": "调价明细",
    "PaymentChannelReviseAppService": "支付渠道订正",
    "BasicInventoryOpeningAppService": "库存期初",
    "InventoryWarehouseInventoryDetailAppService": "库存明细",
    "MedicationCatalogAppService": "药品目录",
    "DeviceCatalogAppService": "耗材目录",
    "ServiceCatalogAppService": "诊疗目录",
    "PatientAppService": "患者档案",
    "OrderTemplateAppService": "组套模板",
    "LabDeviceAppService": "检验设备",
    "CatalogEditGateAppService": "三大目录编辑门禁",
    "MrmsCaseRecordHomepageAppService": "病案首页",
    "PeisPersonalRegistrationAppService": "个检登记",
    "PeisDeptExamDeskAppService": "分科诊台",
    "PeisMasterReviewDeskAppService": "总检诊台",
    "PeisGroupCheckAdminAppService": "团检管理",
    "PhysicalExamChargeAppService": "体检收费",
    "PhysicalExamGroupChargeAppService": "团检收费",
    "PeisReportPrintAppService": "体检报告打印",
    "PeisReportGrantAppService": "体检报告发放",
    "PeisRecheckManageAppService": "体检复查",
    "PeisHealthArchiveAppService": "体检健康档案",
    "PeisExamHistoryAppService": "体检历史",
    "PeisCatalogConfigAppService": "体检目录",
    "PeisDiagnosisConfigAppService": "体检诊断配置",
    "PeisModuleSettingsAppService": "体检参数",
    "PacsRegistrationAppService": "PACS登记",
    "PacsExamExecutionAppService": "PACS检查执行",
    "PacsReportAuditAppService": "PACS报告审核",
    "PacsReportQueryAppService": "PACS报告查询",
    "PacsModalityConfigAppService": "PACS模态",
    "PacsDeviceConfigAppService": "PACS设备",
    "PacsReportTemplateConfigAppService": "PACS报告模板",
    "PacsSystemConfigAppService": "PACS系统参数",
    "TemplateAppService": "电子病历模板",
    "DocumentAppService": "电子病历文书",
    "UnionPayBpcAppService": "银联BPC支付",
    "MsfxUploadWorkbenchAppService": "码上放心上传",
    "MsfxBoxExpandAppService": "码上放心箱码",
    "WorkInjuryInvokeAppService": "吉林工伤调用",
    "InsuranceDetailAuditGateAppService": "医保明细审核",
}

DROP_SEGMENTS = {
    "service",
    "services",
    "application",
    "plugin",
    "impl",
    "support",
    "dto",
    "request",
    "response",
    "financial",
    "finance",
}


def domain_of(table: str) -> str:
    for prefix, label in PREFIX_ORDER:
        if table.startswith(prefix):
            return label
    return "其它"


def strip_sql_comments(sql: str) -> str:
    sql = re.sub(r"/\*.*?\*/", " ", sql, flags=re.S)
    sql = re.sub(r"--[^\n]*", " ", sql)
    return sql


def unquote_ident(name: str) -> str:
    name = name.strip().strip('"')
    if "." in name:
        name = name.split(".")[-1].strip('"')
    return name.lower()


def split_top(body: str) -> list[str]:
    parts: list[str] = []
    buf: list[str] = []
    depth = 0
    in_s = False
    i = 0
    while i < len(body):
        ch = body[i]
        if ch == "'" and not in_s:
            in_s = True
            buf.append(ch)
        elif ch == "'" and in_s:
            if i + 1 < len(body) and body[i + 1] == "'":
                buf.append("''")
                i += 1
            else:
                in_s = False
                buf.append(ch)
        elif not in_s and ch == "(":
            depth += 1
            buf.append(ch)
        elif not in_s and ch == ")":
            depth -= 1
            buf.append(ch)
        elif not in_s and ch == "," and depth == 0:
            parts.append("".join(buf).strip())
            buf = []
        else:
            buf.append(ch)
        i += 1
    tail = "".join(buf).strip()
    if tail:
        parts.append(tail)
    return [p for p in parts if p]


def parse_column(raw: str) -> dict | None:
    text = " ".join(raw.split())
    if not text:
        return None
    upper = text.upper()
    if upper.startswith("CONSTRAINT ") or upper.startswith("PRIMARY KEY") or upper.startswith("UNIQUE ") or upper.startswith("FOREIGN KEY") or upper.startswith("CHECK "):
        return None
    m = re.match(r'^("?[A-Za-z_][\w$]*"?)\s+(.*)$', text)
    if not m:
        return None
    name = unquote_ident(m.group(1))
    rest = m.group(2)
    nullable = "NOT NULL" not in rest.upper()
    default = ""
    dm = re.search(r"\bDEFAULT\b\s+(.*)$", rest, flags=re.I)
    if dm:
        default = dm.group(1).strip()
        default = re.split(r"\s+(NOT\s+NULL|NULL|PRIMARY|UNIQUE|REFERENCES|CONSTRAINT|CHECK)\b", default, flags=re.I)[0].strip().rstrip(",")
        rest_type = rest[: dm.start()].strip()
    else:
        rest_type = rest
    rest_type = re.split(r"\s+(NOT\s+NULL|NULL|PRIMARY|UNIQUE|REFERENCES|CONSTRAINT|CHECK)\b", rest_type, flags=re.I)[0].strip()
    col_type = rest_type
    ref = None
    rm = re.search(r"REFERENCES\s+((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\s*\(\s*\"?([\w]+)\"?\s*\)", text, flags=re.I)
    if rm:
        ref = (unquote_ident(rm.group(1)), unquote_ident(rm.group(2)))
    pk = "PRIMARY KEY" in text.upper()
    return {
        "name": name,
        "type": col_type,
        "nullable": nullable and not pk,
        "default": default,
        "ref": ref,
        "pk": pk,
        "comment": "",
    }


def parse_create_tables(sql: str) -> dict[str, dict]:
    clean = strip_sql_comments(sql)
    tables: dict[str, dict] = {}
    for m in re.finditer(
        r"CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\s*\(",
        clean,
        flags=re.I,
    ):
        name = unquote_ident(m.group(1))
        start = m.end()
        depth = 1
        i = start
        in_s = False
        while i < len(clean) and depth:
            ch = clean[i]
            if ch == "'" and not in_s:
                in_s = True
            elif ch == "'" and in_s:
                if i + 1 < len(clean) and clean[i + 1] == "'":
                    i += 1
                else:
                    in_s = False
            elif not in_s and ch == "(":
                depth += 1
            elif not in_s and ch == ")":
                depth -= 1
            i += 1
        body = clean[start : i - 1]
        cols = []
        fks = []
        for part in split_top(body):
            fk = re.search(
                r"FOREIGN\s+KEY\s*\(\s*\"?([\w]+)\"?\s*\)\s*REFERENCES\s+((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\s*\(\s*\"?([\w]+)\"?\s*\)",
                part,
                flags=re.I,
            )
            if fk:
                fks.append((unquote_ident(fk.group(1)), unquote_ident(fk.group(2)), unquote_ident(fk.group(3))))
                continue
            col = parse_column(part)
            if col:
                cols.append(col)
                if col["ref"]:
                    fks.append((col["name"], col["ref"][0], col["ref"][1]))
        if name not in tables:
            tables[name] = {"name": name, "comment": "", "columns": [], "fks": []}
        existing = {c["name"]: c for c in tables[name]["columns"]}
        for col in cols:
            if col["name"] in existing:
                old = existing[col["name"]]
                if col["type"]:
                    old["type"] = col["type"]
                old["nullable"] = col["nullable"]
                if col["default"]:
                    old["default"] = col["default"]
                if col["pk"]:
                    old["pk"] = True
            else:
                tables[name]["columns"].append(col)
                existing[col["name"]] = col
        tables[name]["fks"].extend(fks)
    return tables


def apply_comments(sql: str, tables: dict[str, dict]) -> None:
    for m in re.finditer(
        r"COMMENT\s+ON\s+TABLE\s+((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\s+IS\s+'((?:''|[^'])*)'",
        sql,
        flags=re.I,
    ):
        name = unquote_ident(m.group(1))
        if name in tables:
            tables[name]["comment"] = m.group(2).replace("''", "'")
    for m in re.finditer(
        r"COMMENT\s+ON\s+COLUMN\s+((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\.\"?([\w]+)\"?\s+IS\s+'((?:''|[^'])*)'",
        sql,
        flags=re.I,
    ):
        name = unquote_ident(m.group(1))
        col = unquote_ident(m.group(2))
        if name not in tables:
            continue
        text = m.group(3).replace("''", "'")
        text = re.sub(r"\{\s*[^}]*\.([A-Za-z0-9_]+)#getCode\(\)\s*\}", r"\1", text)
        for c in tables[name]["columns"]:
            if c["name"] == col:
                c["comment"] = text
                break


def apply_alter(sql: str, tables: dict[str, dict]) -> None:
    clean = strip_sql_comments(sql)
    for m in re.finditer(
        r"ALTER\s+TABLE\s+(?:IF\s+EXISTS\s+)?(?:ONLY\s+)?((?:\"?[\w]+\"?\.)?\"?[\w]+\"?)\s+ADD\s+COLUMN\s+(?:IF\s+NOT\s+EXISTS\s+)?(.+?);",
        clean,
        flags=re.I | re.S,
    ):
        name = unquote_ident(m.group(1))
        if name not in tables:
            tables[name] = {"name": name, "comment": "", "columns": [], "fks": []}
        col = parse_column(m.group(2).strip().rstrip(","))
        if not col:
            continue
        names = {c["name"] for c in tables[name]["columns"]}
        if col["name"] not in names:
            tables[name]["columns"].append(col)


def should_skip(path: Path) -> bool:
    parts = {p.lower() for p in path.parts}
    if parts & SKIP_DIR_PARTS:
        return True
    if "zxplat-projects" in parts:
        return True
    return False


def load_tables() -> dict[str, dict]:
    tables: dict[str, dict] = {}
    for path in ROOT.rglob("*.sql"):
        if "db" not in path.parts or "migration" not in path.parts:
            continue
        if should_skip(path):
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        parsed = parse_create_tables(text)
        for name, info in parsed.items():
            if name not in tables:
                tables[name] = info
            else:
                existing = {c["name"]: c for c in tables[name]["columns"]}
                for col in info["columns"]:
                    if col["name"] not in existing:
                        tables[name]["columns"].append(col)
                        existing[col["name"]] = col
                    else:
                        old = existing[col["name"]]
                        if not old["comment"] and col["comment"]:
                            old["comment"] = col["comment"]
                        if col["type"] and not old["type"]:
                            old["type"] = col["type"]
                tables[name]["fks"].extend(info["fks"])
                if info["comment"] and not tables[name]["comment"]:
                    tables[name]["comment"] = info["comment"]
        apply_alter(text, tables)
        apply_comments(text, tables)
    return tables


def md_cell(text: str) -> str:
    return (text or "").replace("|", "\\|").replace("\n", " ").strip()


def write_table_docs(tables: dict[str, dict]) -> None:
    if TABLE_DIR.exists():
        for old in TABLE_DIR.glob("*.md"):
            old.unlink()
    TABLE_DIR.mkdir(parents=True, exist_ok=True)
    grouped: dict[str, list[str]] = defaultdict(list)
    for name in sorted(tables):
        grouped[domain_of(name)].append(name)
    order = []
    seen_labels = set()
    for _, label in PREFIX_ORDER:
        if label not in seen_labels:
            seen_labels.add(label)
            order.append(label)
    labels = [lb for lb in order if lb in grouped] + [lb for lb in grouped if lb not in order]

    lines = [
        "# 05 表设计说明目录",
        "",
        "本目录是 [05-数据库设计说明](../05-数据库设计说明.md) 的逐表字段说明，由当前仓库 Flyway `CREATE TABLE` 解析生成。",
        "",
        f"> 共 **{len(tables)}** 张表。再生：`python _gen_from_code.py`",
        "> 不收录院点 `project-*` 脚本，也不收录 `health-dev` 演示种子。",
        "> **表间关联**：[00-表关联关系.md](./00-表关联关系.md)",
        "",
    ]
    for label in labels:
        lines.append(f"## {label}")
        lines.append("")
        lines.append("| 表名 | 说明 | 字段数 |")
        lines.append("|------|------|--------|")
        for name in grouped[label]:
            info = tables[name]
            comment = md_cell(info["comment"]) or "—"
            lines.append(f"| [`{name}`](./{name}.md) | {comment} | {len(info['columns'])} |")
        lines.append("")
    (TABLE_DIR / "README.md").write_text("\n".join(lines), encoding="utf-8")

    for name, info in tables.items():
        cols = info["columns"]
        body = [
            f"# {name}",
            "",
            "| 项 | 说明 |",
            "|----|------|",
            f"| 表名 | `{name}` |",
            f"| 域 | {domain_of(name)} |",
            f"| 说明 | {md_cell(info['comment']) or '—'} |",
            "| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |",
            f"| 字段数 | {len(cols)} |",
            "",
            "---",
            "",
            "## 字段一览",
            "",
            "| 字段 | 类型 | 可空 | 默认 | 说明 |",
            "|------|------|------|------|------|",
        ]
        for col in cols:
            nullable = "是" if col["nullable"] else "否"
            body.append(
                f"| `{col['name']}` | `{md_cell(col['type'])}` | {nullable} | {md_cell(col['default'])} | {md_cell(col['comment'])} |"
            )
        fks = info["fks"]
        body.extend(["", "## 备注", ""])
        if fks:
            body.append("数据库外键：")
            body.append("")
            for col, ref_table, ref_col in fks:
                body.append(f"- `{col}` → `{ref_table}.{ref_col}`")
            body.append("")
        body.append("- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。")
        body.append("- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。")
        body.append("- 本页只链到本开源文档目录。")
        body.append("")
        (TABLE_DIR / f"{name}.md").write_text("\n".join(body), encoding="utf-8")

    rel = [
        "# 表关联关系",
        "",
        "本页只记录 **DDL 中显式写出的外键**。业务上大量 `*_id` 是逻辑引用，库中没有 `FOREIGN KEY`。",
        "",
        f"显式外键 **{sum(len(t['fks']) for t in tables.values())}** 条。",
        "",
        "| 从表 | 字段 | 主表 | 主字段 |",
        "|------|------|------|--------|",
    ]
    rows = []
    for name in sorted(tables):
        seen = set()
        for col, ref_table, ref_col in tables[name]["fks"]:
            key = (name, col, ref_table, ref_col)
            if key in seen:
                continue
            seen.add(key)
            rows.append(key)
    for name, col, ref_table, ref_col in rows:
        rel.append(f"| [`{name}`](./{name}.md) | `{col}` | `{ref_table}` | `{ref_col}` |")
    if not rows:
        rel.append("| — | — | — | — |")
    rel.append("")
    known = set(tables)
    logical = []
    for name in sorted(tables):
        for col in tables[name]["columns"]:
            cname = col["name"]
            if not cname.endswith("_id") or cname in AUDIT_ID_COLS:
                continue
            stem = cname[: -3]
            if stem == "parent":
                logical.append((name, cname, name, "同表上级"))
                continue
            hits = [t for t in known if t == stem or t.endswith("_" + stem)]
            if len(hits) == 1:
                logical.append((name, cname, hits[0], "逻辑引用"))
            elif len(hits) > 1:
                same = [t for t in hits if t.split("_", 1)[0] == name.split("_", 1)[0]]
                target = same[0] if len(same) == 1 else hits[0]
                logical.append((name, cname, target, "逻辑引用（同名后缀多表时取一条）"))
    rel.extend([
        "## 逻辑引用（无数据库外键）",
        "",
        "按字段名 `*_id` 与已收录表名后缀对齐。审计列、`tenant_id`、`org_id` 不列入。多表同后缀时只保留一条候选，实施时以领域模型为准。",
        "",
        "| 从表 | 字段 | 可能的主表 | 性质 |",
        "|------|------|------------|------|",
    ])
    for name, cname, target, kind in logical:
        rel.append(f"| `{name}` | `{cname}` | `{target}` | {kind} |")
    rel.append("")
    (TABLE_DIR / "00-表关联关系.md").write_text("\n".join(rel), encoding="utf-8")


def camel_tokens(name: str) -> list[str]:
    name = name.replace("AppService", "")
    parts = re.findall(r"[A-Z]+(?=[A-Z][a-z])|[A-Z]?[a-z]+|[A-Z]+|\d+", name)
    return [p.lower() for p in parts if p]


def translate_token(token: str, unknown: set[str]) -> str:
    key = token.lower()
    if key in SEG:
        return SEG[key]
    if key in DROP_SEGMENTS or key in {"app", "zxplat", "com"}:
        return ""
    unknown.add(key)
    return token


def feature_title(class_name: str, rel_parts: list[str], unknown: set[str]) -> str:
    del rel_parts
    if class_name in CLASS_TITLE:
        return CLASS_TITLE[class_name]
    unknown.add(class_name)
    return class_name


def scan_methods(java: str, class_name: str) -> list[tuple[str, str]]:
    m = re.search(rf"\b(?:class|interface)\s+{re.escape(class_name)}\b", java)
    if not m:
        return []
    brace = java.find("{", m.end())
    if brace < 0:
        return []
    i = brace + 1
    depth = 1
    methods: list[tuple[str, str]] = []
    n = len(java)
    while i < n and depth:
        ch = java[i]
        if ch == "/" and i + 1 < n and java[i + 1] == "/":
            i = java.find("\n", i)
            if i < 0:
                break
            continue
        if ch == "/" and i + 1 < n and java[i + 1] == "*":
            end = java.find("*/", i + 2)
            i = n if end < 0 else end + 2
            continue
        if ch == '"':
            i += 1
            while i < n:
                if java[i] == "\\":
                    i += 2
                    continue
                if java[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if ch == "'":
            i += 2
            continue
        if depth == 1 and java.startswith("public", i) and (i == 0 or not (java[i - 1].isalnum() or java[i - 1] == "_")):
            j = i
            while j < n and depth >= 1:
                if java[j] == "{":
                    break
                if java[j] == ";" and depth == 1:
                    break
                j += 1
            sig = java[i:j]
            if "(" in sig and " class " not in sig and " interface " not in sig and " enum " not in sig:
                name_m = re.search(r"\b([A-Za-z_][\w]*)\s*\(", sig)
                if name_m and name_m.group(1) not in {class_name, "if", "for", "while", "switch", "catch"}:
                    doc = ""
                    prev = java.rfind("*/", 0, i)
                    if prev != -1 and "/**" in java[max(0, prev - 800): prev + 2]:
                        start = java.rfind("/**", 0, prev)
                        between = java[prev + 2: i]
                        if start != -1 and between.strip() == "":
                            raw = java[start + 3: prev]
                            raw = re.sub(r"^\s*\*\s?", "", raw, flags=re.M)
                            raw = re.sub(r"\{@\w+\s+([^}]*)\}", r"\1", raw)
                            raw = re.sub(r"<[^>]+>", "", raw)
                            raw = " ".join(raw.split())
                            doc = raw.split("。")[0].split(".")[0]
                            if len(doc) > 80:
                                doc = doc[:80] + "…"
                    methods.append((name_m.group(1), doc))
            if j < n and java[j] == "{":
                depth += 1
                i = j + 1
                continue
            i = j + 1
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
        i += 1
    seen = set()
    unique = []
    for name, doc in methods:
        if name in seen:
            continue
        seen.add(name)
        unique.append((name, doc))
    return unique


def locate_features() -> list[dict]:
    features = []
    for path in ROOT.rglob("*AppService.java"):
        if "target" in path.parts or "src/test" in path.as_posix() or "/test/" in path.as_posix().replace("\\", "/"):
            continue
        if should_skip(path):
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        cm = re.search(r"\b(?:public\s+)?(?:abstract\s+)?(?:class|interface)\s+([A-Za-z0-9_]+AppService)\b", text)
        if not cm:
            continue
        class_name = cm.group(1)
        pkg_m = re.search(r"^package\s+([\w.]+);", text, flags=re.M)
        package = pkg_m.group(1) if pkg_m else ""
        rel = path.relative_to(ROOT).as_posix()
        if rel.startswith("zxplat-framework/"):
            kind = "平台"
            module = "zxplat-framework"
            group = "平台"
            rel_parts = []
        elif rel.startswith("zxplat-application/"):
            kind = "核心"
            module = "zxplat-application"
            group_key = package.split(".")[3] if package.startswith("com.zxplat.application.") and len(package.split(".")) > 3 else "shared"
            group = APP_GROUP.get(group_key, group_key)
            after = package.split(".application.", 1)[-1]
            rel_parts = [p for p in after.split(".") if p != "service"]
        elif rel.startswith("zxplat-starter/"):
            kind = "运行时"
            module = "zxplat-starter"
            group = "运行时"
            rel_parts = []
        elif rel.startswith("zxplat-plugin/"):
            kind = "可选插件"
            mod = ""
            for part in path.parts:
                if part.startswith("zxplat-module-"):
                    mod = part[len("zxplat-module-"):]
                    break
            module = f"zxplat-module-{mod}" if mod else "zxplat-plugin"
            group = PLUGIN_GROUP.get(mod, mod or "插件")
            if ".application." in package:
                after = package.split(".application.", 1)[-1]
            else:
                after = package
            rel_parts = [p for p in after.split(".") if p not in {"service", "com", "zxplat", "plugin"}]
        else:
            kind = "其它"
            module = rel.split("/")[0]
            group = "其它"
            rel_parts = []
        features.append({
            "class_name": class_name,
            "package": package,
            "path": rel,
            "kind": kind,
            "module": module,
            "group": group,
            "rel_parts": rel_parts,
            "methods": scan_methods(text, class_name),
        })
    kind_order = {"平台": 0, "运行时": 1, "核心": 2, "可选插件": 3, "其它": 4}
    group_order = [
        "平台", "运行时", "门诊", "住院", "医技", "财务", "库存", "基础数据", "临床共用",
        "报表", "打印", "病案", "体检", "影像", "检验", "医保编排", "共用编排",
        "电子病历", "预约", "校医院", "小程序", "吉林医保", "吉林工伤", "电子处方",
        "财政电子票据", "银联 BPC", "码上放心", "其它",
    ]
    group_index = {name: i for i, name in enumerate(group_order)}
    features.sort(key=lambda f: (
        kind_order.get(f["kind"], 9),
        group_index.get(f["group"], 99),
        f["package"],
        f["class_name"],
    ))
    return features


def safe_filename(title: str) -> str:
    title = re.sub(r'[\\/:*?"<>|]', "", title).strip()
    return title or "未命名"


def write_features(features: list[dict], unknown: set[str]) -> None:
    if FEATURE_DIR.exists():
        for old in FEATURE_DIR.glob("*.md"):
            old.unlink()
    FEATURE_DIR.mkdir(parents=True, exist_ok=True)
    used_names: dict[str, int] = {}
    grouped: dict[str, list[dict]] = defaultdict(list)
    for idx, feat in enumerate(features, start=1):
        feat["no"] = f"02.{idx:03d}"
        title = feature_title(feat["class_name"], feat["rel_parts"], unknown)
        feat["title"] = title
        base = safe_filename(title)
        n = used_names.get(base, 0) + 1
        used_names[base] = n
        feat["file"] = f"{feat['no']}.{base}.md" if n == 1 else f"{feat['no']}.{base}-{feat['class_name']}.md"
        grouped[feat["group"]].append(feat)

    readme = [
        "# 02 功能详解目录",
        "",
        "每一页对应一个 `*AppService`。能力范围以该类的公开方法为准，由源码解析生成。",
        "",
        f"> 共 **{len(features)}** 个应用服务。再生：`python _gen_from_code.py`",
        "> 院点工程里的应用服务不收录。",
        "",
        "返回 [功能清单](../02-功能清单.md)。",
        "",
    ]
    for group, items in grouped.items():
        anchor = re.sub(r"\s+", "", group)
        readme.append(f"## {group}")
        readme.append("")
        readme.append("| 编号 | 功能 | 应用服务 | 交付 |")
        readme.append("|------|------|----------|------|")
        for feat in items:
            readme.append(
                f"| {feat['no']} | [{feat['title']}](./{feat['file']}) | `{feat['class_name']}` | {feat['kind']} |"
            )
        readme.append("")
    (FEATURE_DIR / "README.md").write_text("\n".join(readme), encoding="utf-8")

    for feat in features:
        methods = feat["methods"]
        lines = [
            f"# {feat['no']} {feat['title']}",
            "",
            "| 项 | 说明 |",
            "|----|------|",
            f"| 编号 | `{feat['no']}` |",
            f"| 功能 | {feat['title']} |",
            f"| 应用服务 | `{feat['class_name']}` |",
            f"| 包 | `{feat['package']}` |",
            f"| 源码位置 | `{feat['path']}` |",
            f"| 交付形态 | {feat['kind']}（`{feat['module']}`） |",
            "| 状态 | 已有代码 |",
            "| 上级 | [02-功能清单](../02-功能清单.md) · [功能详解目录](./README.md) |",
            "",
            "---",
            "",
            "## 1. 功能概述",
            "",
            f"**{feat['title']}** 由应用服务 `{feat['class_name']}` 编排。",
            "框架按应用服务的公开方法注册 HTTP 接口；本页列出这些入口，不展开请求字段。",
            "",
            "## 2. 公开方法",
            "",
        ]
        if not methods:
            lines.append("源码中未解析到公开方法。")
        else:
            lines.append("| 方法 | 说明 |")
            lines.append("|------|------|")
            for name, doc in methods:
                lines.append(f"| `{name}` | {md_cell(doc) or '—'} |")
        lines.extend([
            "",
            "## 3. 说明",
            "",
            "- 方法说明取自源码 JavaDoc 首句；没有 JavaDoc 的方法只保留方法名。",
            "- 未启用对应插件时，插件页中的能力不会进入运行进程。",
            "- 本页不链到本目录以外的文档。",
            "",
        ])
        (FEATURE_DIR / feat["file"]).write_text("\n".join(lines), encoding="utf-8")


def main() -> None:
    from feature_titles import CLASS_TITLE as titled
    CLASS_TITLE.clear()
    CLASS_TITLE.update(titled)
    tables = load_tables()
    write_table_docs(tables)
    unknown: set[str] = set()
    features = locate_features()
    write_features(features, unknown)
    print(f"tables={len(tables)} features={len(features)} unknown_tokens={len(unknown)}")
    if unknown:
        print("UNKNOWN " + ", ".join(sorted(unknown)[:80]))


if __name__ == "__main__":
    main()
