/**
 * Standard API error payload returned by backend (`ApiError.java`).
 */
export interface ApiError {
  code: string;
  message: string;
  fields: Record<string, string>;
}

/**
 * Standard paginated list payload matching `PageResponse.java` (`items`, `page`, `size`, `total`).
 */
export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

/**
 * Calculates total page count from `total` items and `size` per page.
 */
export function calculateTotalPages(total: number, size: number): number {
  if (!Number.isFinite(total) || !Number.isFinite(size) || total <= 0 || size <= 0) {
    return 0;
  }
  return Math.ceil(total / size);
}
