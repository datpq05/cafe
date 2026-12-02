import { useState } from 'react';
import { useNavigate } from 'react-router';
import { Checkbox, MoneyInput } from '../../components/ui';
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
    <div className="col" style={{ maxWidth: 480, width: '100%', margin: '0 auto' }}>
      <h1>Mở ca két</h1>
      <section className="card col">
        <label className="f">Quầy thu ngân
          <input className="in" value={register} onChange={(e) => setRegister(e.target.value)} />
        </label>
        <MoneyInput label="Tiền đầu ca" value={openingCash} onChange={setOpeningCash} onValidityChange={setValidCash} />
        <Checkbox label="Đồng thời chấm công vào ca" checked={clockIn} onChange={(e) => setClockIn(e.target.checked)} />
        {errorMsg && <p role="alert" className="bad">{errorMsg}</p>}
        <button type="button" className="btn p" disabled={!validCash || submitting} onClick={() => void handleSubmit()}>
          {submitting ? 'Đang mở ca...' : 'Xác nhận mở ca'}
        </button>
      </section>
    </div>
  );
}
