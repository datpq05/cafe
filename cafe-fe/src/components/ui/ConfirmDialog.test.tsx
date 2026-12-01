import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ConfirmDialog } from './ConfirmDialog';

function ConfirmHarness({
  onConfirm,
  onCancel,
}: {
  onConfirm: () => void;
  onCancel: () => void;
}) {
  const [open, setOpen] = useState(false);

  return (
    <div>
      <button type="button" onClick={() => setOpen(true)}>
        Yêu cầu hủy đơn
      </button>
      <ConfirmDialog
        open={open}
        title="Hủy đơn A1103?"
        description="Món đã pha sẽ ghi vào hao hụt. Cần PIN quản lý."
        cancelLabel="Giữ đơn"
        confirmLabel="Hủy đơn"
        variant="danger"
        onConfirm={() => {
          onConfirm();
          setOpen(false);
        }}
        onCancel={() => {
          onCancel();
          setOpen(false);
        }}
      />
    </div>
  );
}

describe('ConfirmDialog keyboard & accessibility', () => {
  it('uses alertdialog role, supports Tab navigation, and confirms via keyboard', async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn();
    const onCancel = vi.fn();

    render(<ConfirmHarness onConfirm={onConfirm} onCancel={onCancel} />);

    const trigger = screen.getByRole('button', { name: 'Yêu cầu hủy đơn' });
    await user.click(trigger);

    const dialog = screen.getByRole('alertdialog', { name: 'Hủy đơn A1103?' });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(dialog.textContent).toContain('Món đã pha sẽ ghi vào hao hụt.');

    const closeBtn = screen.getByRole('button', { name: 'Đóng' });
    const cancelBtn = screen.getByRole('button', { name: 'Giữ đơn' });
    const confirmBtn = screen.getByRole('button', { name: 'Hủy đơn' });

    expect(document.activeElement).toBe(closeBtn);
    await user.tab();
    expect(document.activeElement).toBe(cancelBtn);
    await user.tab();
    expect(document.activeElement).toBe(confirmBtn);

    await user.keyboard('{Enter}');
    expect(onConfirm).toHaveBeenCalledTimes(1);
    expect(onCancel).not.toHaveBeenCalled();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(trigger);
  });

  it('cancels on Escape and returns focus to trigger', async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn();
    const onCancel = vi.fn();

    render(<ConfirmHarness onConfirm={onConfirm} onCancel={onCancel} />);

    const trigger = screen.getByRole('button', { name: 'Yêu cầu hủy đơn' });
    await user.click(trigger);

    await user.keyboard('{Escape}');

    expect(onCancel).toHaveBeenCalledTimes(1);
    expect(onConfirm).not.toHaveBeenCalled();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(trigger);
  });

  it('disables the Close (X) button while loading', () => {
    render(
      <ConfirmDialog
        open
        loading
        title="Đang hủy đơn"
        description="Vui lòng chờ"
        onConfirm={() => {}}
        onCancel={() => {}}
      />
    );

    const closeBtn = screen.getByRole('button', { name: 'Đóng' }) as HTMLButtonElement;
    expect(closeBtn.disabled).toBe(true);
  });
});
