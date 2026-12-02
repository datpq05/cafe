import type { PageResponse } from './api';

export interface PurchaseUnit { id?: number; name: string; factor: number }
export interface Ingredient {
  id: number; code: string; name: string; kind: 'RAW' | 'PACKAGING' | 'SEMI_FINISHED' | 'RESALE';
  unit: 'g' | 'ml' | 'pcs'; minStock: number; wasteLimitPercent: number; active: boolean;
  onHand: number; stockValue: number; unitCost: number | null; lastUnitCost: number | null;
  nextExpiry: string | null; stockState: string; purchaseUnits: PurchaseUnit[];
}
export type IngredientInput = Pick<Ingredient, 'code' | 'name' | 'kind' | 'unit' | 'minStock' | 'wasteLimitPercent' | 'active'>;
export interface Suggestion { ingredientId: number; code: string; name: string; unit: string; onHand: number; minStock: number; usage7d: number; neededBaseQty: number; purchaseUnitId: number | null; purchaseUnitName: string | null; purchaseFactor: number | null; suggestedPurchaseQty: number | null }
export interface Movement { id: number; kind: string; quantity: number; value: number; createdAt: string; orderItemId: number | null; documentLineId: number | null; createdBy: number | null }
export interface MovementHistory { items: PageResponse<Movement>; totalQuantity: number; totalValue: number; currentOnHand: number; currentStockValue: number }
export interface StockLine { id: number; ingredientId: number; ingredientCode: string; ingredientName: string; unit: string; purchaseUnitId: number | null; purchaseUnitName: string | null; purchaseFactor: number | null; quantity: number | null; unitPrice: number | null; lineAmount: number | null; lotCode: string | null; expiresOn: string | null; systemQuantity: number | null; actualQuantity: number | null; reason: string | null }
export interface StockDocument { id: number; code: string; kind: string; status: string; supplierId: number | null; supplierName: string | null; invoiceNo: string | null; reason: string | null; attachmentUrl: string | null; dueOn: string | null; totalAmount: number; createdBy: number; approvedBy: number | null; postedAt: string | null; createdAt: string; lines: StockLine[]; actualLossPercent?: number | null; lossLimitPercent?: number | null; overLossLimit?: boolean | null }
export interface StockDocumentInput { kind: string; supplierId: number | null; invoiceNo: string | null; reason: string | null; attachmentUrl: string | null; dueOn: string | null; lines: Pick<StockLine, 'id' | 'ingredientId' | 'purchaseUnitId' | 'quantity' | 'unitPrice' | 'lotCode' | 'expiresOn' | 'actualQuantity' | 'reason'>[] }
export interface WasteReport { ingredientId: number; code: string; name: string; unit: string; wasteLimitPercent: number; wasteQty: number; wasteValue: number; countShortageQty: number; countShortageValue: number; salesUsedQty: number; lossPercent: number; overLimit: boolean }
export interface Supplier { id: number; name: string; phone: string | null; taxCode: string | null; supplies: string | null; paymentTermDays: number; active: boolean }
export type SupplierInput = Omit<Supplier, 'id'>;
