import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Card, ConfirmDialog, EmptyState, ErrorState, Input, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import type { CashFund } from '../../types/admin';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';

export function AdminEmployeesPage() {
  const qc = useQueryClient();
  const [terminateId, setTerminateId] = useState<number | null>(null);
  const query = useQuery({
    queryKey: ['admin-employees'],
    queryFn: ({ signal }) => adminService.listEmployees(signal),
  });

  async function handleTerminate(id: number) {
    await adminService.terminateEmployee(id, new Date().toISOString().slice(0, 10));
    setTerminateId(null);
    await qc.invalidateQueries({ queryKey: ['admin-employees'] });
  }

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Nhân viên</h1>
      {query.isPending ? <Skeleton title="Đang tải nhân viên" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhân viên" description="Thêm nhân viên để phân công." /> :
       <div className="grid gap-2">
         {query.data.map((e) => (
           <Card key={e.id}>
             <div className="flex items-center justify-between text-sm">
               <div>
                 <p className="font-bold">{e.fullName} ({e.code})</p>
                 <p className="text-xs text-[var(--color-muted)]">{e.position} · {e.employmentType} · {e.roles.join(', ')}</p>
               </div>
               <div className="flex items-center gap-2">
                 <Badge variant={e.status === 'ACTIVE' ? 'success' : 'danger'}>{e.status}</Badge>
                 {e.status === 'ACTIVE' && (
                   <Button size="sm" variant="danger" onClick={() => setTerminateId(e.id)}>Cho nghỉ</Button>
                 )}
               </div>
             </div>
           </Card>
         ))}
       </div>}
      <ConfirmDialog
        open={terminateId !== null}
        title="Xác nhận cho nhân viên nghỉ việc?"
        description="Nhân viên sẽ mất quyền truy cập ngay lập tức và không thể hoàn tác trạng thái cũ."
        confirmLabel="Xác nhận"
        cancelLabel="Hủy"
        onConfirm={() => terminateId !== null && void handleTerminate(terminateId)}
        onCancel={() => setTerminateId(null)}
      />
    </main>
  );
}

