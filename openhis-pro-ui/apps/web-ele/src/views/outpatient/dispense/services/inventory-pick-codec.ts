/** 表格行「库房×批号」选项的 JSON 编码，避免分隔符与业务字符冲突 */

export interface InventoryPickPayload {
  pharmacyOrganizationId: string;
  /** 空字符串表示未指定批号 */
  lotNumber: string;
  /** 空字符串表示未指定货位 */
  locationStoreId?: string;
}

export function encodeInventoryPick(p: {
  locationStoreId?: null | string;
  lotNumber?: null | string;
  pharmacyOrganizationId: string;
}): string {
  const payload: InventoryPickPayload = {
    pharmacyOrganizationId: String(p.pharmacyOrganizationId),
    lotNumber: p.lotNumber?.trim() ? p.lotNumber : '',
  };
  const store = p.locationStoreId?.trim();
  if (store) {
    payload.locationStoreId = store;
  }
  return JSON.stringify(payload);
}

export function decodeInventoryPick(raw: string): {
  locationStoreId?: string;
  lotNumber?: string;
  pharmacyOrganizationId: string;
} {
  const o = JSON.parse(raw) as InventoryPickPayload;
  const pharmacyOrganizationId = String(o.pharmacyOrganizationId);
  const lot = o.lotNumber?.trim();
  const store = o.locationStoreId?.trim();
  return {
    pharmacyOrganizationId,
    lotNumber: lot || undefined,
    locationStoreId: store || undefined,
  };
}
