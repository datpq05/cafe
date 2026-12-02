import { http } from '../http';
import type { CategoryInput, MediaKind, MediaUploadResponse, OptionGroupInput, OptionRecipe, OptionValue, OptionValueInput, ProductStatus, RecipeInput, VariantRecipe } from '../../types/admin-catalog';

export const catalogService = {
  async variantRecipe(id: number, signal?: AbortSignal) { return (await http.get<VariantRecipe>(`/api/admin/variants/${id}/recipe`, { signal })).data; },
  async duplicate(id: number) { return (await http.post(`/api/admin/products/${id}/duplicate`)).data; },
  async status(id: number, status: ProductStatus) { return (await http.patch(`/api/admin/products/${id}/status`, { status })).data; },
  async upload(file: File) {
    const form = new FormData();
    form.append('file', file);
    return (await http.post<{ url: string; filename: string; contentType: string; size: number }>('/api/admin/media', form)).data;
  },
  async uploadMedia(file: File, kind: MediaKind) {
    const form = new FormData();
    form.append('file', file);
    return (await http.post<MediaUploadResponse>('/api/admin/media', form, { params: { kind } })).data;
  },
  async updateCategory(id: number, data: CategoryInput) { return (await http.put(`/api/admin/categories/${id}`, data)).data; },
  async reorder(categoryIds: number[]) { return (await http.put('/api/admin/categories/order', { categoryIds })).data; },
  async updateGroup(id: number, data: OptionGroupInput) { return (await http.put(`/api/admin/option-groups/${id}`, data)).data; },
  async values(groupId: number, signal?: AbortSignal) { return (await http.get<OptionValue[]>('/api/admin/option-values', { params: { groupId }, signal })).data; },
  async createValue(data: OptionValueInput) { return (await http.post<OptionValue>('/api/admin/option-values', data)).data; },
  async updateValue(id: number, data: OptionValueInput) { return (await http.put<OptionValue>(`/api/admin/option-values/${id}`, data)).data; },
  async recipe(id: number, signal?: AbortSignal) { return (await http.get<OptionRecipe>(`/api/admin/option-values/${id}/recipe`, { signal })).data; },
  async saveRecipe(id: number, data: RecipeInput) { return (await http.put<OptionRecipe>(`/api/admin/option-values/${id}/recipe`, data)).data; },
};
