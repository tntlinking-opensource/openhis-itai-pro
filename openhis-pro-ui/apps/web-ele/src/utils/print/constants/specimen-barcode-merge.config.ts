/**
 * 合管组内加急项（priorityEnum=EM）是否拆出单独打采血贴。
 *
 * 主线 true：急采高于合管——加急项单独成贴（可单独点打）；同合管非急项仍一组一张、不带急。
 * 院点若需「合管优先、组内任一急则整贴印急」，可 override 为 false。
 *
 * 须以 `#/utils/print/constants/specimen-barcode-merge.config` 导入，相对路径不走院点 override。
 */
export const SPECIMEN_BARCODE_SPLIT_URGENT_FROM_MERGE = true;
