import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, EmptyState, ErrorState, Input, Modal, Skeleton, Tabs, Toast } from '../../components/ui';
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
    <div className="mx-auto flex w-full max-w-[480px] flex-col gap-4">
      <div className="sb">
        <h1 style={{ fontSize: 25 }}>Ca làm & Phiếu lương của tôi</h1>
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
                <span className={`b ${a.status === 'APPROVED' ? 'g' : 'y'}`}>{a.status}</span>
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
    </div>
  );
}
