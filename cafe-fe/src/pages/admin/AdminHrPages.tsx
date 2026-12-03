import { useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ConfirmDialog, EmptyState, ErrorState, Modal, Skeleton, Toast } from '../../components/ui';
import { useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { adminService } from '../../services/admin.service';
import { hrService } from '../../services/admin/hr.service';
import { formatDate, formatDateTime } from '../../utils/datetime';
import type { AdminPayslipRow, AdminRoleRow, CashFund } from '../../types/admin';
import type { AdvanceInput, CompensationInput, EmployeeCreate, EmployeeDetail, ShiftTemplateDetail } from '../../types/admin-hr';
import { useSession } from '../../stores/session';
import { createIdempotencyKey } from '../../utils/idempotency';
import { beginPendingWrite, completePendingWrite, pendingWrites } from '../../utils/pendingWrite';
import { formatVnd } from '../../utils/money';
import { attendanceStatusLabel, employeeStatusLabel, employmentTypeLabel, payrollStatusLabel } from '../../utils/labels';

export function AdminEmployeesPage() {
  const qc = useQueryClient();
  const [terminateId, setTerminateId] = useState<number | null>(null);
  const [editor, setEditor] = useState<EmployeeDetail | 'new' | null>(null);
  const [salaryEmployee, setSalaryEmployee] = useState<EmployeeDetail | null>(null);
  const [advanceEmployee, setAdvanceEmployee] = useState<EmployeeDetail | null>(null);
  const [resetEmployee, setResetEmployee] = useState<EmployeeDetail | null>(null);
  const [temporaryPassword, setTemporaryPassword] = useState('');
  const canPayroll = useSession((s) => s.session?.employee.permissions.includes('PAYROLL_FINALIZE') ?? false);
  const reset = useMutation({
    mutationFn: hrService.resetPassword,
    onSuccess: (result) => { setResetEmployee(null); setTemporaryPassword(result.temporaryPassword); },
    onError: () => setResetEmployee(null),
  });
  const query = useQuery({
    queryKey: ['admin-employees'],
    queryFn: ({ signal }) => hrService.listEmployees(signal),
  });

  async function handleTerminate(id: number) {
    await adminService.terminateEmployee(id, new Date().toISOString().slice(0, 10));
    setTerminateId(null);
    await qc.invalidateQueries({ queryKey: ['admin-employees'] });
  }

  return (
    <>
      <div className="head"><h1>Nhân viên</h1><button type="button" className="btn p" onClick={() => setEditor('new')}>Thêm nhân viên</button></div>
      {reset.isError && <p role="alert">{reset.error.message}</p>}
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
                  <td>{e.roles.map((role) => typeof role === 'string' ? role : role.name).join(', ')}</td>
                 <td><span className={`b ${e.status === 'ACTIVE' ? 'g' : 'r'}`}>{employeeStatusLabel(e.status)}</span></td>
                  <td className="r">
                    <button type="button" className="btn s" onClick={() => setEditor(e)}>Sửa</button>
                    {e.status !== 'TERMINATED' && <button type="button" className="btn s" onClick={() => { reset.reset(); setResetEmployee(e); }}>Đặt lại mật khẩu</button>}
                    {canPayroll && <><button type="button" className="btn s" onClick={() => setSalaryEmployee(e)}>Mức lương</button><button type="button" className="btn s" onClick={() => setAdvanceEmployee(e)}>Tạm ứng</button></>}
                   {e.status === 'ACTIVE' && (
                     <button type="button" className="btn s d" onClick={() => setTerminateId(e.id)}>Cho nghỉ</button>
                   )}
                 </td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
      {editor && <EmployeeEditor employee={editor === 'new' ? null : editor} onClose={() => setEditor(null)} onSaved={(password) => { setEditor(null); if (password) setTemporaryPassword(password); }} />}
      {salaryEmployee && <CompensationEditor employee={salaryEmployee} onClose={() => setSalaryEmployee(null)} />}
      {advanceEmployee && <AdvanceEditor employee={advanceEmployee} onClose={() => setAdvanceEmployee(null)} />}
      <ConfirmDialog open={resetEmployee !== null} title="Xác nhận đặt lại mật khẩu?" description="Mật khẩu cũ sẽ không còn hiệu lực; nhân viên phải đổi mật khẩu khi đăng nhập." confirmLabel="Xác nhận" cancelLabel="Hủy" onCancel={() => setResetEmployee(null)} onConfirm={() => { if (resetEmployee && !reset.isPending) reset.mutate(resetEmployee.id); }} />
      <Modal open={!!temporaryPassword} title="Mật khẩu tạm" description="Chỉ hiển thị một lần. Hãy chuyển an toàn cho nhân viên." onClose={() => setTemporaryPassword('')}>
        <p>{temporaryPassword}</p><button type="button" className="btn" onClick={() => setTemporaryPassword('')}>Đã ghi nhận</button>
      </Modal>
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

type EmployeeFormValues = {
  code: string; fullName: string; phone: string; email: string; position: string;
  employmentType: 'FULL_TIME' | 'PART_TIME'; hasInsurance: boolean; hiredOn: string; username: string; roleIds: string[];
};
const employeeSchema = z.object({
  fullName: z.string().trim().min(1), position: z.string().trim().min(1),
  roleIds: z.array(z.string()).min(1), code: z.string(), username: z.string(), hiredOn: z.string(),
});

function EmployeeEditor({ employee, onClose, onSaved }: { employee: EmployeeDetail | null; onClose: () => void; onSaved: (password: string | null) => void }) {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  const roles = useQuery({ queryKey: ['admin-roles'], queryFn: ({ signal }) => adminService.listRoles(signal) });
  const form = useForm<EmployeeFormValues>({ defaultValues: {
    code: employee?.code ?? '', fullName: employee?.fullName ?? '', phone: employee?.phone ?? '', email: employee?.email ?? '',
    position: employee?.position ?? '', employmentType: employee?.employmentType ?? 'FULL_TIME', hasInsurance: employee?.hasInsurance ?? false,
    hiredOn: employee?.hiredOn ?? '', username: employee?.username ?? '',
    roleIds: employee?.roles.filter((role) => typeof role !== 'string').map((role) => String(role.id)) ?? [],
  } });
  const mutation = useMutation({
    mutationFn: (value: EmployeeFormValues) => {
      const base = { fullName: value.fullName.trim(), phone: value.phone, email: value.email, position: value.position.trim(), employmentType: value.employmentType, hasInsurance: value.hasInsurance, roleIds: value.roleIds.map(Number) };
      if (employee) return hrService.updateEmployee(employee.id, base);
      const input: EmployeeCreate = { ...base, code: value.code.trim(), username: value.username.trim(), hiredOn: value.hiredOn };
      return hrService.createEmployee(input);
    },
    onSuccess: async (result) => {
      await qc.invalidateQueries({ queryKey: ['admin-employees'] });
      onSaved(result.temporaryPassword);
    },
  });
  const submit = form.handleSubmit((value) => {
    if (!employeeSchema.safeParse(value).success || (!employee && (!value.code.trim() || !value.username.trim() || !value.hiredOn))) {
      setError('Vui lòng nhập đủ thông tin bắt buộc và chọn ít nhất một vai trò.'); return;
    }
    setError(''); mutation.mutate(value);
  });
  return <Modal open title={employee ? 'Sửa nhân viên' : 'Thêm nhân viên'} onClose={onClose} loading={mutation.isPending}
    footer={<>
      <button type="button" className="btn" onClick={onClose} disabled={mutation.isPending}>Hủy</button>
      <button type="submit" form="employee-editor-form" className="btn p" disabled={mutation.isPending || !roles.data?.length}>
        {mutation.isPending ? 'Đang lưu...' : 'Lưu nhân viên'}
      </button>
    </>}>
    <form id="employee-editor-form" className="fg items-start" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      {!employee && <><label className="f">Mã nhân viên<input className="in" {...form.register('code')} /></label><label className="f">Tên đăng nhập<input className="in" {...form.register('username')} /></label><label className="f">Ngày nhận việc<input className="in" type="date" {...form.register('hiredOn')} /></label></>}
      <label className="f">Họ tên<input className="in" {...form.register('fullName')} /></label>
      <label className="f">Số điện thoại<input className="in" type="tel" {...form.register('phone')} /></label>
      <label className="f">Email<input className="in" type="email" {...form.register('email')} /></label>
      <label className="f">Vị trí<input className="in" {...form.register('position')} /></label>
      <label className="f">Hợp đồng<select className="in" {...form.register('employmentType')}><option value="FULL_TIME">Toàn thời gian</option><option value="PART_TIME">Bán thời gian</option></select></label>
      <label className="flex min-h-[44px] items-center gap-2 self-end text-sm font-semibold">
        <input type="checkbox" className="h-4 w-4 shrink-0" {...form.register('hasInsurance')} />
        <span>Tham gia bảo hiểm</span>
      </label>
      <fieldset className="col-span-full min-w-0">
        <legend className="mb-2 text-sm font-semibold">Vai trò</legend>
        {roles.isPending ? <Skeleton title="Đang tải vai trò" /> : roles.isError ? <ErrorState description={roles.error.message} onRetry={() => void roles.refetch()} /> : roles.data.length === 0 ? <p>Chưa có vai trò.</p> : <div className="grid grid-cols-1 gap-1 sm:grid-cols-2">
          {roles.data.map((role) => <label className="flex min-h-[44px] items-center gap-2 text-sm" key={role.id}>
            <input type="checkbox" className="h-4 w-4 shrink-0" value={role.id} {...form.register('roleIds')} />
            <span>{role.name}</span>
          </label>)}
        </div>}
      </fieldset>
      {(error || mutation.isError) && <p className="col-span-full" role="alert">{error || mutation.error?.message}</p>}
    </form>
  </Modal>;
}

type CompensationForm = { validFrom: string; payType: CompensationInput['payType']; amount: string; standardDays: string; allowance: string };
function CompensationEditor({ employee, onClose }: { employee: EmployeeDetail; onClose: () => void }) {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  const history = useQuery({ queryKey: ['admin-compensations', employee.id], queryFn: ({ signal }) => hrService.listCompensations(employee.id, signal) });
  const form = useForm<CompensationForm>({ defaultValues: { validFrom: '', payType: 'MONTHLY', amount: '', standardDays: '', allowance: '0' } });
  const mutation = useMutation({
    mutationFn: (input: CompensationInput) => hrService.addCompensation(employee.id, input),
    onSuccess: async () => { form.reset(); await qc.invalidateQueries({ queryKey: ['admin-compensations', employee.id] }); },
  });
  const submit = form.handleSubmit((value) => {
    const parsed = z.object({ validFrom: z.string().min(1), payType: z.enum(['MONTHLY', 'HOURLY', 'PER_SHIFT']), amount: z.number().int().positive().safe(), standardDays: z.number().int().positive().nullable(), allowance: z.number().int().nonnegative().safe() }).safeParse({
      ...value, amount: Number(value.amount), standardDays: value.standardDays ? Number(value.standardDays) : null, allowance: Number(value.allowance),
    });
    if (!parsed.success) { setError('Vui lòng nhập ngày và số tiền nguyên hợp lệ.'); return; }
    if (parsed.data.payType === 'MONTHLY' && (parsed.data.standardDays === null || parsed.data.standardDays > 31)) {
      setError('Lương tháng cần số ngày công chuẩn từ 1 đến 31.'); return;
    }
    setError(''); mutation.mutate(parsed.data);
  });
  return <Modal open title={`Mức lương · ${employee.fullName}`} onClose={onClose} loading={mutation.isPending}>
    {history.isPending ? <Skeleton title="Đang tải mức lương" /> : history.isError ? <ErrorState description={history.error.message} onRetry={() => void history.refetch()} /> : history.data.length === 0 ? <EmptyState title="Chưa có mức lương" description="Thêm mức lương đầu tiên." /> : <div>{history.data.map((item) => <p key={item.id}>{formatDate(`${item.validFrom}T00:00:00+07:00`)} · {({ MONTHLY: 'Theo tháng', HOURLY: 'Theo giờ', PER_SHIFT: 'Theo ca' })[item.payType]} · {formatVnd(item.amount)} · Phụ cấp {formatVnd(item.allowance)}</p>)}</div>}
    <form className="fg" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      <label className="f">Hiệu lực từ<input className="in" type="date" {...form.register('validFrom')} /></label>
      <label className="f">Loại lương<select className="in" {...form.register('payType')}><option value="MONTHLY">Theo tháng</option><option value="HOURLY">Theo giờ</option><option value="PER_SHIFT">Theo ca</option></select></label>
      <label className="f">Mức lương (đ)<input className="in" type="number" min="1" step="1" {...form.register('amount')} /></label>
      <label className="f">Ngày công chuẩn<input className="in" type="number" min="1" step="1" {...form.register('standardDays')} /></label>
      <label className="f">Phụ cấp (đ)<input className="in" type="number" min="0" step="1" {...form.register('allowance')} /></label>
      {(error || mutation.isError) && <p role="alert">{error || mutation.error?.message}</p>}
      <button type="submit" className="btn p" disabled={mutation.isPending}>Thêm mức lương</button>
    </form>
  </Modal>;
}

type AdvanceForm = { amount: string; fund: 'CASH' | 'BANK'; cashShiftId: string; register: string; note: string };
function AdvanceEditor({ employee, onClose }: { employee: EmployeeDetail; onClose: () => void }) {
  const qc = useQueryClient();
  const actorId = useSession(s => s.session?.employee.id);
  const [pending, setPending] = useState(() => pendingWrites('advance', actorId ?? 0, employee.id).length > 0);
  const [error, setError] = useState('');
  const [confirm, setConfirm] = useState<AdvanceInput | null>(null);
  const [success, setSuccess] = useState('');
  const form = useForm<AdvanceForm>({ defaultValues: { amount: '', fund: 'BANK', cashShiftId: '', register: '', note: '' } });
  const fund = useWatch({ control: form.control, name: 'fund' });
  const mutation = useMutation({
    mutationFn: async (payload: AdvanceInput) => {
      if (!actorId) throw new Error('Vui lòng đăng nhập lại.');
      const entry = beginPendingWrite('advance', actorId, employee.id, payload);
      setPending(true);
      const result = await hrService.createAdvance(employee.id, payload, entry.key);
      completePendingWrite(entry.key);
      return result;
    },
    onSuccess: async (result) => {
      setPending(pendingWrites('advance', actorId ?? 0, employee.id).length > 0);
      setConfirm(null); setSuccess(`Đã lập phiếu ${result.code}.`);
      await Promise.all(['admin-payroll-detail', 'admin-cash-tx', 'admin-funds'].map((key) => qc.invalidateQueries({ queryKey: [key] })));
    },
    onError: (err) => { setConfirm(null); setError(err.message); },
  });
  const submit = form.handleSubmit((value) => {
    const parsed = z.object({ fund: z.enum(['CASH', 'BANK']), amount: z.number().int().positive().safe(), cashShiftId: z.number().int().positive().nullable(), register: z.string().nullable(), note: z.string().trim().min(1) }).safeParse({
      ...value, amount: Number(value.amount), cashShiftId: value.cashShiftId ? Number(value.cashShiftId) : null, register: value.register.trim() || null,
    });
    if (!parsed.success) { setError('Vui lòng nhập số tiền nguyên dương và nội dung tạm ứng.'); return; }
    setError(''); setConfirm(parsed.data);
  });
  return <Modal open title={`Tạm ứng · ${employee.fullName}`} onClose={onClose} loading={mutation.isPending}>
    {pending && <p role="status" className="note y">Có khoản chi đang chờ đối soát. Nhập lại đúng nội dung để thử lại bằng khóa cũ; không lập khoản khác để thay thế.</p>}
    {success ? <p role="status">{success}</p> : <form className="fg" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      <label className="f">Số tiền (đ)<input className="in" type="number" min="1" step="1" {...form.register('amount')} /></label>
      <label className="f">Quỹ<select className="in" {...form.register('fund')}><option value="BANK">Ngân hàng</option><option value="CASH">Tiền mặt</option></select></label>
      {fund === 'CASH' && <><label className="f">Mã ca két (nếu có)<input className="in" type="number" min="1" {...form.register('cashShiftId')} /></label><label className="f">Quầy (nếu có)<input className="in" {...form.register('register')} /></label></>}
      <label className="f">Nội dung<input className="in" {...form.register('note')} /></label>
      {error && <p role="alert">{error} Có thể thử lại an toàn: hệ thống không chi trùng.</p>}
      <button type="submit" className="btn p">Lập phiếu tạm ứng</button>
    </form>}
    <ConfirmDialog open={confirm !== null} title="Xác nhận chi tạm ứng?" description={confirm ? `Ghi phiếu chi ${formatVnd(confirm.amount)} cho ${employee.fullName}.` : ''} confirmLabel="Xác nhận" cancelLabel="Hủy" onCancel={() => setConfirm(null)} onConfirm={() => { if (confirm && !mutation.isPending) mutation.mutate(confirm); }} />
  </Modal>;
}

export function AdminRolesPage() {
  const qc = useQueryClient();
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [busyRoles, setBusyRoles] = useState<number[]>([]);
  const busyRef = useRef(new Set<number>());
  const rolesQuery = useQuery({
    queryKey: ['admin-roles'],
    queryFn: ({ signal }) => adminService.listRoles(signal),
  });
  const permsQuery = useQuery({
    queryKey: ['admin-permissions'],
    queryFn: ({ signal }) => adminService.listPermissions(signal),
  });

  async function updatePermState(roleId: number, roleName: string, currentPerms: { permissionCode: string; requiresPin: boolean }[], permCode: string, state: 'NONE' | 'GRANTED') {
    if (busyRef.current.has(roleId)) return;
    busyRef.current.add(roleId);
    setBusyRoles([...busyRef.current]);
    setError('');
    const filtered = currentPerms.filter((p) => p.permissionCode !== permCode);
    const next = state === 'NONE'
      ? filtered
      : [...filtered, { permissionCode: permCode, requiresPin: false }];
    try {
      const updated = await adminService.updateRole(roleId, { name: roleName, permissions: next });
      qc.setQueryData<AdminRoleRow[]>(['admin-roles'], roles => roles?.map(role => role.id === roleId ? updated : role));
      await qc.invalidateQueries({ queryKey: ['admin-roles'] }, { throwOnError: true });
      setNotice('Đã cập nhật quyền vai trò.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không cập nhật được quyền vai trò.');
      await rolesQuery.refetch();
    } finally {
      busyRef.current.delete(roleId);
      setBusyRoles([...busyRef.current]);
    }
  }

  return (
    <>
      <div className="head"><h1>Phân quyền</h1></div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {error && <p role="alert">{error}</p>}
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
                   const value = !existing || existing.requiresPin ? 'NONE' : 'GRANTED';
                   return (
                     <td key={role.id}>
                       <select
                         aria-label={`${role.code}-${p.code}`}
                         className="in"
                         style={{ minWidth: 96 }}
                         value={value}
                         disabled={busyRoles.includes(role.id)}
                         onChange={(e) => void updatePermState(role.id, role.name, role.permissions, p.code, e.target.value as 'NONE' | 'GRANTED')}
                       >
                         <option value="NONE">Không</option>
                         <option value="GRANTED">Có</option>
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
  const [decision, setDecision] = useState<{ kind: 'leave' | 'swap'; id: number; action: 'approve' | 'reject' } | null>(null);
  const [copyDetails, setCopyDetails] = useState<string[]>([]);
  const [templateEdit, setTemplateEdit] = useState<ShiftTemplateDetail | null>(null);
  const [templateDelete, setTemplateDelete] = useState<ShiftTemplateDetail | null>(null);
  const deleteTemplate = useMutation({
    mutationFn: hrService.deleteTemplate,
    onSuccess: async () => { setTemplateDelete(null); await qc.invalidateQueries({ queryKey: ['admin-shift-templates'] }); },
    onError: () => setTemplateDelete(null),
  });

  const leavesQuery = useQuery({ queryKey: ['admin-leaves'], queryFn: ({ signal }) => hrService.listLeaves(signal) });
  const swapsQuery = useQuery({ queryKey: ['admin-swaps'], queryFn: ({ signal }) => hrService.listSwaps(signal) });
  const copyMutation = useMutation({
    mutationFn: hrService.copyWeek,
    onSuccess: async (result) => {
      setNotice(`Đã chép ${result.copiedCount} ca.`);
      setCopyDetails(result.skipped.map((item) => `${item.employeeName} · ${formatDate(`${item.workDate}T00:00:00+07:00`)} · ${item.templateCode}: ${item.reason}`));
      await qc.invalidateQueries({ queryKey: ['admin-schedule'] });
    },
  });
  const decisionMutation = useMutation({
    mutationFn: async (value: NonNullable<typeof decision>) => {
      if (value.kind === 'leave') await hrService.decideLeave(value.id, value.action);
      else await hrService.decideSwap(value.id, value.action);
    },
    onSuccess: async () => {
      setDecision(null);
      setNotice('Đã xử lý yêu cầu.');
      await Promise.all(['admin-leaves', 'admin-swaps', 'admin-schedule'].map((key) => qc.invalidateQueries({ queryKey: [key] })));
    },
  });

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
          <button type="button" className="btn" disabled={!week || copyMutation.isPending} onClick={() => copyMutation.mutate(week)}>Chép tuần trước</button>
          <button type="button" className="btn p" onClick={() => void adminService.publishSchedule(week).then(() => setNotice('Đã công bố lịch tuần.'))}>
            Công bố tuần
          </button>
        </div>
      </div>
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {copyMutation.isError && <p role="alert">{copyMutation.error.message}</p>}
      {copyDetails.length > 0 && <div className="note"><p>Các ca chưa chép:</p>{copyDetails.map((item, index) => <p key={index}>{item}</p>)}</div>}
      {decisionMutation.isError && <p role="alert">{decisionMutation.error.message}</p>}
      <section className="card">
        <h2>Đơn nghỉ phép chờ duyệt</h2>
        {leavesQuery.isPending ? <Skeleton title="Đang tải đơn nghỉ phép" /> : leavesQuery.isError
          ? <ErrorState description={leavesQuery.error.message} onRetry={() => void leavesQuery.refetch()} />
          : leavesQuery.data.length === 0 ? <EmptyState title="Không có đơn nghỉ phép chờ duyệt" description="Các đơn mới sẽ xuất hiện tại đây." />
          : leavesQuery.data.map((leave) => <div className="row" key={leave.id}>
            <span>{leave.employeeName} · {formatDate(`${leave.fromDate}T00:00:00+07:00`)} – {formatDate(`${leave.toDate}T00:00:00+07:00`)} · {leave.reason || 'Không có lý do'}</span>
            <button type="button" className="btn s" onClick={() => setDecision({ kind: 'leave', id: leave.id, action: 'approve' })}>Duyệt</button>
            <button type="button" className="btn s d" onClick={() => setDecision({ kind: 'leave', id: leave.id, action: 'reject' })}>Từ chối</button>
          </div>)}
      </section>
      <section className="card">
        <h2>Yêu cầu đổi ca chờ duyệt</h2>
        {swapsQuery.isPending ? <Skeleton title="Đang tải yêu cầu đổi ca" /> : swapsQuery.isError
          ? <ErrorState description={swapsQuery.error.message} onRetry={() => void swapsQuery.refetch()} />
          : swapsQuery.data.length === 0 ? <EmptyState title="Không có yêu cầu đổi ca chờ duyệt" description="Các yêu cầu đã được đồng nghiệp chấp nhận sẽ xuất hiện tại đây." />
          : swapsQuery.data.map((swap) => <div className="row" key={swap.id}>
            <span>{swap.requestedByName} → {swap.swapWithName} · {formatDate(`${swap.workDate}T00:00:00+07:00`)} · {swap.templateCode}</span>
            <button type="button" className="btn s" onClick={() => setDecision({ kind: 'swap', id: swap.id, action: 'approve' })}>Duyệt</button>
            <button type="button" className="btn s d" onClick={() => setDecision({ kind: 'swap', id: swap.id, action: 'reject' })}>Từ chối</button>
          </div>)}
      </section>
      <ConfirmDialog open={decision !== null} title={decision?.action === 'reject' ? 'Xác nhận từ chối yêu cầu?' : 'Xác nhận duyệt yêu cầu?'}
        description="Thao tác sẽ cập nhật trạng thái yêu cầu." confirmLabel="Xác nhận" cancelLabel="Hủy"
        onConfirm={() => { if (decision && !decisionMutation.isPending) decisionMutation.mutate(decision); }}
        onCancel={() => setDecision(null)} />
      {(templatesQuery.data ?? []).length > 0 && (
        <div className="row sm">
          {(templatesQuery.data ?? []).map((t) => (
            <span key={t.id} className="b u">{t.code}: {t.startTime}–{t.endTime}
              <button type="button" className="btn s" onClick={() => setTemplateEdit(t as ShiftTemplateDetail)} aria-label={`Sửa mẫu ca ${t.code}`}>Sửa</button>
              <button type="button" className="btn s d" onClick={() => { deleteTemplate.reset(); setTemplateDelete(t as ShiftTemplateDetail); }} aria-label={`Xóa mẫu ca ${t.code}`}>Xóa</button>
            </span>
          ))}
          <span className="b">Nghỉ</span>
        </div>
      )}
      {deleteTemplate.isError && <p role="alert">{deleteTemplate.error.message}</p>}
      {templateEdit && <TemplateEditor template={templateEdit} onClose={() => setTemplateEdit(null)} />}
      <ConfirmDialog open={templateDelete !== null} title="Xác nhận xóa mẫu ca?" description="Mẫu ca sẽ bị xóa nếu chưa được sử dụng." confirmLabel="Xóa" cancelLabel="Hủy" onCancel={() => setTemplateDelete(null)} onConfirm={() => { if (templateDelete && !deleteTemplate.isPending) deleteTemplate.mutate(templateDelete.id); }} />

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
  const [edit, setEdit] = useState<{ id: number; employeeName: string; checkIn: string; checkOut: string | null } | null>(null);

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
            <thead><tr><th>Nhân viên</th><th>Ngày</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
           <tbody>
             {query.data.map((a) => (
               <tr key={a.id}>
                 <td className="b7">{a.employeeName}</td>
                 <td>{a.workDate}</td>
                  <td><span className={`b ${a.status === 'APPROVED' ? 'g' : 'y'}`}>{attendanceStatusLabel(a.status)}</span></td>
                  <td>{a.status !== 'APPROVED' && <button type="button" className="btn s" onClick={() => setEdit(a)}>Sửa công / tăng ca</button>}</td>
               </tr>
             ))}
           </tbody>
         </table>
       </section>}
      {edit && <AttendanceEditor attendance={edit} onClose={() => setEdit(null)} />}
    </>
  );
}

export function AdminPayrollPage() {
  const qc = useQueryClient();
  const [month, setMonth] = useState('2026-12');
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [confirmAction, setConfirmAction] = useState<'FINALIZE' | 'PAY' | null>(null);
  const [notice, setNotice] = useState('');
  const [editPayslip, setEditPayslip] = useState<AdminPayslipRow | null>(null);
  const canEditPayroll = useSession((s) => s.session?.employee.permissions.includes('PAYROLL_FINALIZE') ?? false);
  const payKeyRef = useRef(createIdempotencyKey());
  const [sendOpen, setSendOpen] = useState(false);
  const createPayroll = useMutation({
    mutationFn: (value: string) => adminService.createPayroll(value),
    onSuccess: async (period) => {
      setSelectedId(period.id);
      await qc.invalidateQueries({ queryKey: ['admin-payrolls'] });
    },
  });
  const calculatePayroll = useMutation({
    mutationFn: (id: number) => adminService.calculatePayroll(id),
    onSuccess: async (_, id) => {
      setNotice('Đã tính lương.');
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['admin-payrolls'] }),
        qc.invalidateQueries({ queryKey: ['admin-payroll-detail', id] }),
      ]);
    },
  });
  const sendPayslips = useMutation({ mutationFn: (id: number) => hrService.sendPayslips(id), onSuccess: async (result) => { setSendOpen(false); setNotice(`Đã gửi ${result.sentCount} phiếu lương.`); await qc.invalidateQueries({ queryKey: ['admin-payroll-detail'] }); } });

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
          <button type="button" className="btn p" disabled={!/^\d{4}-(0[1-9]|1[0-2])$/.test(month) || createPayroll.isPending} onClick={() => createPayroll.mutate(month)}>
            {createPayroll.isPending ? 'Đang tạo...' : 'Tạo kỳ lương'}
          </button>
        </div>
      </div>

      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      {createPayroll.isError && <p role="alert" className="bad">{createPayroll.error.message}</p>}
      {calculatePayroll.isError && <p role="alert" className="bad">{calculatePayroll.error.message}</p>}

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
             <p className="b7">Kỳ {detailQuery.data.period.periodMonth.slice(0, 7)} · {payrollStatusLabel(detailQuery.data.period.status)}</p>
             <div className="row">
               {detailQuery.data.period.status === 'DRAFT' && (
                 <>
                    <button type="button" className="btn s" disabled={calculatePayroll.isPending} onClick={() => calculatePayroll.mutate(activeId!)}>
                      {calculatePayroll.isPending ? 'Đang tính...' : 'Tính lương'}
                   </button>
                   <button type="button" className="btn s p" onClick={() => setConfirmAction('FINALIZE')}>Chốt lương</button>
                 </>
               )}
               {detailQuery.data.period.status === 'FINALIZED' && (
                  <button type="button" className="btn s p" onClick={() => setConfirmAction('PAY')}>Trả lương</button>
                )}
               {canEditPayroll && (detailQuery.data.period.status === 'FINALIZED' || detailQuery.data.period.status === 'PAID') && <button type="button" className="btn s" onClick={() => { sendPayslips.reset(); setSendOpen(true); }}>Gửi phiếu lương</button>}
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
                <thead><tr><th>Nhân viên</th><th className="r">Công</th><th className="r">Thực nhận</th><th>Thao tác</th></tr></thead>
               <tbody>
                 {detailQuery.data.payslips.map((s) => (
                   <tr key={s.id}>
                      <td>{s.employeeName} ({s.employeeCode}){(s as typeof s & { sentAt?: string | null }).sentAt && <p>Đã gửi: {formatDateTime((s as typeof s & { sentAt: string }).sentAt)}</p>}</td>
                     <td className="r">{s.workedDays} công</td>
                      <td className="r b7">{formatVnd(s.netPay)}</td>
                      <td>{detailQuery.data.period.status === 'DRAFT' && canEditPayroll && <button type="button" className="btn s" onClick={() => setEditPayslip(s)}>Sửa phiếu lương</button>}</td>
                   </tr>
                 ))}
               </tbody>
             </table>
           </section>
         </>
       ) : (
         <EmptyState title="Chưa có kỳ lương" description="Chọn tháng và bấm Tạo kỳ lương." />
       )}
      {editPayslip && <PayslipEditor payslip={editPayslip} onClose={() => setEditPayslip(null)} />}
      {sendPayslips.isError && <p role="alert">{sendPayslips.error.message}</p>}
      <ConfirmDialog open={sendOpen} title="Gửi phiếu lương?" description="Phiếu lương sẽ được công bố cho nhân viên." confirmLabel="Gửi phiếu lương" cancelLabel="Hủy" onConfirm={() => { if (activeId && !sendPayslips.isPending) sendPayslips.mutate(activeId); }} onCancel={() => setSendOpen(false)} />
      {canEditPayroll && <AdvanceRequests />}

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

