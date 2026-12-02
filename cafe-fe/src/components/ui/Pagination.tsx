import { calculateTotalPages } from '../../types/api';
import { Button } from './Button';

export interface PaginationProps {
  /** Zero-based current page matching `PageResponse.page`. */
  page: number;
  size: number;
  total: number;
  onPageChange: (nextPage: number) => void;
  className?: string;
}

/**
 * Accessible pagination bar driven by `PageResponse` (`page`, `size`, `total`).
 */
export function Pagination({
  page,
  size,
  total,
  onPageChange,
  className = '',
}: PaginationProps) {
  const totalPages = calculateTotalPages(total, size);
  if (totalPages <= 1) return null;

  return (
    <nav
      aria-label="Phân trang"
      className={['flex items-center justify-between gap-3', className].filter(Boolean).join(' ')}
    >
      <Button
        variant="secondary"
        size="md"
        disabled={page <= 0}
        onClick={() => onPageChange(page - 1)}
      >
        Trang trước
      </Button>
      <span className="text-[13px] font-medium text-[var(--color-text-muted)] tabular-nums">
        Trang {page + 1} / {totalPages}
      </span>
      <Button
        variant="secondary"
        size="md"
        disabled={page + 1 >= totalPages}
        onClick={() => onPageChange(page + 1)}
      >
        Trang sau
      </Button>
    </nav>
  );
}
