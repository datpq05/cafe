import { useState } from 'react';
import {
  Avatar, Badge, Button, Card, Checkbox, ConfirmDialog, Drawer, EmptyState, ErrorState,
  Input, Modal, MoneyInput, Pagination, PinDialog, Select, Skeleton, Switch, Table, Tabs, Toast,
} from '../components/ui';

const drinks = ['Cà phê sữa', 'Trà đào'];

export function DevUiPage() {
  return import.meta.env.DEV ? <Gallery /> : null;
}

function Gallery() {
  const [amount, setAmount] = useState(25000);
  const [available, setAvailable] = useState(true);
  const [tab, setTab] = useState('hot');
  const [page, setPage] = useState(0);
  const [dialog, setDialog] = useState<'modal' | 'drawer' | 'confirm' | 'pin' | null>(null);
  const [showToast, setShowToast] = useState(true);
  const close = () => setDialog(null);

  return (
    <main className="mx-auto grid max-w-3xl gap-6 p-6">
      <h1>Thư viện giao diện Artisan Cafe</h1>
      <Card title="Thông tin món" action={<Badge variant="success">Đang bán</Badge>}>
        <div className="grid gap-3">
          <Avatar name="Nhân viên mẫu" />
          <Input label="Tên món" defaultValue={drinks[0]} />
          <Select label="Danh mục" options={[{ value: 'coffee', label: 'Cà phê' }, { value: 'tea', label: 'Trà' }]} />
          <MoneyInput label="Đơn giá" value={amount} onChange={setAmount} />
          <Checkbox label="Món nổi bật" />
          <Switch label="Cho phép đặt món" checked={available} onChange={setAvailable} />
        </div>
      </Card>
      <Tabs activeId={tab} onChange={setTab} items={[
        { id: 'hot', label: 'Nóng', content: 'Phục vụ nóng' },
        { id: 'cold', label: 'Lạnh', content: 'Phục vụ với đá' },
      ]} />
      <Table caption="Thực đơn mẫu" rows={drinks.slice(page, page + 1)} rowKey={(name) => name}
        columns={[{ key: 'name', header: 'Tên món', render: (name) => name }]} />
      <Pagination page={page} size={1} total={drinks.length} onPageChange={setPage} />
      <Skeleton title="Đang tải thực đơn" />
      <EmptyState description="Danh mục này chưa có món." />
      <ErrorState description="Không tải được thực đơn mẫu." />
      <div className="flex flex-wrap gap-2">
        <Button onClick={() => setDialog('modal')}>Mở hộp thoại</Button>
        <Button onClick={() => setDialog('drawer')}>Mở ngăn kéo</Button>
        <Button onClick={() => setDialog('confirm')}>Mở xác nhận</Button>
        <Button onClick={() => setDialog('pin')}>Nhập PIN</Button>
        <Button onClick={() => setShowToast(true)}>Hiện thông báo</Button>
      </div>
      {showToast && <Toast message="Đã cập nhật món mẫu" onClose={() => setShowToast(false)} />}
      <Modal open={dialog === 'modal'} title="Chi tiết món" onClose={close}>{drinks[0]}</Modal>
      <Drawer open={dialog === 'drawer'} title="Đơn hiện tại" onClose={close}>{drinks[1]}</Drawer>
      <ConfirmDialog open={dialog === 'confirm'} title="Hủy món?" description="Xác nhận hủy món mẫu."
        onCancel={close} onConfirm={close} />
      <PinDialog open={dialog === 'pin'} onCancel={close} onSubmit={close} />
    </main>
  );
}
