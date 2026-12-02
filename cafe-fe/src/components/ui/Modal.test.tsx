import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Modal } from './Modal';
import { Tabs } from './Tabs';

function ModalHarness({
  initialOpen = false,
  onCloseSpy,
}: {
  initialOpen?: boolean;
  onCloseSpy?: () => void;
}) {
  const [open, setOpen] = useState(initialOpen);
  const close = () => {
    onCloseSpy?.();
    setOpen(false);
  };

  return (
    <div>
      <button type="button" onClick={() => setOpen(true)}>
        Mở hộp thoại
      </button>
      <button type="button">Nút ngoài hộp thoại</button>

      <Modal open={open} title="Chi tiết bàn" description="Thông tin đặt bàn" onClose={close}>
        <label>
          Ghi chú
          <input type="text" placeholder="Nhập ghi chú" />
        </label>
        <button type="button" onClick={close}>
          Lưu lại
        </button>
      </Modal>
    </div>
  );
}

describe('Modal keyboard & accessibility', () => {
  it('locks dismissal while loading and allows Escape when loading ends', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const modal = (loading: boolean) => (
      <Modal open loading={loading} title="Lưu món" onClose={onClose}>Nội dung</Modal>
    );
    const { rerender } = render(modal(true));
    const close = screen.getByRole<HTMLButtonElement>('button', { name: 'Đóng' });
    expect(close.disabled).toBe(true);
    await user.click(close);
    await user.keyboard('{Escape}');
    expect(onClose).not.toHaveBeenCalled();
    rerender(modal(false));
    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledOnce();
  });

  it('sets dialog role, aria-modal, aria-labelledby and moves focus inside when opened', async () => {
    const user = userEvent.setup();
    render(<ModalHarness />);

    const trigger = screen.getByRole('button', { name: 'Mở hộp thoại' });
    trigger.focus();
    await user.click(trigger);

    const dialog = screen.getByRole('dialog', { name: 'Chi tiết bàn' });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(dialog.contains(document.activeElement)).toBe(true);
  });

  it('traps Tab and Shift+Tab inside the modal and prevents focus from escaping', async () => {
    const user = userEvent.setup();
    render(<ModalHarness />);

    await user.click(screen.getByRole('button', { name: 'Mở hộp thoại' }));

    const closeBtn = screen.getByRole('button', { name: 'Đóng' });
    const input = screen.getByPlaceholderText('Nhập ghi chú');
    const saveBtn = screen.getByRole('button', { name: 'Lưu lại' });
    const outsideBtn = screen.getByRole('button', { name: 'Nút ngoài hộp thoại' });

    expect(document.activeElement).toBe(closeBtn);

    await user.tab();
    expect(document.activeElement).toBe(input);

    await user.tab();
    expect(document.activeElement).toBe(saveBtn);

    // Tab from last focusable element wraps back to first
    await user.tab();
    expect(document.activeElement).toBe(closeBtn);
    expect(document.activeElement).not.toBe(outsideBtn);

    // Shift+Tab from first wraps back to last
    await user.tab({ shift: true });
    expect(document.activeElement).toBe(saveBtn);
  });

  it('closes on Escape and restores focus to the trigger element', async () => {
    const user = userEvent.setup();
    const onCloseSpy = vi.fn();
    render(<ModalHarness onCloseSpy={onCloseSpy} />);

    const trigger = screen.getByRole('button', { name: 'Mở hộp thoại' });
    await user.click(trigger);

    expect(screen.getByRole('dialog', { name: 'Chi tiết bàn' })).toBeTruthy();

    await user.keyboard('{Escape}');

    expect(onCloseSpy).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(trigger);
  });

  it('skips tabIndex=-1, disabled, hidden, inert, and display:none elements when Tabs is at the end of Modal', async () => {
    const user = userEvent.setup();

    function ModalWithTabsHarness() {
      const [open, setOpen] = useState(false);
      const [tab, setTab] = useState('t1');

      return (
        <div>
          <button type="button" onClick={() => setOpen(true)}>
            Mở modal có Tabs
          </button>
          <Modal open={open} title="Cài đặt món" onClose={() => setOpen(false)}>
            <button type="button" disabled>
              Nút bị khóa
            </button>
            <button type="button" tabIndex={-1}>
              Nút tabIndex -1
            </button>
            <div hidden>
              <button type="button">Nút hidden</button>
            </div>
            <div style={{ display: 'none' }}>
              <button type="button">Nút display none</button>
            </div>
            <div inert>
              <button type="button">Nút inert</button>
            </div>
            <Tabs
              activeId={tab}
              onChange={setTab}
              items={[
                { id: 't1', label: 'Tab Một' },
                { id: 't2', label: 'Tab Hai' },
                { id: 't3', label: 'Tab Ba' },
              ]}
            />
          </Modal>
        </div>
      );
    }

    render(<ModalWithTabsHarness />);
    await user.click(screen.getByRole('button', { name: 'Mở modal có Tabs' }));

    const closeBtn = screen.getByRole('button', { name: 'Đóng' });
    const tab1 = screen.getByRole('tab', { name: 'Tab Một' });

    expect(document.activeElement).toBe(closeBtn);

    // Tab moves directly from Đóng to Tab Một (skipping disabled, tabIndex=-1, hidden, display:none, inert)
    await user.tab();
    expect(document.activeElement).toBe(tab1);

    // Tab from Tab Một (the real last focusable element, since Tab Hai/Ba have tabIndex=-1) wraps to Đóng
    await user.tab();
    expect(document.activeElement).toBe(closeBtn);

    // Shift+Tab from Đóng wraps directly back to Tab Một
    await user.tab({ shift: true });
    expect(document.activeElement).toBe(tab1);
  });
});
