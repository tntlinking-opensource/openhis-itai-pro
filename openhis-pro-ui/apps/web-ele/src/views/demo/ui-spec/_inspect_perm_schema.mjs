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
const tables = await c.query(
  `select table_name from information_schema.tables
    where table_schema='public' and table_name like '%permission%'
    order by 1`,
);
console.log(tables.rows);
for (const t of tables.rows) {
  const cols = await c.query(
    `select column_name from information_schema.columns
      where table_name=$1 order by ordinal_position`,
    [t.table_name],
  );
  console.log(t.table_name, cols.rows.map((r) => r.column_name).join(','));
}
const sample = await c.query(
  `select * from zxplat_menus where code='UiSpecL4DispenseDeptConfig' limit 1`,
);
console.log('sample menu', sample.rows[0]);
const grants = await c.query(
  `select * from zxplat_permission_grants where permission_name like 'Navigation.UiSpec%' limit 5`,
).catch((e) => ({ rows: [{ err: e.message }] }));
console.log('grants sample', grants.rows);
await c.end();
