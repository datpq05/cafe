import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/msw';
import { ImageUpload } from '../../components/ui/ImageUpload';
import { imageUrl } from '../../utils/image';
import { AdminCategoriesPage } from './AdminCatalogPages';

function show(page: React.ReactNode) {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><MemoryRouter>{page}</MemoryRouter></QueryClientProvider>);
}

it('chỉ thêm biến đổi cho Cloudinary', () => {
  expect(imageUrl('https://res.cloudinary.com/demo/image/upload/v1/a.jpg', { w: 320, h: 240 })).toBe('https://res.cloudinary.com/demo/image/upload/f_auto,q_auto,c_fill,w_320,h_240/v1/a.jpg');
  expect(imageUrl('/api/media/a.jpg', { w: 1, h: 2 })).toBe('/api/media/a.jpg');
  expect(imageUrl('https://res.cloudinary.com.example/image/upload/a', { w: 1, h: 2 })).toBe('https://res.cloudinary.com.example/image/upload/a');
  expect(imageUrl(null, { w: 1, h: 2 })).toBeNull();
});

it('kiểm tra loại và dung lượng trước khi tải, sau đó trả URL', async () => {
  const upload = vi.fn();
  const changed = vi.fn();
  server.use(http.post('*/api/admin/media', ({ request }) => {
    upload(new URL(request.url).searchParams.get('kind'));
    return HttpResponse.json({ url: '/api/media/new.png' }, { status: 201 });
  }));
  show(<ImageUpload label="Ảnh món" kind="PRODUCT" value={null} onChange={changed} />);
  const input = screen.getByLabelText(/Ảnh món/);
  fireEvent.change(input, { target: { files: [new File(['x'], 'bad.exe', { type: 'application/octet-stream' })] } });
  expect(screen.getByRole('alert').textContent).toContain('Chỉ chấp nhận');
  fireEvent.change(input, { target: { files: [new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'big.png', { type: 'image/png' })] } });
  expect(screen.getByRole('alert').textContent).toContain('5 MB');
  expect(upload).not.toHaveBeenCalled();
  fireEvent.change(input, { target: { files: [new File(['png'], 'ok.png', { type: 'image/png' })] } });
  await waitFor(() => expect(changed).toHaveBeenCalledWith('/api/media/new.png'));
  expect(upload).toHaveBeenCalledWith('PRODUCT');
});

it('sửa danh mục giữ thứ tự và trạng thái từ máy chủ', async () => {
  const save = vi.fn();
  server.use(
    http.get('*/api/admin/categories', () => HttpResponse.json([{ id: 3, name: 'Trà', description: 'Mô tả', imageUrl: null, active: false, displayOrder: 17 }])),
    http.put('*/api/admin/categories/3', async ({ request }) => { save(await request.json()); return HttpResponse.json({}); }),
  );
  show(<AdminCategoriesPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Sửa Trà' }));
  await user.clear(screen.getByLabelText('Tên danh mục'));
  await user.type(screen.getByLabelText('Tên danh mục'), 'Trà mới');
  await user.click(screen.getByRole('button', { name: 'Lưu' }));
  await waitFor(() => expect(save).toHaveBeenCalledWith({ name: 'Trà mới', description: 'Mô tả', imageUrl: null, active: false, displayOrder: 17 }));
});

it('không cho lưu danh mục khi máy chủ thiếu trạng thái hoặc thứ tự', async () => {
  server.use(http.get('*/api/admin/categories', () => HttpResponse.json([{ id: 3, name: 'Trà' }])));
  show(<AdminCategoriesPage />);
  await userEvent.click(await screen.findByRole('button', { name: 'Sửa Trà' }));
  expect((screen.getByRole('button', { name: 'Lưu' }) as HTMLButtonElement).disabled).toBe(true);
  expect(screen.getByText(/Chưa thể lưu/)).toBeTruthy();
});
