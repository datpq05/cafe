import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MoneyInput } from './MoneyInput';

function MoneyHarness({
  initial = 0,
  minValue,
  maxValue,
  onChangeSpy,
}: {
  initial?: number;
  minValue?: number;
  maxValue?: number;
  onChangeSpy: (val: number) => void;
}) {
  const [value, setValue] = useState(initial);
  return (
    <MoneyInput
      label="Tiền mặt nhận"
      value={value}
      minValue={minValue}
      maxValue={maxValue}
      onChange={(next) => {
        onChangeSpy(next);
        setValue(next);
      }}
    />
  );
}

describe('MoneyInput validation', () => {
  it('blocks native form submission until the out-of-range draft is corrected', async () => {
    const user = userEvent.setup();
    const submit = vi.fn((event: React.FormEvent) => event.preventDefault());
    const changed = vi.fn();
    const validity = vi.fn();
    function Form() {
      const [value, setValue] = useState(0);
      return (
        <form onSubmit={submit}>
          <MoneyInput label="Số tiền" value={value} maxValue={9000} onValidityChange={validity}
            onChange={(amount) => { changed(amount); setValue(amount); }} />
          <button type="submit">Xác nhận</button>
        </form>
      );
    }
    render(<Form />);
    const input = screen.getByRole<HTMLInputElement>('textbox');
    const button = screen.getByRole('button', { name: 'Xác nhận' });
    await user.type(input, '60001');
    expect(input.value).toBe('60001');
    expect(changed).toHaveBeenLastCalledWith(6000);
    expect(input.validationMessage).toContain('tối đa');
    expect(validity).toHaveBeenLastCalledWith(false);
    await user.click(button);
    expect(submit).not.toHaveBeenCalled();

    await user.click(input);
    await user.keyboard('{End}{Backspace}');
    expect(input.value).toBe('6000');
    expect(input.validationMessage).toBe('');
    expect(validity).toHaveBeenLastCalledWith(true);
    await user.click(button);
    expect(submit).toHaveBeenCalledOnce();
  });

  it.each(['12,5', '12.5', '-125'])('blocks the malformed typed amount %s until corrected', async (text) => {
    const user = userEvent.setup();
    const changed = vi.fn();
    render(<MoneyHarness onChangeSpy={changed} />);
    const input = screen.getByRole<HTMLInputElement>('textbox');
    await user.type(input, text);
    await user.tab();
    expect(changed).not.toHaveBeenCalledWith(125);
    expect(screen.getByRole('alert').textContent).toContain('số nguyên');
    await user.click(input);
    await user.keyboard('{Control>}a{/Control}30');
    expect(input.value).toBe('30');
    expect(changed).toHaveBeenLastCalledWith(30);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('backspaces to an empty draft and reports zero when allowed', async () => {
    const user = userEvent.setup();
    const changed = vi.fn();
    render(<MoneyHarness initial={35} onChangeSpy={changed} />);
    const input = screen.getByRole<HTMLInputElement>('textbox');
    await user.click(input);
    await user.keyboard('{End}{Backspace}{Backspace}');
    expect(input.value).toBe('');
    expect(changed).toHaveBeenLastCalledWith(0);
  });

  it('allows intermediate digits but only emits amounts within bounds', async () => {
    const user = userEvent.setup();
    const changed = vi.fn();
    render(<MoneyHarness minValue={5000} maxValue={9000} onChangeSpy={changed} />);
    const input = screen.getByRole<HTMLInputElement>('textbox');
    await user.type(input, '4000');
    await user.tab();
    expect(input.value).toBe('4000');
    expect(screen.getByRole('alert').textContent).toContain('tối thiểu');
    expect(changed).not.toHaveBeenCalled();
    await user.clear(input);
    await user.type(input, '6000');
    expect(changed.mock.calls).toEqual([[6000]]);
    expect(screen.queryByRole('alert')).toBeNull();
    await user.keyboard('1');
    await user.tab();
    expect(input.value).toBe('60001');
    expect(screen.getByRole('alert').textContent).toContain('tối đa');
    expect(changed.mock.calls).toEqual([[6000]]);
  });

  it('accepts valid non-negative integer input', async () => {
    const user = userEvent.setup();
    const onChangeSpy = vi.fn();

    render(<MoneyHarness onChangeSpy={onChangeSpy} />);

    const input = screen.getByLabelText('Tiền mặt nhận') as HTMLInputElement;
    await user.click(input);
    await user.paste('45000');

    expect(onChangeSpy).toHaveBeenCalledWith(45000);
    expect(input.value).toBe('45000');
  });

  it('rejects pasted decimal, negative, and non-numeric strings without stripping characters', async () => {
    const user = userEvent.setup();
    const onChangeSpy = vi.fn();

    render(<MoneyHarness initial={10000} onChangeSpy={onChangeSpy} />);

    const input = screen.getByLabelText('Tiền mặt nhận') as HTMLInputElement;

    for (const badInput of ['12,5', '1.5', '-500', '500abc', '1\n2', '9007199254740992']) {
      await user.click(input);
      input.setSelectionRange(0, input.value.length);
      await user.paste(badInput);

      expect(onChangeSpy).not.toHaveBeenCalled();
      expect(input.value).toBe('10000');
      expect(screen.getByRole('alert')).toBeTruthy();
    }
  });

  it('rejects values exceeding maxValue or below minValue before calling onChange', async () => {
    const user = userEvent.setup();
    const onChangeSpy = vi.fn();

    render(<MoneyHarness initial={10000} minValue={5000} maxValue={50000} onChangeSpy={onChangeSpy} />);

    const input = screen.getByLabelText('Tiền mặt nhận') as HTMLInputElement;

    await user.click(input);
    input.setSelectionRange(0, input.value.length);
    await user.paste('4999');
    expect(onChangeSpy).not.toHaveBeenCalled();
    expect(input.value).toBe('10000');

    await user.click(input);
    input.setSelectionRange(0, input.value.length);
    await user.paste('60000');
    expect(onChangeSpy).not.toHaveBeenCalled();
    expect(input.value).toBe('10000');
    expect(screen.getByRole('alert').textContent).toContain('tối đa');
  });

  it('throws RangeError when minValue or maxValue are not safe non-negative integers', () => {
    expect(() =>
      render(<MoneyInput label="Tiền" value={0} maxValue={2 ** 53} onChange={() => {}} />)
    ).toThrow(RangeError);
    expect(() =>
      render(<MoneyInput label="Tiền" value={0} maxValue={12.5} onChange={() => {}} />)
    ).toThrow(RangeError);
    expect(() =>
      render(<MoneyInput label="Tiền" value={0} minValue={-1} onChange={() => {}} />)
    ).toThrow(RangeError);
    expect(() =>
      render(<MoneyInput label="Tiền" value={0} minValue={200} maxValue={100} onChange={() => {}} />)
    ).toThrow(RangeError);
  });
});
