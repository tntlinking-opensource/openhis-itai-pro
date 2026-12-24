/**
 * 全量刷新「UI 样式典型」叶子菜单 + 权限定义 + ROLE_ADMIN 授权。
 * 用法：node apps/web-ele/src/views/demo/ui-spec/_seed_ui_spec_menus.mjs
 */
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';

const require = createRequire(pathToFileURL('d:/workspace/ZXPlat/package.json').href);
const { Client } = require('pg');

const c = new Client({
  host: 'localhost',
  port: 5432,
  user: 'postgres',
  password: 'root',
  database: 'zxplat',
});

await c.connect();

const parent = await c.query(
  `select id from zxplat_menus where is_deleted=false and code='ui_spec_demo' limit 1`,
);
if (!parent.rows[0]) {
  console.error('ui_spec_demo directory missing');
  process.exit(1);
}
const parentId = parent.rows[0].id;

/** 固定 demo id 段，避免雪花冲突；sort 按规范对照序 */
const leaves = [
  {
    id: '990010000000000021',
    code: 'UiSpecL2OutpatientRegister',
    display_name: 'L2 门诊挂号',
    path: '/demo/ui-spec/l2-outpatient-register',
    component: '/demo/ui-spec/l2-outpatient-register/index',
    permission_name: 'Navigation.UiSpecL2OutpatientRegister',
    perm_id: '990020000000000021',
    grant_id: '990030000000000021',
  },
  {
    id: '990010000000000022',
    code: 'UiSpecL2InpatientRegister',
    display_name: 'L2 住院登记',
    path: '/demo/ui-spec/l2-inpatient-register',
    component: '/demo/ui-spec/l2-inpatient-register/index',
    permission_name: 'Navigation.UiSpecL2InpatientRegister',
    perm_id: '990020000000000022',
    grant_id: '990030000000000022',
  },
  {
    id: '990010000000000011',
    code: 'UiSpecL2Frequency',
    display_name: 'L2 频次',
    path: '/demo/ui-spec/l2-frequency',
    component: '/demo/ui-spec/l2-frequency/index',
    permission_name: 'Navigation.UiSpecL2Frequency',
    perm_id: '990020000000000011',
    grant_id: '990030000000000001',
  },
  {
    id: '990010000000000012',
    code: 'UiSpecL2Supplier',
    display_name: 'L2 供应商',
    path: '/demo/ui-spec/l2-supplier',
    component: '/demo/ui-spec/l2-supplier/index',
    permission_name: 'Navigation.UiSpecL2Supplier',
    perm_id: '990020000000000012',
    grant_id: '990030000000000002',
  },
  {
    id: '990010000000000013',
    code: 'UiSpecL2DiagnosisCatalog',
    display_name: 'L2 诊断目录',
    path: '/demo/ui-spec/l2-diagnosis-catalog',
    component: '/demo/ui-spec/l2-diagnosis-catalog/index',
    permission_name: 'Navigation.UiSpecL2DiagnosisCatalog',
    perm_id: '990020000000000013',
    grant_id: '990030000000000003',
  },
  {
    id: '990010000000000014',
    code: 'UiSpecL2MedicationCatalog',
    display_name: 'L2 药品目录',
    path: '/demo/ui-spec/l2-medication-catalog',
    component: '/demo/ui-spec/l2-medication-catalog/index',
    permission_name: 'Navigation.UiSpecL2MedicationCatalog',
    perm_id: '990020000000000014',
    grant_id: '990030000000000004',
  },
  {
    id: '990010000000000015',
    code: 'UiSpecL3WarehouseDocDetail',
    display_name: 'L3 药库单据详情',
    path: '/demo/ui-spec/l3-warehouse-document-detail',
    component: '/demo/ui-spec/l3-warehouse-document-detail/index',
    permission_name: 'Navigation.UiSpecL3WarehouseDocDetail',
    perm_id: '990020000000000015',
    grant_id: '990030000000000005',
  },
  {
    id: '990010000000000016',
    code: 'UiSpecL3NurseWorkload',
    display_name: 'L3 护士工作量',
    path: '/demo/ui-spec/l3-nurse-workload',
    component: '/demo/ui-spec/l3-nurse-workload/index',
    permission_name: 'Navigation.UiSpecL3NurseWorkload',
    perm_id: '990020000000000016',
    grant_id: '990030000000000006',
  },
  {
    id: '990010000000000017',
    code: 'UiSpecL4PurchaseOrder',
    display_name: 'L4 药库订货单',
    path: '/demo/ui-spec/l4-purchase-order',
    component: '/demo/ui-spec/l4-purchase-order/index',
    permission_name: 'Navigation.UiSpecL4PurchaseOrder',
    perm_id: '990020000000000017',
    grant_id: '990030000000000007',
  },
  {
    id: '990010000000000019',
    code: 'UiSpecL4NursePricingDialog',
    display_name: 'L4 护士站划价弹窗',
    path: '/demo/ui-spec/l4-nurse-pricing-dialog',
    component: '/demo/ui-spec/l4-nurse-pricing-dialog/index',
    permission_name: 'Navigation.UiSpecL4NursePricingDialog',
    perm_id: '990020000000000019',
    grant_id: '990030000000000019',
  },
  {
    id: '990010000000000020',
    code: 'UiSpecL4DispenseDeptConfig',
    display_name: 'L4 取药科室配置',
    path: '/demo/ui-spec/l4-dispense-dept-config',
    component: '/demo/ui-spec/l4-dispense-dept-config/index',
    permission_name: 'Navigation.UiSpecL4DispenseDeptConfig',
    perm_id: '990020000000000020',
    grant_id: '990030000000000020',
  },
  {
    id: '990010000000000018',
    code: 'UiSpecL1RegistrationDetail',
    display_name: 'L1 挂号明细',
    path: '/demo/ui-spec/l1-registration-detail',
    component: '/demo/ui-spec/l1-registration-detail/index',
    permission_name: 'Navigation.UiSpecL1RegistrationDetail',
    perm_id: '990020000000000018',
    grant_id: '990030000000000008',
  },
];

