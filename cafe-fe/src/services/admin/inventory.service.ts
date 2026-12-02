import { http } from '../http';
import type { Ingredient, IngredientInput, MovementHistory, PurchaseUnit, StockDocument, StockDocumentInput, Suggestion, Supplier, SupplierInput, WasteReport } from '../../types/admin-inventory';

export const inventoryService = {
  async ingredient(id: number, signal?: AbortSignal) { return (await http.get<Ingredient>(`/api/admin/ingredients/${id}`, { signal })).data; },
  async updateIngredient(id: number, data: IngredientInput) { return (await http.put<Ingredient>(`/api/admin/ingredients/${id}`, data)).data; },
  async movements(id: number, page: number, signal?: AbortSignal) { return (await http.get<MovementHistory>(`/api/admin/ingredients/${id}/movements`, { params: { page }, signal })).data; },
  async purchaseUnits(id: number, units: PurchaseUnit[]) { return (await http.put<Ingredient>(`/api/admin/ingredients/${id}/purchase-units`, { units })).data; },
  async suggestions(signal?: AbortSignal) { return (await http.get<Suggestion[]>('/api/admin/ingredients/suggestions', { signal })).data; },
  async document(id: number, signal?: AbortSignal) { return (await http.get<StockDocument>(`/api/admin/stock-documents/${id}`, { signal })).data; },
  async updateDocument(id: number, data: StockDocumentInput) { return (await http.put<StockDocument>(`/api/admin/stock-documents/${id}`, data)).data; },
  async submitDocument(id: number) { return (await http.post<StockDocument>(`/api/admin/stock-documents/${id}/submit`)).data; },
  async cancelDocument(id: number) { return (await http.post<StockDocument>(`/api/admin/stock-documents/${id}/cancel`)).data; },
  async wasteReport(month: string, signal?: AbortSignal) { return (await http.get<WasteReport[]>('/api/admin/stock/waste-report', { params: month ? { month } : undefined, signal })).data; },
  async suppliers(signal?: AbortSignal) { return (await http.get<Supplier[]>('/api/admin/suppliers', { signal })).data; },
  async updateSupplier(id: number, data: SupplierInput) { return (await http.put<Supplier>(`/api/admin/suppliers/${id}`, data)).data; },
};