function AdvanceRequests() {
  const qc = useQueryClient();
  const [page, setPage] = useState(0);
  const [decision, setDecision] = useState<{ id: number; kind: 'approve' | 'reject' } | null>(null);
  const [reason, setReason] = useState('');
  const [confirmReject, setConfirmReject] = useState(false);
  const keys = useRef<Record<number, string>>({});
  const query = useQuery({ queryKey: ['admin-advance-requests', page], queryFn: ({ signal }) => hrService.listAdvanceRequests(page, signal) });
  const mutation = useMutation({
    mutationFn: (d: { id: number; kind: 'approve' | 'reject' }) => {
      if (d.kind === 'reject') return hrService.rejectAdvanceRequest(d.id, reason.trim());
      keys.current[d.id] ??= createIdempotencyKey();
      return hrService.approveAdvanceRequest(d.id, keys.current[d.id]);
    },
    onSuccess: async (_data, d) => { delete keys.current[d.id]; setDecision(null); setReason(''); await Promise.all([qc.invalidateQueries({ queryKey: ['admin-advance-requests'] }), qc.invalidateQueries({ queryKey: ['admin-payroll-detail'] })]); },
  });
  return <section className="card col"><h2>Yêu cầu tạm ứng</h2>
    {query.isPending ? <Skeleton title="Đang tải yêu cầu tạm ứng" /> : query.isError ? <ErrorState description={query.error.message} onRetry={() => void query.refetch()} /> : !query.data.items.length ? <EmptyState title="Chưa có yêu cầu tạm ứng" description="Yêu cầu của nhân viên sẽ xuất hiện tại đây." /> : query.data.items.map((r) => <div key={r.id} className="card"><p>Nhân viên #{r.employeeId} · {formatVnd(r.amount)} · {r.status === 'PENDING' ? 'Chờ duyệt' : r.status === 'APPROVED' ? 'Đã duyệt' : 'Đã từ chối'}</p><p>{r.reason} · {formatDateTime(r.createdAt)}</p>{r.rejectionReason && <p>Lý do từ chối: {r.rejectionReason}</p>}{r.status === 'PENDING' && <div className="row"><button type="button" className="btn p" onClick={() => { mutation.reset(); setDecision({ id: r.id, kind: 'approve' }); }}>Duyệt</button><button type="button" className="btn d" onClick={() => { mutation.reset(); setReason(''); setDecision({ id: r.id, kind: 'reject' }); }}>Từ chối</button></div>}</div>)}
    {query.data && <div className="row"><button type="button" className="btn s" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Trước</button><button type="button" className="btn s" disabled={(page + 1) * query.data.size >= query.data.total} onClick={() => setPage((p) => p + 1)}>Sau</button></div>}
    {decision?.kind === 'reject' && <Modal open title="Lý do từ chối" onClose={() => { setDecision(null); setConfirmReject(false); }}><label className="f">Lý do<textarea className="in" maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} /></label><button type="button" className="btn d" disabled={!reason.trim() || mutation.isPending} onClick={() => setConfirmReject(true)}>Tiếp tục</button><ConfirmDialog open={confirmReject} title="Từ chối yêu cầu tạm ứng?" description="Quyết định này không thể hoàn tác." confirmLabel="Xác nhận từ chối" cancelLabel="Quay lại" onConfirm={() => { if (!mutation.isPending) mutation.mutate(decision, { onSuccess: () => setConfirmReject(false) }); }} onCancel={() => setConfirmReject(false)} /></Modal>}
    <ConfirmDialog open={decision?.kind === 'approve'} title="Duyệt yêu cầu tạm ứng?" description="Hệ thống sẽ lập phiếu chi từ ngân hàng." confirmLabel="Xác nhận duyệt" cancelLabel="Hủy" onConfirm={() => { if (decision && !mutation.isPending) mutation.mutate(decision); }} onCancel={() => setDecision(null)} />
    {mutation.isError && <p role="alert">{mutation.error.message}</p>}
  </section>;
}

function TemplateEditor({ template, onClose }: { template: ShiftTemplateDetail; onClose: () => void }) {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  const form = useForm<{ code: string; name: string; startTime: string; endTime: string }>({ defaultValues: {
    code: template.code, name: template.name, startTime: template.startTime, endTime: template.endTime,
  } });
  const mutation = useMutation({
    mutationFn: (value: { code: string; name: string; startTime: string; endTime: string }) => hrService.updateTemplate(template.id, { ...value, minStaff: template.minStaff ?? {} }),
    onSuccess: async () => { await Promise.all(['admin-shift-templates', 'admin-schedule'].map((key) => qc.invalidateQueries({ queryKey: [key] }))); onClose(); },
  });
  const submit = form.handleSubmit((value) => {
    const parsed = z.object({ code: z.string().trim().min(1), name: z.string().trim().min(1), startTime: z.string().min(1), endTime: z.string().min(1) }).safeParse(value);
    if (!parsed.success) { setError('Vui lòng nhập đủ thông tin mẫu ca.'); return; }
    setError(''); mutation.mutate(parsed.data);
  });
  return <Modal open title="Sửa mẫu ca" onClose={onClose} loading={mutation.isPending}>
    <form className="fg" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      <label className="f">Mã ca<input className="in" {...form.register('code')} /></label>
      <label className="f">Tên ca<input className="in" {...form.register('name')} /></label>
      <label className="f">Giờ bắt đầu<input className="in" type="time" {...form.register('startTime')} /></label>
      <label className="f">Giờ kết thúc<input className="in" type="time" {...form.register('endTime')} /></label>
      {(error || mutation.isError) && <p role="alert">{error || mutation.error?.message}</p>}
      <button type="submit" className="btn p" disabled={mutation.isPending}>Lưu mẫu ca</button>
    </form>
  </Modal>;
}

function AttendanceEditor({ attendance, onClose }: { attendance: { id: number; employeeName: string; checkIn: string; checkOut: string | null }; onClose: () => void }) {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const form = useForm<{ checkIn: string; checkOut: string; editReason: string; overtimeMinutes: string }>({ defaultValues: { checkIn: '', checkOut: '', editReason: '', overtimeMinutes: '' } });
  const invalidate = () => Promise.all(['admin-attendances', 'admin-payroll-detail'].map((key) => qc.invalidateQueries({ queryKey: [key] })));
  const edit = useMutation({
    mutationFn: (payload: { checkIn: string | null; checkOut: string | null; editReason: string }) => hrService.editAttendance(attendance.id, payload),
    onSuccess: async () => { await invalidate(); onClose(); },
  });
  const overtime = useMutation({
    mutationFn: (minutes: number) => hrService.approveOvertime(attendance.id, minutes),
    onSuccess: async () => { await invalidate(); setNotice('Đã cập nhật tăng ca.'); },
  });
  const submit = form.handleSubmit((value) => {
    if (!z.string().trim().min(1).safeParse(value.editReason).success || (!value.checkIn && !value.checkOut)) { setError('Nhập lý do và ít nhất một giờ cần sửa.'); return; }
    setError(''); edit.mutate({ checkIn: value.checkIn ? `${value.checkIn}:00+07:00` : null, checkOut: value.checkOut ? `${value.checkOut}:00+07:00` : null, editReason: value.editReason.trim() });
  });
  function submitOvertime() {
    const raw = form.getValues('overtimeMinutes');
    const parsed = z.number().int().nonnegative().safe().safeParse(raw === '' ? NaN : Number(raw));
    if (!parsed.success) { setError('Nhập số phút tăng ca nguyên không âm.'); return; }
    setError(''); overtime.mutate(parsed.data);
  }
  return <Modal open title={`Sửa công · ${attendance.employeeName}`} onClose={onClose} loading={edit.isPending || overtime.isPending}>
    <p>Giờ vào hiện tại: {formatDateTime(attendance.checkIn)} · Giờ ra: {attendance.checkOut ? formatDateTime(attendance.checkOut) : 'Chưa chấm ra'}</p>
    <p className="note">Giờ nhập theo múi giờ Việt Nam. Để trống giờ không cần thay đổi.</p>
    <form className="fg" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      <label className="f">Giờ vào mới<input className="in" type="datetime-local" {...form.register('checkIn')} /></label>
      <label className="f">Giờ ra mới<input className="in" type="datetime-local" {...form.register('checkOut')} /></label>
      <label className="f">Lý do sửa công<input className="in" {...form.register('editReason')} /></label>
      <button type="submit" className="btn p" disabled={edit.isPending}>Lưu giờ công</button>
      <label className="f">Phút tăng ca<input className="in" type="number" min="0" step="1" {...form.register('overtimeMinutes')} /></label>
      <button type="button" className="btn" disabled={overtime.isPending} onClick={submitOvertime}>Duyệt tăng ca</button>
      {(error || edit.isError || overtime.isError) && <p role="alert">{error || edit.error?.message || overtime.error?.message}</p>}
      {notice && <p role="status">{notice}</p>}
    </form>
  </Modal>;
}

function PayslipEditor({ payslip, onClose }: { payslip: AdminPayslipRow; onClose: () => void }) {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  const form = useForm<{ bonus: string; incomeTax: string }>({ defaultValues: { bonus: String(payslip.bonus), incomeTax: String(payslip.incomeTax) } });
  const mutation = useMutation({
    mutationFn: (payload: { bonus: number; incomeTax: number }) => hrService.patchPayslip(payslip.id, payload),
    onSuccess: async () => { await Promise.all(['admin-payroll-detail', 'admin-payrolls'].map((key) => qc.invalidateQueries({ queryKey: [key] }))); onClose(); },
  });
  const submit = form.handleSubmit((value) => {
    const amount = z.number().int().nonnegative().safe();
    const parsed = z.object({ bonus: amount, incomeTax: amount }).safeParse({ bonus: value.bonus === '' ? NaN : Number(value.bonus), incomeTax: value.incomeTax === '' ? NaN : Number(value.incomeTax) });
    if (!parsed.success) { setError('Thưởng và thuế phải là số nguyên không âm.'); return; }
    setError(''); mutation.mutate(parsed.data);
  });
  return <Modal open title={`Sửa phiếu lương · ${payslip.employeeName}`} onClose={onClose} loading={mutation.isPending}>
    <form className="fg" onSubmit={(event) => { event.preventDefault(); void submit(); }}>
      <label className="f">Thưởng (đ)<input className="in" type="number" min="0" step="1" {...form.register('bonus')} /></label>
      <label className="f">Thuế TNCN (đ)<input className="in" type="number" min="0" step="1" {...form.register('incomeTax')} /></label>
      {(error || mutation.isError) && <p role="alert">{error || mutation.error?.message}</p>}
      <button type="submit" className="btn p" disabled={mutation.isPending}>Lưu phiếu lương</button>
    </form>
  </Modal>;
}