const knownCodes = leaves.map((l) => l.code);

for (let i = 0; i < leaves.length; i += 1) {
  const leaf = leaves[i];
  const sort = i + 1;

  const byCode = await c.query(
    `select id from zxplat_menus where is_deleted=false and code=$1 limit 1`,
    [leaf.code],
  );
  if (byCode.rows[0]) {
    await c.query(
      `update zxplat_menus
          set name=$2, display_name=$3, path=$4, component=$5, parent_id=$6,
              menu_type='menu', sort_order=$7, permission_name=$8,
              is_enabled=true, is_hidden=false, is_deleted=false, updated_at=now()
        where id=$1`,
      [
        byCode.rows[0].id,
        leaf.code,
        leaf.display_name,
        leaf.path,
        leaf.component,
        parentId,
        sort,
        leaf.permission_name,
      ],
    );
    console.log('updated menu', leaf.code, 'sort', sort);
  } else {
    await c.query(
      `insert into zxplat_menus (
         id, code, name, display_name, path, component, parent_id, menu_type,
         sort_order, permission_name, is_enabled, is_hidden, is_external,
         is_deleted, created_at, updated_at, created_by, updated_by
       ) values (
         $1,$2,$3,$4,$5,$6,$7,'menu',$8,$9,true,false,false,false,now(),now(),'1','1'
       )`,
      [
        leaf.id,
        leaf.code,
        leaf.code,
        leaf.display_name,
        leaf.path,
        leaf.component,
        parentId,
        sort,
        leaf.permission_name,
      ],
    );
    console.log('inserted menu', leaf.code, 'sort', sort);
  }

  const permExists = await c.query(
    `select id from zxplat_permissions where is_deleted=false and name=$1 limit 1`,
    [leaf.permission_name],
  );
  if (!permExists.rows[0]) {
    await c.query(
      `insert into zxplat_permissions (
         id, name, display_name, parent_name, description,
         is_deleted, created_at, updated_at, created_by, updated_by
       ) values ($1,$2,$3,'Navigation',$4,false,now(),now(),'1','1')`,
      [leaf.perm_id, leaf.permission_name, leaf.display_name, leaf.display_name],
    );
    console.log('inserted perm', leaf.permission_name);
  }

  const grantExists = await c.query(
    `select id from zxplat_permission_grants
      where is_deleted=false and provider_name='R' and provider_key='1'
        and permission_name=$1
      limit 1`,
    [leaf.permission_name],
  );
  if (!grantExists.rows[0]) {
    await c.query(
      `insert into zxplat_permission_grants (
         id, permission_name, provider_name, provider_key,
         is_deleted, created_at, updated_at, created_by, updated_by
       ) values ($1,$2,'R','1',false,now(),now(),'1','1')`,
      [leaf.grant_id, leaf.permission_name],
    );
    console.log('granted', leaf.permission_name);
  }
}

const stale = await c.query(
  `select id, code from zxplat_menus
    where parent_id=$1 and is_deleted=false and menu_type='menu'
      and code <> all($2::text[])`,
  [parentId, knownCodes],
);
for (const row of stale.rows) {
  await c.query(
    `update zxplat_menus set is_deleted=true, deleted_at=now(), deleted_by='1' where id=$1`,
    [row.id],
  );
  console.log('soft-deleted stale', row.code);
}

await c.end();
console.log('done, leaves=', leaves.length);
