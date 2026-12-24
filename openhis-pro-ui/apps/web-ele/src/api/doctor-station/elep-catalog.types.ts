export interface ElepCatalogItemDto {
  hilistCode?: string;
  hilistName?: string;
  spec?: string;
  dosform?: string;
  aprvno?: string;
  prodentpName?: string;
  pinyin?: string;
  valiFlag?: string;
  sourceInfno?: string;
}

export interface ElepCatalogPageResultDto {
  total?: number;
  page?: number;
  pageSize?: number;
  items?: ElepCatalogItemDto[];
}

export interface ElepCatalogSearchRequest {
  contractBusNo?: string;
  contractId?: string;
  /** 药名/拼音；可与文号/编码组合 */
  keyword?: string;
  /** 批准文号模糊 */
  aprvno?: string;
  /** 规格模糊 */
  spec?: string;
  /** 生产厂家模糊（AND） */
  prodentpName?: string;
  /** 医保目录编码精确 */
  hilistCode?: string;
  page?: number;
  pageSize?: number;
}

export type ElepCatalogPickerKind = 'diagnosis' | 'drug';
