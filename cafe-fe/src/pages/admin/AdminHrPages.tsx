import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ConfirmDialog, EmptyState, ErrorState, Skeleton, Toast } from '../../components/ui';
import { adminService } from '../../services/admin.service';
import type { CashFund } from '../../types/admin';
import { createIdempotencyKey } from '../../utils/idempotency';
import { formatVnd } from '../../utils/money';
import { employeeStatusLabel, employmentTypeLabel, payrollStatusLabel } from '../../utils/labels';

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
    <>
      <div className="head"><h1>Nhân viên</h1></div>
      {query.isPending ? <Skeleton title="Đang tải nhân viên" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Chưa có nhân viên" description="Thêm nhân viên để phân công." /> :
       <section className="card tw">
         <table className="grid-t">
           <thead>
             <tr><th>Nhân viên</th><th>Vị trí</th><th>Hợp đồng</th><th>Vai trò</th><th>Trạng thái</th><th><span className="sr-only">Thao tác</span></th></tr>
           </thead>
           <tbody>
             {query.data.map((e) => (
               <tr key={e.id}>
                 <td>
                   <div className="row g6" style={{ flexWrap: 'nowrap' }}>
                     <span className="av" aria-hidden="true">{e.fullName.trim().split(/\s+/).slice(-2).map((w) => w[0]).join('').toUpperCase()}</span>
                     <div><p className="b7">{e.fullName} ({e.code})</p></div>
                   </div>
                 </td>
                 <td>{e.position}</td>
                 <td>{employmentTypeLabel(e.employmentType)}</td>
                 <td>{e.roles.join(', ')}</td>
                 <td><span className={`b ${e.status === 'ACTIVE' ? 'g' : 'r'}`}>{employeeStatusLabel(e.status)}</span></td>
                 <td className="r">
                   {e.status === 'ACTIVE' && (
                     <button type="button" className="btn s d" onClick={() => setTerminateId(e.id)}>Cho nghỉ</button>
                   )}
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
      <ConfirmDialog
        open={terminateId !== null}
        title="Xác nhận cho nhân viên nghỉ việc?"
        description="Nhân viên sẽ mất quyền truy cập ngay lập tức và không thể hoàn tác trạng thái cũ."
        confirmLabel="Xác nhận"
        cancelLabel="Hủy"
        onConfirm={() => terminateId !== null && void handleTerminate(terminateId)}
        onCancel={() => setTerminateId(null)}
      />
    </>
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
    <>
      <div className="head"><h1>Phân quyền</h1></div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {rolesQuery.isPending || permsQuery.isPending ? <Skeleton title="Đang tải ma trận phân quyền" /> :
       rolesQuery.isError ? <ErrorState description={rolesQuery.error.message} onRetry={() => void rolesQuery.refetch()} /> :
       <section className="card tw">
         <table className="grid-t">
           <thead>
             <tr>
               <th>Quyền</th>
               {rolesQuery.data.map((role) => <th key={role.id}>{role.name} ({role.code})</th>)}
             </tr>
           </thead>
           <tbody>
             {(permsQuery.data ?? []).map((p) => (
               <tr key={p.code}>
                 <td>{p.code}</td>
                 {rolesQuery.data.map((role) => {
                   const existing = role.permissions.find((rp) => rp.permissionCode === p.code);
                   const value = !existing ? 'NONE' : existing.requiresPin ? 'PIN' : 'GRANTED';
                   return (
                     <td key={role.id}>
                       <select
                         aria-label={`${role.code}-${p.code}`}
                         className="in"
                         style={{ minWidth: 96 }}
                         value={value}
                         onChange={(e) => void updatePermState(role.id, role.name, role.permissions, p.code, e.target.value as 'NONE' | 'GRANTED' | 'PIN')}
                       >
                         <option value="NONE">Không</option>
                         <option value="GRANTED">Có</option>
                         <option value="PIN">Cần PIN</option>
                       </select>
                     </td>
                   );
                 })}
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
    </>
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
    <>
      <div className="head">
        <h1>Xếp ca</h1>
        <div className="row" style={{ alignItems: 'flex-end' }}>
          <label className="f">Tuần bắt đầu
            <input className="in" type="date" value={week} onChange={(e) => setWeek(e.target.value)} />
          </label>
          <button type="button" className="btn p" onClick={() => void adminService.publishSchedule(week).then(() => setNotice('Đã công bố lịch tuần.'))}>
            Công bố tuần
          </button>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {(templatesQuery.data ?? []).length > 0 && (
        <div className="row sm">
          {(templatesQuery.data ?? []).map((t) => (
            <span key={t.id} className="b u">{t.code}: {t.startTime}–{t.endTime}</span>
          ))}
          <span className="b">Nghỉ</span>
        </div>
      )}

      {scheduleQuery.isPending || employeesQuery.isPending ? <Skeleton title="Đang tải lưới ca" /> :
       scheduleQuery.isError ? <ErrorState description={scheduleQuery.error.message} onRetry={() => void scheduleQuery.refetch()} /> :
       <section className="card tw">
         <table className="grid-t" style={{ minWidth: 900 }}>
           <thead>
             <tr>
               <th>Nhân viên</th>
               {days.map((d) => <th key={d}>{d}</th>)}
             </tr>
           </thead>
           <tbody>
             {(employeesQuery.data ?? []).map((emp) => (
               <tr key={emp.id}>
                 <td className="b7">{emp.fullName}</td>
                 {days.map((d) => {
                   const assigned = assignments.find((a) => a.employeeId === emp.id && a.workDate === d);
                   const err = cellErrors[`${emp.id}-${d}`];
                   return (
                     <td key={d} style={{ verticalAlign: 'top' }}>
                       <select
                         aria-label={`Ca ${emp.code} ${d}`}
                         className="in"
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
                       {err && <p role="alert" className="sm bad" style={{ marginTop: 4 }}>{err}</p>}
                     </td>
                   );
                 })}
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
    </>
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
    <>
      <div className="head">
        <h1>Chấm công</h1>
        <div className="row" style={{ alignItems: 'flex-end' }}>
          <label className="f">Ngày
            <input className="in" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          </label>
          <button type="button" className="btn p" onClick={() => void adminService.approveAttendanceDay(date).then(() => { setNotice('Đã duyệt công trong ngày.'); return qc.invalidateQueries({ queryKey: ['admin-attendances', date] }); })}>
            Duyệt cả ngày
          </button>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {query.isPending ? <Skeleton title="Đang tải chấm công" /> :
       query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> :
       !query.data.length ? <EmptyState title="Không có bản ghi chấm công" description="Chưa có dữ liệu chấm công ngày này." /> :
       <section className="card tw">
         <table className="grid-t">
           <thead><tr><th>Nhân viên</th><th>Ngày</th><th>Trạng thái</th></tr></thead>
           <tbody>
             {query.data.map((a) => (
               <tr key={a.id}>
                 <td className="b7">{a.employeeName}</td>
                 <td>{a.workDate}</td>
                 <td><span className={`b ${a.status === 'APPROVED' ? 'g' : 'y'}`}>{a.status}</span></td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
    </>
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
    <>
      <div className="head">
        <h1>Bảng lương</h1>
        <div className="row" style={{ alignItems: 'flex-end' }}>
          <label className="f">Tháng
            <input className="in" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
          </label>
          <button type="button" className="btn p" onClick={() => void adminService.createPayroll(month).then((p) => { setSelectedId(p.id); return qc.invalidateQueries({ queryKey: ['admin-payrolls'] }); })}>
            Tạo kỳ lương
          </button>
        </div>
      </div>

      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {periodsQuery.data && periodsQuery.data.length > 0 && (
        <div className="row">
          {periodsQuery.data.map((p) => (
            <button key={p.id} type="button" className={`btn s${p.id === activeId ? ' p' : ''}`} aria-pressed={p.id === activeId} onClick={() => setSelectedId(p.id)}>
              {p.periodMonth.slice(0, 7)} ({payrollStatusLabel(p.status)})
            </button>
          ))}
        </div>
      )}

      {detailQuery.isPending && activeId !== null ? <Skeleton title="Đang tải bảng lương" /> :
       detailQuery.isError ? <ErrorState description={detailQuery.error.message} onRetry={() => void detailQuery.refetch()} /> :
       detailQuery.data ? (
         <>
           <div className="sb" style={{ flexWrap: 'wrap' }}>
             <p className="b7">Kỳ {detailQuery.data.period.periodMonth.slice(0, 7)} · {detailQuery.data.period.status}</p>
             <div className="row">
               {detailQuery.data.period.status === 'DRAFT' && (
                 <>
                   <button type="button" className="btn s" onClick={() => void adminService.calculatePayroll(activeId!).then(() => qc.invalidateQueries({ queryKey: ['admin-payroll-detail', activeId] }))}>
                     Tính lương
                   </button>
                   <button type="button" className="btn s p" onClick={() => setConfirmAction('FINALIZE')}>Chốt lương</button>
                 </>
               )}
               {detailQuery.data.period.status === 'FINALIZED' && (
                 <button type="button" className="btn s p" onClick={() => setConfirmAction('PAY')}>Trả lương</button>
               )}
               <button type="button" className="btn s" onClick={() => void adminService.downloadExcel(`/api/admin/payrolls/${activeId}/excel`, {}, `bang-luong-${detailQuery.data.period.periodMonth.slice(0, 7)}.xlsx`)}>
                 Xuất Excel
               </button>
             </div>
           </div>
           <div className="kpis">
             <div className="kpi"><span className="mut">Tổng thực nhận</span><b>{formatVnd(detailQuery.data.period.totalNetPay)}</b></div>
           </div>
           {detailQuery.data.pendingAttendances.length > 0 && (
             <p role="status" className="note y">
               Cảnh báo: Còn {detailQuery.data.pendingAttendances.length} bản ghi chấm công chưa duyệt.
             </p>
           )}
           <section className="card tw">
             <table className="grid-t">
               <thead><tr><th>Nhân viên</th><th className="r">Công</th><th className="r">Thực nhận</th></tr></thead>
               <tbody>
                 {detailQuery.data.payslips.map((s) => (
                   <tr key={s.id}>
                     <td>{s.employeeName} ({s.employeeCode})</td>
                     <td className="r">{s.workedDays} công</td>
                     <td className="r b7">{formatVnd(s.netPay)}</td>
                   </tr>
                 ))}
               </tbody>
             </table>
           </section>
         </>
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
    </>
  );
}
