import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Button, ConfirmDialog, EmptyState, ErrorState, Input, Modal, MoneyInput, Skeleton, Tabs, Toast } from '../../components/ui';
import { meService } from '../../services/me.service';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';
import { attendanceStatusLabel, swapStatusLabel } from '../../utils/labels';
import { useSession } from '../../stores/session';

const passwordSchema = z.object({
  currentPassword: z.string().min(1, 'Nhập mật khẩu hiện tại.'),
  newPassword: z.string().min(8, 'Mật khẩu tối thiểu 8 ký tự.'),
});
const pinSchema = z.object({ pin: z.string().regex(/^\d{4,6}$/, 'PIN phải gồm 4 đến 6 chữ số.') });

export function MyShiftPage() {
  const employeeId = useSession(s => s.session?.employee.id);
  return <MyShiftContent key={employeeId ?? 'guest'} />;
}

function MyShiftContent() {
  const employeeId = useSession(s => s.session?.employee.id);
  const qc = useQueryClient();
  const [tab, setTab] = useState<'attendance' | 'schedule' | 'payslips'>('attendance');
  const [leaveOpen, setLeaveOpen] = useState(false);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [leaveKind, setLeaveKind] = useState<'PAID' | 'UNPAID' | 'SICK'>('PAID');
  const [leaveReason, setLeaveReason] = useState('');
  const [swapAssignmentId, setSwapAssignmentId] = useState<number | null>(null);
  const [swapReason, setSwapReason] = useState('');
  const [swapDecision, setSwapDecision] = useState<{ id: number; action: 'decline' | 'cancel' } | null>(null);
  const [errorMsg, setErrorMsg] = useState('');
  const [notice, setNotice] = useState('');
  const [advanceOpen, setAdvanceOpen] = useState(false);
  const [advanceAmount, setAdvanceAmount] = useState(0);
  const [advanceValid, setAdvanceValid] = useState(false);
  const [advanceReason, setAdvanceReason] = useState('');
  const [advancePage, setAdvancePage] = useState(0);
  const advances = useQuery({ queryKey: ['me-advance-requests', employeeId, advancePage], queryFn: ({ signal }) => meService.advanceRequests(advancePage, signal), enabled: !!employeeId });
  const requestAdvance = useMutation({
    mutationFn: () => meService.createAdvanceRequest({ amount: advanceAmount, reason: advanceReason.trim() }),
    onSuccess: async () => { setAdvanceOpen(false); setAdvanceAmount(0); setAdvanceReason(''); setNotice('Đã gửi yêu cầu tạm ứng.'); await qc.invalidateQueries({ queryKey: ['me-advance-requests'] }); },
  });
  const [security, setSecurity] = useState<'password' | 'pin' | null>(null);
  const passwordForm = useForm<z.infer<typeof passwordSchema>>({ resolver: zodResolver(passwordSchema), defaultValues: { currentPassword: '', newPassword: '' } });
  const pinForm = useForm<z.infer<typeof pinSchema>>({ resolver: zodResolver(pinSchema), defaultValues: { pin: '' } });
  const securityMutation = useMutation({
    mutationFn: (data: { kind: 'password'; currentPassword: string; newPassword: string } | { kind: 'pin'; pin: string }) =>
      data.kind === 'password' ? meService.changePassword({ currentPassword: data.currentPassword, newPassword: data.newPassword }) : meService.setPin(data.pin),
    onSuccess: () => {
      passwordForm.reset();
      pinForm.reset();
      setSecurity(null);
      setNotice('Đã cập nhật thông tin bảo mật.');
    },
  });

  const attendanceQuery = useQuery({
    queryKey: ['me-attendances', employeeId],
    enabled: !!employeeId,
    queryFn: ({ signal }) => meService.attendances(signal),
  });
  const scheduleQuery = useQuery({
    queryKey: ['me-schedule', employeeId],
    enabled: !!employeeId,
    queryFn: ({ signal }) => meService.schedule(undefined, signal),
  });
  const swapsQuery = useQuery({ queryKey: ['me-swaps', employeeId], queryFn: ({ signal }) => meService.swaps(signal), retry: false, enabled: !!employeeId });
  const swapMutation = useMutation({
    mutationFn: ({ id, action }: { id: number; action: 'accept' | 'decline' | 'cancel' }) => meService.respondToSwap(id, action),
    onSuccess: () => { setSwapDecision(null); setNotice('Đã cập nhật yêu cầu đổi ca.'); },
    onError: (error) => { setSwapDecision(null); setErrorMsg(error.message); },
    onSettled: async () => { await Promise.all([qc.invalidateQueries({ queryKey: ['me-swaps'] }), qc.invalidateQueries({ queryKey: ['me-schedule'] })]); },
  });
  const payslipsQuery = useQuery({
    queryKey: ['me-payslips', employeeId],
    enabled: !!employeeId,
    queryFn: ({ signal }) => meService.payslips(signal),
  });

  const openAttendance = (attendanceQuery.data ?? []).find((a) => !a.checkOut);

  async function handleClockIn() {
    setErrorMsg('');
    try {
      await meService.checkIn();
      setNotice('Đã chấm vào ca.');
      await qc.invalidateQueries({ queryKey: ['me-attendances'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Chấm vào thất bại.');
    }
  }

  async function handleClockOut() {
    setErrorMsg('');
    try {
      await meService.checkOut();
      setNotice('Đã chấm ra ca.');
      await qc.invalidateQueries({ queryKey: ['me-attendances'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Chấm ra thất bại.');
    }
  }

  async function handleSubmitLeave() {
    if (!fromDate || !toDate) return;
    setErrorMsg('');
    try {
      await meService.createLeave({ fromDate, toDate, kind: leaveKind, reason: leaveReason.trim() || undefined });
      setLeaveOpen(false);
      setLeaveReason('');
      setNotice('Đã gửi đơn nghỉ phép.');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không gửi được đơn nghỉ.');
    }
  }

  async function handleSubmitSwap() {
    if (!swapAssignmentId) return;
    setErrorMsg('');
    try {
      await meService.createSwap({ assignmentId: swapAssignmentId, reason: swapReason.trim() || undefined });
      setSwapAssignmentId(null);
      setSwapReason('');
      setNotice('Đã gửi yêu cầu đổi ca.');
      await qc.invalidateQueries({ queryKey: ['me-swaps'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không gửi được yêu cầu đổi ca.');
    }
  }

  async function handleConfirmPayslip(id: number) {
    setErrorMsg('');
    try {
      await meService.confirmPayslip(id);
      setNotice('Đã xác nhận phiếu lương.');
      await qc.invalidateQueries({ queryKey: ['me-payslips'] });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không xác nhận được phiếu lương.');
    }
  }

  return (
    <div className="mx-auto flex w-full max-w-[480px] flex-col gap-4">
      <div className="sb">
        <h1 style={{ fontSize: 25 }}>Ca làm & Phiếu lương của tôi</h1>
      </div>
      <div className="row">
        <button type="button" className="btn s" onClick={() => { securityMutation.reset(); setSecurity('password'); }}>Đổi mật khẩu</button>
        <button type="button" className="btn s" onClick={() => { securityMutation.reset(); setSecurity('pin'); }}>Đặt PIN</button>
        <button type="button" className="btn s" onClick={() => { requestAdvance.reset(); setAdvanceOpen(true); }}>Xin tạm ứng</button>
      </div>

      <section className="card col" style={{ background: 'var(--color-dark)', color: 'var(--color-text-on-dark)', borderRadius: 22, padding: 22 }}>
        <span>{openAttendance ? 'Đang trong ca làm' : 'Chưa chấm vào ca'}</span>
        <div className="row">
          {!openAttendance ? (
            <button type="button" className="btn" style={{ color: 'var(--color-dark)' }} onClick={() => void handleClockIn()}>Chấm vào</button>
          ) : (
            <button type="button" className="btn" style={{ color: 'var(--color-dark)' }} onClick={() => void handleClockOut()}>Chấm ra</button>
          )}
          <button type="button" className="btn" style={{ color: 'var(--color-dark)' }} onClick={() => setLeaveOpen(true)}>Xin nghỉ phép</button>
        </div>
      </section>

      <Tabs
        activeId={tab}
        onChange={(v) => setTab(v as 'attendance' | 'schedule' | 'payslips')}
        items={[
          { id: 'attendance', label: 'Chấm công' },
          { id: 'schedule', label: 'Lịch ca' },
          { id: 'payslips', label: 'Phiếu lương' },
        ]}
      />

      {errorMsg && <p role="alert" className="bad b7">{errorMsg}</p>}
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}
      <section className="card col">
        <h2>Yêu cầu đổi ca của tôi</h2>
        {swapsQuery.isPending ? <Skeleton title="Đang tải yêu cầu đổi ca" /> : swapsQuery.isError ? <div role="status"><p>Không tải được yêu cầu đổi ca: {swapsQuery.error.message}</p><button type="button" className="btn" onClick={() => void swapsQuery.refetch()}>Thử lại</button></div> : !swapsQuery.data.length ? <EmptyState title="Chưa có yêu cầu đổi ca" description="Yêu cầu đổi ca của bạn sẽ xuất hiện tại đây." /> : swapsQuery.data.map((swap) => (
          <div key={swap.id} className="card col">
            <p><b>{swap.templateCode ?? 'Ca làm'}</b> · {swapStatusLabel(swap.status)}</p>
            <p>{formatDateTime(swap.startsAt)} → {formatDateTime(swap.endsAt)}</p>
            <p>{swap.requestedByName} → {swap.swapWithName ?? 'Chưa chỉ định'}</p>
            <div className="row">
              {swap.canAccept && <button type="button" className="btn p" disabled={swapMutation.isPending} onClick={() => { setErrorMsg(''); swapMutation.mutate({ id: swap.id, action: 'accept' }); }}>Đồng ý</button>}
              {swap.canDecline && <button type="button" className="btn d" disabled={swapMutation.isPending} onClick={() => { setErrorMsg(''); setSwapDecision({ id: swap.id, action: 'decline' }); }}>Từ chối</button>}
              {swap.canCancel && <button type="button" className="btn" disabled={swapMutation.isPending} onClick={() => { setErrorMsg(''); setSwapDecision({ id: swap.id, action: 'cancel' }); }}>Hủy yêu cầu</button>}
            </div>
          </div>
        ))}
      </section>
      <ConfirmDialog open={swapDecision !== null} title={swapDecision?.action === 'decline' ? 'Từ chối đổi ca?' : 'Hủy yêu cầu đổi ca?'} description="Vui lòng xác nhận thao tác." confirmLabel="Xác nhận" cancelLabel="Quay lại" loading={swapMutation.isPending} onCancel={() => setSwapDecision(null)} onConfirm={() => { if (swapDecision && !swapMutation.isPending) swapMutation.mutate(swapDecision); }} />
      <section className="card col"><h2>Yêu cầu tạm ứng của tôi</h2>
        {advances.isPending ? <Skeleton title="Đang tải yêu cầu tạm ứng" /> : advances.isError ? <ErrorState description={advances.error.message} onRetry={() => void advances.refetch()} /> : !advances.data.items.length ? <EmptyState title="Chưa có yêu cầu tạm ứng" description="Yêu cầu của bạn sẽ xuất hiện tại đây." /> : advances.data.items.map((item) => <div key={item.id}><b>{formatVnd(item.amount)}</b> · {item.status === 'PENDING' ? 'Chờ duyệt' : item.status === 'APPROVED' ? 'Đã duyệt' : 'Đã từ chối'}<p>{item.reason} · {formatDateTime(item.createdAt)}</p>{item.rejectionReason && <p>Lý do từ chối: {item.rejectionReason}</p>}</div>)}
        {advances.data && <div className="row"><button type="button" className="btn s" disabled={advancePage === 0} onClick={() => setAdvancePage((p) => p - 1)}>Trước</button><button type="button" className="btn s" disabled={(advancePage + 1) * advances.data.size >= advances.data.total} onClick={() => setAdvancePage((p) => p + 1)}>Sau</button></div>}
      </section>
      {advanceOpen && <Modal open title="Xin tạm ứng" onClose={() => setAdvanceOpen(false)}><div className="col g6">
        <MoneyInput label="Số tiền tạm ứng" value={advanceAmount} minValue={1} onChange={setAdvanceAmount} onValidityChange={setAdvanceValid} />
        <label className="f">Lý do<textarea className="in" maxLength={500} value={advanceReason} onChange={(e) => setAdvanceReason(e.target.value)} /></label>
        {requestAdvance.isError && <p role="alert">{requestAdvance.error.message}</p>}
        <button type="button" className="btn p" disabled={!advanceValid || !advanceReason.trim() || requestAdvance.isPending} onClick={() => requestAdvance.mutate()}>Gửi yêu cầu</button>
      </div></Modal>}

      {tab === 'attendance' && (
        attendanceQuery.isPending ? <Skeleton title="Đang tải chấm công" /> :
        attendanceQuery.isError ? <ErrorState description={attendanceQuery.error.message} onRetry={() => void attendanceQuery.refetch()} /> :
        !attendanceQuery.data.length ? <EmptyState title="Chưa có bản ghi chấm công" description="Bấm Chấm vào khi bắt đầu ca làm." /> :
        <div className="col g6">
          {attendanceQuery.data.map((a) => (
            <section key={a.id} className="card">
              <div className="sb">
                <div>
                  <p className="b7">Ngày {a.workDate}</p>
                  <p className="sm mut">
                    Vào: {formatDateTime(a.checkIn)} {a.checkOut ? `· Ra: ${formatDateTime(a.checkOut)}` : ''}
                  </p>
                </div>
                <span className={`b ${a.status === 'APPROVED' ? 'g' : 'y'}`}>{attendanceStatusLabel(a.status)}</span>
              </div>
            </section>
          ))}
        </div>
      )}

      {tab === 'schedule' && (
        scheduleQuery.isPending ? <Skeleton title="Đang tải lịch ca" /> :
        scheduleQuery.isError ? <ErrorState description={scheduleQuery.error.message} onRetry={() => void scheduleQuery.refetch()} /> :
        !scheduleQuery.data.length ? <EmptyState title="Chưa có lịch ca công bố" description="Lịch ca mới sau khi quản lý công bố sẽ hiện ở đây." /> :
        <div className="col g6">
          {scheduleQuery.data.map((s) => (
            <section key={s.id} className="card">
              <div className="sb">
                <div>
                  <p className="b7">{s.templateName} ({s.workDate})</p>
                  <p className="sm mut">
                    {formatDateTime(s.startsAt)} → {formatDateTime(s.endsAt)}
                  </p>
                </div>
                <button type="button" className="btn s" onClick={() => setSwapAssignmentId(s.id)}>
                  Xin đổi ca
                </button>
              </div>
            </section>
          ))}
        </div>
      )}

      {tab === 'payslips' && (
        payslipsQuery.isPending ? <Skeleton title="Đang tải phiếu lương" /> :
        payslipsQuery.isError ? <ErrorState description={payslipsQuery.error.message} onRetry={() => void payslipsQuery.refetch()} /> :
        !payslipsQuery.data.length ? <EmptyState title="Chưa có phiếu lương" description="Phiếu lương sẽ hiển thị khi kỳ lương được tạo." /> :
        <div className="col g6">
          {payslipsQuery.data.map((p) => (
            <section key={p.id} className="card">
              <div className="sb">
                <div>
                  <p className="b7">Tháng {p.periodMonth.slice(0, 7)}</p>
                  <p className="sm mut">
                    Công: {p.workedDays} ngày ({p.workedHours} giờ) · {p.periodStatus}
                  </p>
                  <p className="b7">Thực nhận: {formatVnd(p.netPay)}</p>
                </div>
                {p.confirmedAt ? (
                  <span className="b g">Đã xác nhận</span>
                ) : p.periodStatus === 'FINALIZED' || p.periodStatus === 'PAID' ? (
                  <button type="button" className="btn s p" onClick={() => void handleConfirmPayslip(p.id)}>
                    Xác nhận phiếu lương
                  </button>
                ) : (
                  <span className="b">Đang tính</span>
                )}
              </div>
            </section>
          ))}
        </div>
      )}

      {leaveOpen && (
        <Modal
          open
          title="Đơn xin nghỉ phép"
          onClose={() => setLeaveOpen(false)}
          footer={<Button variant="primary" disabled={!fromDate || !toDate} onClick={() => void handleSubmitLeave()}>Gửi đơn</Button>}
        >
          <div className="grid gap-3">
            <Input label="Từ ngày" type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
            <Input label="Đến ngày" type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} />
            <label className="f">
              Loại nghỉ
              <select
                className="in"
                value={leaveKind}
                onChange={(e) => setLeaveKind(e.target.value as 'PAID' | 'UNPAID' | 'SICK')}
              >
                <option value="PAID">Nghỉ phép có lương</option>
                <option value="UNPAID">Nghỉ không lương</option>
                <option value="SICK">Nghỉ ốm</option>
              </select>
            </label>
            <Input label="Lý do" value={leaveReason} onChange={(e) => setLeaveReason(e.target.value)} />
          </div>
        </Modal>
      )}

      {swapAssignmentId !== null && (
        <Modal
          open
          title="Xin đổi ca"
          onClose={() => setSwapAssignmentId(null)}
          footer={<Button variant="primary" onClick={() => void handleSubmitSwap()}>Gửi yêu cầu</Button>}
        >
          <Input label="Lý do đổi ca" value={swapReason} onChange={(e) => setSwapReason(e.target.value)} />
        </Modal>
      )}
      {security && (
        <Modal open title={security === 'password' ? 'Đổi mật khẩu' : 'Đặt PIN'}
          onClose={() => { setSecurity(null); passwordForm.reset(); pinForm.reset(); securityMutation.reset(); }}>
          {security === 'password' ? (
            <form className="col g6" onSubmit={(event) => void passwordForm.handleSubmit((values) => securityMutation.mutate({ kind: 'password', ...values }))(event)}>
              <label className="f">Mật khẩu hiện tại<input className="in" type="password" autoComplete="current-password" {...passwordForm.register('currentPassword')} /></label>
              {passwordForm.formState.errors.currentPassword && <p role="alert">{passwordForm.formState.errors.currentPassword.message}</p>}
              <label className="f">Mật khẩu mới<input className="in" type="password" autoComplete="new-password" {...passwordForm.register('newPassword')} /></label>
              {passwordForm.formState.errors.newPassword && <p role="alert">{passwordForm.formState.errors.newPassword.message}</p>}
              <button className="btn p" type="submit" disabled={securityMutation.isPending}>Lưu mật khẩu</button>
            </form>
          ) : (
            <form className="col g6" onSubmit={(event) => void pinForm.handleSubmit((values) => securityMutation.mutate({ kind: 'pin', ...values }))(event)}>
              <label className="f">PIN mới<input className="in" type="password" inputMode="numeric" autoComplete="off" {...pinForm.register('pin')} /></label>
              {pinForm.formState.errors.pin && <p role="alert">{pinForm.formState.errors.pin.message}</p>}
              <button className="btn p" type="submit" disabled={securityMutation.isPending}>Lưu PIN</button>
            </form>
          )}
          {securityMutation.isError && <p role="alert">{securityMutation.error.message}</p>}
        </Modal>
      )}
    </div>
  );
}
