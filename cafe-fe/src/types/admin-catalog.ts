export type ProductStatus = 'ACTIVE' | 'SOLD_OUT' | 'INACTIVE';
export type MediaKind = 'PRODUCT' | 'CATEGORY';
export interface MediaUploadResponse {
  url: string; filename: string; contentType: string; size: number;
  provider?: 'CLOUDINARY' | 'LOCAL'; publicId?: string | null; width?: number | null; height?: number | null;
}
export interface CategoryInput {
  name: string; description: string | null; imageUrl: string | null; active: boolean; displayOrder: number;
}
export interface OptionValue {
  id: number; groupId: number; name: string; price: number;
  isDefault: boolean; available: boolean; displayOrder: number;
}
export type OptionValueInput = Omit<OptionValue, 'id'>;
export interface OptionGroupInput {
  name: string; kind: 'SINGLE' | 'MULTI'; minSelect: number; maxSelect: number;
}
export interface RecipeItem {
  ingredientId: number; ingredientCode: string; ingredientName: string; unit: string; quantity: number;
}
export interface RecipeScale {
  ingredientId: number; ingredientCode: string; ingredientName: string; unit: string; percent: number;
}
export interface OptionRecipe {
  optionValueId: number; optionValueName: string; items: RecipeItem[]; scales: RecipeScale[];
}
export interface RecipeInput {
  items: { ingredientId: number; quantity: number }[];
  scales: { ingredientId: number; percent: number }[];
}

export interface VariantRecipe {
  variantId: number; productId: number; productName: string; variantName: string; price: number;
  dineInCost: number; takeawayCost: number;
  dineInCostPercent: number | null; takeawayCostPercent: number | null;
  dineInGrossProfit: number; takeawayGrossProfit: number;
  items: (RecipeItem & { id: number; appliesTo: 'ALL' | 'DINE_IN' | 'TAKEAWAY'; lastUnitCost: number; lineCost: number })[];
}