export function AdminRolesPage() {
  const qc = useQueryClient();
  const [notice, setNotice] = useState('');
  const rolesQuery = useQuery({
    queryKey: ['admin-roles'],
    queryFn: ({ signal }) => adminService.listRoles(signal),
  });
  const permsQuery = useQuery({
    queryKey: ['admin-permissions'],
    queryFn: ({ signal }) => adminService.listPermissions(signal),
  });

  async function updatePermState(roleId: number, roleName: string, currentPerms: { permissionCode: string; requiresPin: boolean }[], permCode: string, state: 'NONE' | 'GRANTED' | 'PIN') {
    const filtered = currentPerms.filter((p) => p.permissionCode !== permCode);
    const next = state === 'NONE'
      ? filtered
      : [...filtered, { permissionCode: permCode, requiresPin: state === 'PIN' }];
    await adminService.updateRole(roleId, { name: roleName, permissions: next });
    setNotice('Đã cập nhật quyền vai trò.');
    await qc.invalidateQueries({ queryKey: ['admin-roles'] });
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Phân quyền</h1>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {rolesQuery.isPending || permsQuery.isPending ? <Skeleton title="Đang tải ma trận phân quyền" /> :
       rolesQuery.isError ? <ErrorState description={rolesQuery.error.message} onRetry={() => void rolesQuery.refetch()} /> :
       <div className="grid gap-4">
         {rolesQuery.data.map((role) => (
           <Card key={role.id}>
             <h2 className="mb-3 font-bold">{role.name} ({role.code})</h2>
             <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
               {(permsQuery.data ?? []).map((p) => {
                 const existing = role.permissions.find((rp) => rp.permissionCode === p.code);
                 const value = !existing ? 'NONE' : existing.requiresPin ? 'PIN' : 'GRANTED';
                 return (
                   <label key={p.code} className="flex items-center justify-between gap-2 text-xs">
                     <span>{p.code}</span>
                     <select
                       aria-label={`${role.code}-${p.code}`}
                       className="rounded border border-[var(--color-border)] bg-[var(--color-card)] p-1"
                       value={value}
                       onChange={(e) => void updatePermState(role.id, role.name, role.permissions, p.code, e.target.value as 'NONE' | 'GRANTED' | 'PIN')}
                     >
                       <option value="NONE">Không</option>
                       <option value="GRANTED">Có</option>
                       <option value="PIN">Cần PIN</option>
                     </select>
                   </label>
                 );
               })}
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

export function AdminShiftsPage() {
  const qc = useQueryClient();
  const [week, setWeek] = useState('2026-11-30');
  const [cellErrors, setCellErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState('');

  const employeesQuery = useQuery({
    queryKey: ['admin-employees'],
    queryFn: ({ signal }) => adminService.listEmployees(signal),
  });
  const templatesQuery = useQuery({
    queryKey: ['admin-shift-templates'],
    queryFn: ({ signal }) => adminService.listShiftTemplates(signal),
  });
  const scheduleQuery = useQuery({
    queryKey: ['admin-schedule', week],
    queryFn: ({ signal }) => adminService.getSchedule(week, signal),
  });

  const days = Array.from({ length: 7 }, (_, i) => {
    const base = new Date(`${week}T00:00:00Z`);
    base.setUTCDate(base.getUTCDate() + i);
    return base.toISOString().slice(0, 10);
  });

  async function handleCellChange(
    employeeId: number,
    workDate: string,
    templateId: number | null,
    assignmentId: number | null,
  ) {
    const cellKey = `${employeeId}-${workDate}`;
    setCellErrors((prev) => ({ ...prev, [cellKey]: '' }));
    const templateCode = templateId != null
      ? (templatesQuery.data ?? []).find((t) => t.id === templateId)?.code ?? null
      : null;
    try {
      await adminService.updateScheduleCells([{ employeeId, date: workDate, templateCode, assignmentId }]);
      await qc.invalidateQueries({ queryKey: ['admin-schedule', week] });
    } catch (err) {
      setCellErrors((prev) => ({
        ...prev,
        [cellKey]: err instanceof Error ? err.message : 'Lỗi xếp ca tại ô này.',
      }));
    }
  }

  const assignments = Array.isArray(scheduleQuery.data) ? scheduleQuery.data : [];

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Xếp ca</h1>
        <div className="flex items-end gap-2">
          <Input label="Tuần bắt đầu" type="date" value={week} onChange={(e) => setWeek(e.target.value)} />
          <Button variant="primary" onClick={() => void adminService.publishSchedule(week).then(() => setNotice('Đã công bố lịch tuần.'))}>
            Công bố tuần
          </Button>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {scheduleQuery.isPending || employeesQuery.isPending ? <Skeleton title="Đang tải lưới ca" /> :
       scheduleQuery.isError ? <ErrorState description={scheduleQuery.error.message} onRetry={() => void scheduleQuery.refetch()} /> :
       <div className="overflow-x-auto">
         <table className="w-full border-collapse text-left text-xs">
           <thead>
             <tr className="border-b border-[var(--color-border)]">
               <th className="p-2">Nhân viên</th>
               {days.map((d) => <th key={d} className="p-2">{d}</th>)}
             </tr>
           </thead>
           <tbody>
             {(employeesQuery.data ?? []).map((emp) => (
               <tr key={emp.id} className="border-b border-[var(--color-border)]">
                 <td className="p-2 font-semibold">{emp.fullName}</td>
                 {days.map((d) => {
                   const assigned = assignments.find((a) => a.employeeId === emp.id && a.workDate === d);
                   const err = cellErrors[`${emp.id}-${d}`];
                   return (
                     <td key={d} className="p-2 align-top">
                       <select
                         aria-label={`Ca ${emp.code} ${d}`}
                         className="w-full rounded border border-[var(--color-border)] bg-[var(--color-card)] p-1"
                         value={assigned?.templateId ?? ''}
                         onChange={(e) => void handleCellChange(
                           emp.id,
                           d,
                           e.target.value ? Number(e.target.value) : null,
                           assigned?.id ?? null,
                         )}
                       >
                         <option value="">-- Nghỉ --</option>
                         {(templatesQuery.data ?? []).map((t) => (
                           <option key={t.id} value={t.id}>{t.code} ({t.name})</option>
                         ))}
                       </select>
                       {err && <p role="alert" className="mt-1 text-[11px] text-[var(--color-danger)]">{err}</p>}
                     </td>
                   );
                 })}
               </tr>
             ))}
           </tbody>
         </table>
       </div>}
    </main>
  );
}

export function AdminAttendancePage() {
  const qc = useQueryClient();
  const [date, setDate] = useState(new Date().toISOString().slice(0, 10));
  const [notice, setNotice] = useState('');

  const query = useQuery({
    queryKey: ['admin-attendances', date],
    queryFn: ({ signal }) => adminService.listAttendances(date, signal),
  });

  return (
    <main className="mx-auto grid max-w-5xl gap-4 p-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Chấm công</h1>
        <div className="flex items-end gap-2">
          <Input label="Ngày" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          <Button variant="primary" onClick={() => void adminService.approveAttendanceDay(date).then(() => { setNotice('Đã duyệt công trong ngày.'); return qc.invalidateQueries({ queryKey: ['admin-attendances', date] }); })}>
            Duyệt cả ngày
          </Button>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải chấm công" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Không có bản ghi chấm công" description="Chưa có dữ liệu chấm công ngày này." /> :
       <div className="grid gap-2">
         {query.data.map((a) => (
           <Card key={a.id}>
             <div className="flex items-center justify-between text-sm">
               <span>{a.employeeName} · {a.workDate}</span>
               <Badge variant={a.status === 'APPROVED' ? 'success' : 'warning'}>{a.status}</Badge>
             </div>
           </Card>
         ))}
       </div>}
    </main>
  );
}

export function AdminPayrollPage() {
  const qc = useQueryClient();
  const [month, setMonth] = useState('2026-12');
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [confirmAction, setConfirmAction] = useState<'FINALIZE' | 'PAY' | null>(null);
  const [notice, setNotice] = useState('');
  const payKeyRef = useRef(createIdempotencyKey());

  const periodsQuery = useQuery({
    queryKey: ['admin-payrolls'],
    queryFn: ({ signal }) => adminService.listPayrolls(signal),
  });

  const activeId = selectedId ?? periodsQuery.data?.[0]?.id ?? null;
  const detailQuery = useQuery({
    queryKey: ['admin-payroll-detail', activeId],
    queryFn: ({ signal }) => adminService.getPayrollDetail(activeId!, signal),
    enabled: activeId !== null,
  });

  async function runConfirmedAction() {
    if (!activeId || !confirmAction) return;
    if (confirmAction === 'FINALIZE') {
      await adminService.finalizePayroll(activeId);
      setNotice('Đã chốt kỳ lương.');
    } else {
      await adminService.payPayroll(activeId, 'BANK' as CashFund, payKeyRef.current);
      payKeyRef.current = createIdempotencyKey();
      setNotice('Đã trả lương kỳ này.');
    }
    setConfirmAction(null);
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['admin-payrolls'] }),
      qc.invalidateQueries({ queryKey: ['admin-payroll-detail', activeId] }),
    ]);
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Bảng lương</h1>
        <div className="flex items-end gap-2">
          <Input label="Tháng" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
          <Button variant="primary" onClick={() => void adminService.createPayroll(month).then((p) => { setSelectedId(p.id); return qc.invalidateQueries({ queryKey: ['admin-payrolls'] }); })}>
            Tạo kỳ lương
          </Button>
        </div>
      </div>

      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {periodsQuery.data && periodsQuery.data.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {periodsQuery.data.map((p) => (
            <Button key={p.id} size="sm" variant={p.id === activeId ? 'primary' : 'secondary'} onClick={() => setSelectedId(p.id)}>
              {p.periodMonth.slice(0, 7)} ({p.status})
            </Button>
          ))}
        </div>
      )}

      {detailQuery.isPending && activeId !== null ? <Skeleton title="Đang tải bảng lương" /> :
       detailQuery.isError ? <ErrorState description={detailQuery.error.message} onRetry={() => void detailQuery.refetch()} /> :
       detailQuery.data ? (
         <Card>
           <div className="grid gap-3">
             <div className="flex flex-wrap items-center justify-between gap-2">
               <div>
                 <p className="font-bold">Kỳ {detailQuery.data.period.periodMonth.slice(0, 7)} · {detailQuery.data.period.status}</p>
                 <p className="text-sm">Tổng thực nhận: <strong>{formatVnd(detailQuery.data.period.totalNetPay)}</strong></p>
               </div>
               <div className="flex flex-wrap gap-2">
                 {detailQuery.data.period.status === 'DRAFT' && (
                   <>
                     <Button size="sm" variant="secondary" onClick={() => void adminService.calculatePayroll(activeId!).then(() => qc.invalidateQueries({ queryKey: ['admin-payroll-detail', activeId] }))}>
                       Tính lương
                     </Button>
                     <Button size="sm" variant="primary" onClick={() => setConfirmAction('FINALIZE')}>Chốt lương</Button>
                   </>
                 )}
                 {detailQuery.data.period.status === 'FINALIZED' && (
                   <Button size="sm" variant="primary" onClick={() => setConfirmAction('PAY')}>Trả lương</Button>
                 )}
                 <Button size="sm" variant="ghost" onClick={() => void adminService.downloadExcel(`/api/admin/payrolls/${activeId}/excel`, {}, `bang-luong-${detailQuery.data.period.periodMonth.slice(0, 7)}.xlsx`)}>
                   Xuất Excel
                 </Button>
               </div>
             </div>
             {detailQuery.data.pendingAttendances.length > 0 && (
               <p role="status" className="text-xs text-[var(--color-warning-text)]">
                 Cảnh báo: Còn {detailQuery.data.pendingAttendances.length} bản ghi chấm công chưa duyệt.
               </p>
             )}
             <div className="grid gap-2">
               {detailQuery.data.payslips.map((s) => (
                 <div key={s.id} className="flex items-center justify-between border-t border-[var(--color-border)] pt-2 text-sm">
                   <span>{s.employeeName} ({s.employeeCode}) · {s.workedDays} công</span>
                   <span className="font-semibold">{formatVnd(s.netPay)}</span>
                 </div>
               ))}
             </div>
           </div>
         </Card>
       ) : (
         <EmptyState title="Chưa có kỳ lương" description="Chọn tháng và bấm Tạo kỳ lương." />
       )}

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'FINALIZE' ? 'Xác nhận chốt kỳ lương?' : 'Xác nhận trả lương kỳ này?'}
        description={confirmAction === 'FINALIZE'
          ? 'Sau khi chốt, số liệu phiếu lương không thể chỉnh sửa và sẽ tự động vào báo cáo lãi lỗ.'
          : 'Hệ thống sẽ ghi nhận phiếu chi trả lương và không thể hoàn tác.'}
        confirmLabel="Xác nhận"
        cancelLabel="Hủy"
        onConfirm={() => void runConfirmedAction()}
        onCancel={() => setConfirmAction(null)}
      />
    </main>
  );
}
