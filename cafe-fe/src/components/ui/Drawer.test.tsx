import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ConfirmDialog } from './ConfirmDialog';
import { Drawer } from './Drawer';
import { Tabs } from './Tabs';

function DrawerWithTabsAndConfirmHarness() {
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [tab, setTab] = useState('a');

  return (
    <div>
      <button type="button" onClick={() => setDrawerOpen(true)}>
        Mở ngăn kéo
      </button>

      <Drawer open={drawerOpen} title="Đơn đang phục vụ" onClose={() => setDrawerOpen(false)}>
        <button type="button" onClick={() => setConfirmOpen(true)}>
          Hủy món này
        </button>
        <Tabs
          activeId={tab}
          onChange={setTab}
          items={[
            { id: 'a', label: 'Chi tiết' },
            { id: 'b', label: 'Lịch sử' },
          ]}
        />
      </Drawer>

      <ConfirmDialog
        open={confirmOpen}
        title="Xác nhận hủy món?"
        description="Thao tác này không thể hoàn tác."
        cancelLabel="Giữ lại"
        confirmLabel="Xác nhận hủy"
        variant="danger"
        onConfirm={() => setConfirmOpen(false)}
        onCancel={() => setConfirmOpen(false)}
      />
    </div>
  );
}

describe('Drawer focus trap & nested dialog stack', () => {
  it('wraps Tab/Shift+Tab cleanly when Tabs is at the end of Drawer', async () => {
    const user = userEvent.setup();
    render(<DrawerWithTabsAndConfirmHarness />);

    await user.click(screen.getByRole('button', { name: 'Mở ngăn kéo' }));

    const closeBtn = screen.getByRole('button', { name: 'Đóng' });
    const cancelItemBtn = screen.getByRole('button', { name: 'Hủy món này' });
    const firstTab = screen.getByRole('tab', { name: 'Chi tiết' });

    expect(document.activeElement).toBe(closeBtn);

    await user.tab();
    expect(document.activeElement).toBe(cancelItemBtn);

    await user.tab();
    expect(document.activeElement).toBe(firstTab);

    // Real last focusable is firstTab (second tab has tabIndex=-1)
    await user.tab();
    expect(document.activeElement).toBe(closeBtn);

    await user.tab({ shift: true });
    expect(document.activeElement).toBe(firstTab);
  });

  it('handles nested ConfirmDialog inside Drawer: one Escape closes only ConfirmDialog and restores focus inside Drawer', async () => {
    const user = userEvent.setup();
    render(<DrawerWithTabsAndConfirmHarness />);

    const drawerTrigger = screen.getByRole('button', { name: 'Mở ngăn kéo' });
    await user.click(drawerTrigger);

    const openConfirmBtn = screen.getByRole('button', { name: 'Hủy món này' });
    await user.click(openConfirmBtn);

    const confirm = within(screen.getByRole('alertdialog', { name: 'Xác nhận hủy món?' }));
    await user.tab({ shift: true });
    expect(document.activeElement).toBe(confirm.getByRole('button', { name: 'Xác nhận hủy' }));
    await user.tab();
    expect(document.activeElement).toBe(confirm.getByRole('button', { name: 'Đóng' }));

    // First Escape closes ONLY the topmost ConfirmDialog
    await user.keyboard('{Escape}');

    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(screen.getByRole('dialog', { name: 'Đơn đang phục vụ' })).toBeTruthy();
    expect(document.activeElement).toBe(openConfirmBtn);

    // Second Escape closes the Drawer and returns focus to drawerTrigger
    await user.keyboard('{Escape}');

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(drawerTrigger);
  });
});
