# L2 通用列表壳（demo）

**产品规范已定**：见 `docs/product/ui-spec/style-baseline/08-数据列表.md` **§12**。  
本目录为权威实现样板；**不用 TableLayout**。药品目录等 L2 典型页复用本目录。

| 文件 | 作用 |
|------|------|
| `l2-list-shell.vue` | 查询 / 工具条 / 表体撑满 / 底部分页 |
| `l2-query-bar.vue` | 字段区 + **右侧固定**搜索/重置 |
| `l2-query-field.vue` | label + **等宽固定**控件槽 |
| `l2-list.css` | 断点控件宽、线框 `#b0b5bf`、表头/选中/分页皮 |

分页：左「共 N 条」；右「共 N 页」+ 条数 + 翻页 + 前往。  
查询控件宽：≥1680 → 220px；&lt;1680 → 168px；更窄 → 148px。
