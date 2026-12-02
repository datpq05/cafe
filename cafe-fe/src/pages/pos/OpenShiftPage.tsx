import { useState } from 'react';
import { useNavigate } from 'react-router';
import { Button, Card, Checkbox, Input, MoneyInput } from '../../components/ui';
import { posService } from '../../services/pos.service';

export function OpenShiftPage() {
  const navigate = useNavigate();
  const [register, setRegister] = useState('POS-1');
  const [openingCash, setOpeningCash] = useState(500_000);
  const [validCash, setValidCash] = useState(true);
  const [clockIn, setClockIn] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  async function handleSubmit() {
    if (!validCash) return;
    setSubmitting(true);
    setErrorMsg('');
    try {
      await posService.openCashShift({
        register: register.trim() || 'POS-1',
        openingCash,
        clockIn,
      });
      void navigate('/pos', { replace: true });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Không mở được ca két.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <h1 className="font-serif text-2xl font-bold">Mở ca két</h1>
      <Card>
        <div className="grid gap-3">
          <Input label="Quầy thu ngân" value={register} onChange={(e) => setRegister(e.target.value)} />
          <MoneyInput label="Tiền đầu ca" value={openingCash} onChange={setOpeningCash} onValidityChange={setValidCash} />
          <Checkbox label="Đồng thời chấm công vào ca" checked={clockIn} onChange={(e) => setClockIn(e.target.checked)} />
          {errorMsg && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{errorMsg}</p>}
          <Button variant="primary" disabled={!validCash || submitting} onClick={() => void handleSubmit()}>
            {submitting ? 'Đang mở ca...' : 'Xác nhận mở ca'}
          </Button>
        </div>
      </Card>
    </main>
  );
}
