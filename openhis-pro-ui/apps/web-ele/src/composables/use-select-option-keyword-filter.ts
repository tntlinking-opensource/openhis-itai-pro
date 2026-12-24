import type { Ref } from 'vue';

import { computed, ref, unref, type MaybeRef } from 'vue';

import {
  matchSelectOptionKeyword,
  type SelectOptionKeywordFields,
} from '#/utils/select-option-keyword';

/**
 * Element Plus filterable Select：按名称/编号/拼音/五笔过滤选项。
 * 用于供应商等主数据下拉（默认 filterable 只匹配 label）。
 *
 * @param allOptions 全量选项（ref/computed/纯数组）
 */
export function useSelectOptionKeywordFilter<T extends SelectOptionKeywordFields>(
  allOptions: MaybeRef<T[] | undefined | null>,
) {
  const keyword = ref('');

  const displayedOptions = computed(() => {
    const list = (unref(allOptions) ?? []) as T[];
    const kw = keyword.value;
    // 空关键字展示全量，避免误收窄
    if (!String(kw ?? '').trim()) {
      return list;
    }
    return list.filter((item) => matchSelectOptionKeyword(item, kw));
  });

  /** ElSelect filter-method：写入关键字以驱动 displayedOptions */
  function filterMethod(query: string) {
    keyword.value = query ?? '';
  }

  /** 下拉收起时清空关键字，避免再次打开仍被上次输入收窄 */
  function onVisibleChange(open: boolean) {
    if (!open) {
      keyword.value = '';
    }
  }

  return {
    displayedOptions,
    filterMethod,
    keyword: keyword as Ref<string>,
    onVisibleChange,
  };
}
