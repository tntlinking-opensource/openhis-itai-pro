/**
 * 本地库追加 L4 demo 菜单：划价弹窗、取药科室配置
 */
import pg from 'pg';

const { Client } = pg;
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

const maxSort = await c.query(
  `select coalesce(max(sort_order),0) as m from zxplat_menus where parent_id=$1 and is_deleted=false`,
  [parentId],
);
let sort = Number(maxSort.rows[0].m) || 0;

const leaves = [
  {
    code: 'UiSpecL4NursePricingDialog',
    display_name: 'L4 护士站划价弹窗',
    path: '/demo/ui-spec/l4-nurse-pricing-dialog',
    component: '/demo/ui-spec/l4-nurse-pricing-dialog/index',
    permission_name: 'Navigation.UiSpecL4NursePricingDialog',
  },
  {
    code: 'UiSpecL4DispenseDeptConfig',
    display_name: 'L4 取药科室配置',
    path: '/demo/ui-spec/l4-dispense-dept-config',
    component: '/demo/ui-spec/l4-dispense-dept-config/index',
    permission_name: 'Navigation.UiSpecL4DispenseDeptConfig',
  },
];

for (const leaf of leaves) {
  const exists = await c.query(
    `select id from zxplat_menus where is_deleted=false and code=$1 limit 1`,
    [leaf.code],
  );
  let menuId;
  if (exists.rows[0]) {
    menuId = exists.rows[0].id;
    await c.query(
      `update zxplat_menus set display_name=$2, path=$3, component=$4, parent_id=$5, menu_type='menu', permission_name=$6, is_deleted=false where id=$1`,
      [menuId, leaf.display_name, leaf.path, leaf.component, parentId, leaf.permission_name],
    );
    console.log('updated', leaf.code, menuId);
  } else {
    sort += 1;
    const ins = await c.query(
      `insert into zxplat_menus (
         code, display_name, path, component, parent_id, menu_type, sort_order,
         permission_name, is_deleted, creation_time
       ) values ($1,$2,$3,$4,$5,'menu',$6,$7,false,now())
       returning id`,
      [
        leaf.code,
        leaf.display_name,
        leaf.path,
        leaf.component,
        parentId,
        sort,
        leaf.permission_name,
      ],
    );
    menuId = ins.rows[0].id;
    console.log('inserted', leaf.code, menuId);
  }

  // grant ROLE_ADMIN provider_key=1 if permission table pattern matches prior seed
  const grantExists = await c.query(
    `select 1 from zxplat_permissions
      where provider_name='R' and provider_key='1' and name=$1 and is_deleted=false
      limit 1`,
    [leaf.permission_name],
  );
  if (!grantExists.rows[0]) {
    await c.query(
      `insert into zxplat_permissions (provider_name, provider_key, name, is_deleted, creation_time)
       values ('R','1',$1,false,now())`,
      [leaf.permission_name],
    );
    console.log('granted', leaf.permission_name);
  } else {
    console.log('grant exists', leaf.permission_name);
  }
}

await c.end();
console.log('done');
