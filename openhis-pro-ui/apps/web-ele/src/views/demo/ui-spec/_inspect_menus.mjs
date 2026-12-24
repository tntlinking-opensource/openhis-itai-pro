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
const r = await c.query(
  `select id, code, display_name, path, sort_order, permission_name
   from zxplat_menus
   where is_deleted=false
     and (code='ui_spec_demo'
       or parent_id=(select id from zxplat_menus where code='ui_spec_demo' and is_deleted=false limit 1))
   order by sort_order`,
);
console.log(JSON.stringify(r.rows, null, 2));
const g = await c.query(
  `select permission_name from zxplat_permission_grants
    where provider_key='1' and permission_name like 'Navigation.UiSpec%' and is_deleted=false
    order by permission_name`,
);
console.log('grants', g.rows.map((x) => x.permission_name));
await c.end();
