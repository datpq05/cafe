import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, Skeleton, Tabs, Toast } from '../../components/ui';
import { meService } from '../../services/me.service';
import { formatDateTime } from '../../utils/datetime';
import { formatVnd } from '../../utils/money';

export function MyShiftPage() {
  const qc = useQueryClient();
  const [tab, setTab] = useState<'attendance' | 'schedule' | 'payslips'>('attendance');
  const [leaveOpen, setLeaveOpen] = useState(false);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [leaveKind, setLeaveKind] = useState<'PAID' | 'UNPAID' | 'SICK'>('PAID');
  const [leaveReason, setLeaveReason] = useState('');
  const [swapAssignmentId, setSwapAssignmentId] = useState<number | null>(null);
  const [swapReason, setSwapReason] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [notice, setNotice] = useState('');

  const attendanceQuery = useQuery({
    queryKey: ['me-attendances'],
    queryFn: ({ signal }) => meService.attendances(signal),
  });
  const scheduleQuery = useQuery({
    queryKey: ['me-schedule'],
    queryFn: ({ signal }) => meService.schedule(undefined, signal),
  });
  const payslipsQuery = useQuery({
    queryKey: ['me-payslips'],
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
    <main className="mx-auto grid max-w-3xl gap-4 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="font-serif text-2xl font-bold">Ca làm & Phiếu lương của tôi</h1>
        <div className="flex gap-2">
          {!openAttendance ? (
            <Button size="sm" variant="primary" onClick={() => void handleClockIn()}>Chấm vào</Button>
          ) : (
            <Button size="sm" variant="secondary" onClick={() => void handleClockOut()}>Chấm ra</Button>
          )}
          <Button size="sm" variant="ghost" onClick={() => setLeaveOpen(true)}>Xin nghỉ phép</Button>
        </div>
      </div>

      <Tabs
        activeId={tab}
        onChange={(v) => setTab(v as 'attendance' | 'schedule' | 'payslips')}
        items={[
          { id: 'attendance', label: 'Chấm công' },
          { id: 'schedule', label: 'Lịch ca' },
          { id: 'payslips', label: 'Phiếu lương' },
        ]}
      />

      {errorMsg && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{errorMsg}</p>}
      {notice && <Toast variant="success" message={notice} onClose={() => setNotice('')} />}

      {tab === 'attendance' && (
        attendanceQuery.isPending ? <Skeleton title="Đang tải chấm công" /> :
        attendanceQuery.isError ? <ErrorState description={attendanceQuery.error.message} onRetry={() => void attendanceQuery.refetch()} /> :
        !attendanceQuery.data.length ? <EmptyState title="Chưa có bản ghi chấm công" description="Bấm Chấm vào khi bắt đầu ca làm." /> :
        <div className="grid gap-2">
          {attendanceQuery.data.map((a) => (
            <Card key={a.id}>
              <div className="flex items-center justify-between text-sm">
                <div>
                  <p className="font-semibold">Ngày {a.workDate}</p>
                  <p className="text-xs text-[var(--color-muted)]">
                    Vào: {formatDateTime(a.checkIn)} {a.checkOut ? `· Ra: ${formatDateTime(a.checkOut)}` : ''}
                  </p>
                </div>
                <Badge variant={a.status === 'APPROVED' ? 'success' : 'warning'}>{a.status}</Badge>
              </div>
            </Card>
          ))}
        </div>
      )}

      {tab === 'schedule' && (
        scheduleQuery.isPending ? <Skeleton title="Đang tải lịch ca" /> :
        scheduleQuery.isError ? <ErrorState description={scheduleQuery.error.message} onRetry={() => void scheduleQuery.refetch()} /> :
        !scheduleQuery.data.length ? <EmptyState title="Chưa có lịch ca công bố" description="Lịch ca mới sau khi quản lý công bố sẽ hiện ở đây." /> :
        <div className="grid gap-2">
          {scheduleQuery.data.map((s) => (
            <Card key={s.id}>
              <div className="flex items-center justify-between text-sm">
                <div>
                  <p className="font-semibold">{s.templateName} ({s.workDate})</p>
                  <p className="text-xs text-[var(--color-muted)]">
                    {formatDateTime(s.startsAt)} → {formatDateTime(s.endsAt)}
                  </p>
                </div>
                <Button size="sm" variant="secondary" onClick={() => setSwapAssignmentId(s.id)}>
                  Xin đổi ca
                </Button>
              </div>
            </Card>
          ))}
        </div>
      )}

      {tab === 'payslips' && (
        payslipsQuery.isPending ? <Skeleton title="Đang tải phiếu lương" /> :
        payslipsQuery.isError ? <ErrorState description={payslipsQuery.error.message} onRetry={() => void payslipsQuery.refetch()} /> :
        !payslipsQuery.data.length ? <EmptyState title="Chưa có phiếu lương" description="Phiếu lương sẽ hiển thị khi kỳ lương được tạo." /> :
        <div className="grid gap-3">
          {payslipsQuery.data.map((p) => (
            <Card key={p.id}>
              <div className="flex items-center justify-between gap-2 text-sm">
                <div>
                  <p className="font-bold">Tháng {p.periodMonth.slice(0, 7)}</p>
                  <p className="text-xs text-[var(--color-muted)]">
                    Công: {p.workedDays} ngày ({p.workedHours} giờ) · {p.periodStatus}
                  </p>
                  <p className="font-semibold">Thực nhận: {formatVnd(p.netPay)}</p>
                </div>
                {p.confirmedAt ? (
                  <Badge variant="success">Đã xác nhận</Badge>
                ) : p.periodStatus === 'FINALIZED' || p.periodStatus === 'PAID' ? (
                  <Button size="sm" variant="primary" onClick={() => void handleConfirmPayslip(p.id)}>
                    Xác nhận phiếu lương
                  </Button>
                ) : (
                  <Badge variant="neutral">Đang tính</Badge>
                )}
              </div>
            </Card>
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
            <label className="grid gap-1 text-sm font-medium">
              Loại nghỉ
              <select
                className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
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
    </main>
  );
}
