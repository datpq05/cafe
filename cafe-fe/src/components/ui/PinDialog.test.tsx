import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { PinDialog } from './PinDialog';

function PinHarness({
  onSubmit,
  onCancel,
  requireEmployeeCode = false,
}: {
  onSubmit: (payload: { pin: string; employeeCode?: string }) => void;
  onCancel: () => void;
  requireEmployeeCode?: boolean;
}) {
  const [open, setOpen] = useState(false);

  return (
    <div>
      <button type="button" onClick={() => setOpen(true)}>
        Mở nhập PIN
      </button>
      <PinDialog
        open={open}
        title="Xác thực PIN quản lý"
        description="Nhập mã PIN 4 đến 6 chữ số để duyệt hoàn tiền."
        requireEmployeeCode={requireEmployeeCode}
        onSubmit={(payload) => {
          onSubmit(payload);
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

describe('PinDialog keyboard, masking & security', () => {
  it('masks PIN input, accepts only numeric keyboard input, and submits on Enter', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    const onCancel = vi.fn();
    const logSpy = vi.spyOn(console, 'log').mockImplementation(() => {});

    try {
      render(<PinHarness onSubmit={onSubmit} onCancel={onCancel} />);

      const trigger = screen.getByRole('button', { name: 'Mở nhập PIN' });
      await user.click(trigger);

      const dialog = screen.getByRole('dialog', { name: 'Xác thực PIN quản lý' });
      expect(dialog.getAttribute('aria-modal')).toBe('true');

      const pinInput = screen.getByLabelText('Mã PIN') as HTMLInputElement;
      expect(pinInput.type).toBe('password');
      expect(pinInput.inputMode).toBe('numeric');
      expect(document.activeElement).toBe(pinInput);

      // Non-digit characters are ignored; digits accepted
      await user.type(pinInput, 'ab25cd80');
      expect(pinInput.value).toBe('2580');
      // PIN digits must never appear in visible text or storage/log
      expect(dialog.textContent).not.toContain('2580');
      expect(window.sessionStorage.length).toBe(0);
      expect(window.localStorage.length).toBe(0);
      expect(logSpy).not.toHaveBeenCalled();

      await user.keyboard('{Enter}');

      expect(onSubmit).toHaveBeenCalledTimes(1);
      expect(onSubmit).toHaveBeenCalledWith({ pin: '2580', employeeCode: undefined });
      expect(screen.queryByRole('dialog')).toBeNull();
      expect(document.activeElement).toBe(trigger);
    } finally {
      logSpy.mockRestore();
    }
  });

  it('supports on-screen numeric keypad, Backspace, clears PIN on Escape, and restores focus', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    const onCancel = vi.fn();

    render(<PinHarness onSubmit={onSubmit} onCancel={onCancel} />);

    const trigger = screen.getByRole('button', { name: 'Mở nhập PIN' });
    await user.click(trigger);

    await user.click(screen.getByRole('button', { name: 'Số 5' }));
    await user.click(screen.getByRole('button', { name: 'Số 6' }));
    await user.click(screen.getByRole('button', { name: 'Số 7' }));
    await user.click(screen.getByRole('button', { name: 'Xóa một số' }));
    await user.click(screen.getByRole('button', { name: 'Số 8' }));

    const pinInput = screen.getByLabelText('Mã PIN') as HTMLInputElement;
    expect(pinInput.value).toBe('568');

    // Trying to submit fewer than 4 digits shows inline error instead of calling onSubmit
    await user.click(screen.getByRole('button', { name: 'Xác nhận' }));
    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByRole('alert').textContent).toContain('ít nhất 4 chữ số');

    // Escape cancels and resets local PIN when reopened
    await user.keyboard('{Escape}');
    expect(onCancel).toHaveBeenCalledTimes(1);
    expect(document.activeElement).toBe(trigger);

    await user.click(trigger);
    const reopenedInput = screen.getByLabelText('Mã PIN') as HTMLInputElement;
    expect(reopenedInput.value).toBe('');
  });

  it('supports Tab and Shift+Tab trapping across PinDialog controls when requireEmployeeCode is true', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    const onCancel = vi.fn();

    render(<PinHarness onSubmit={onSubmit} onCancel={onCancel} requireEmployeeCode />);

    await user.click(screen.getByRole('button', { name: 'Mở nhập PIN' }));

    const dialog = screen.getByRole('dialog', { name: 'Xác thực PIN quản lý' });
    const closeBtn = screen.getByRole('button', { name: 'Đóng' });
    const empInput = screen.getByLabelText('Mã nhân viên');
    const pinInput = screen.getByLabelText('Mã PIN');

    expect(document.activeElement).toBe(empInput);

    // Shift+Tab from empInput moves to closeBtn (first focusable), then wraps to last focusable
    await user.tab({ shift: true });
    expect(document.activeElement).toBe(closeBtn);

    await user.tab({ shift: true });
    const confirmBtn = screen.getByRole('button', { name: 'Xác nhận' });
    expect(document.activeElement).toBe(confirmBtn);

    // Tab from last focusable wraps back to closeBtn, then empInput, then pinInput
    await user.tab();
    expect(document.activeElement).toBe(closeBtn);
    await user.tab();
    expect(document.activeElement).toBe(empInput);
    await user.tab();
    expect(document.activeElement).toBe(pinInput);
    expect(dialog.contains(document.activeElement)).toBe(true);

    await user.type(empInput, 'NV01');
    await user.type(pinInput, '9876');
    await user.keyboard('{Enter}');

    expect(onSubmit).toHaveBeenCalledWith({ employeeCode: 'NV01', pin: '9876' });
  });

  it('disables the Close (X) button while loading', () => {
    render(
      <PinDialog
        open
        loading
        onSubmit={() => {}}
        onCancel={() => {}}
      />
    );

    const closeBtn = screen.getByRole('button', { name: 'Đóng' }) as HTMLButtonElement;
    expect(closeBtn.disabled).toBe(true);
  });
});
