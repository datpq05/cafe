import { useId, useRef, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { catalogService } from '../../services/admin/catalog.service';
import { resolveApiBaseUrl } from '../../services/http';
import type { MediaKind } from '../../types/admin-catalog';

export interface ImageUploadProps {
  value: string | null;
  onChange: (url: string | null) => void;
  kind: MediaKind;
  label: string;
}

export function ImageUpload({ value, onChange, kind, label }: ImageUploadProps) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [error, setError] = useState('');
  const upload = useMutation({
    mutationKey: ['catalog-media-upload'],
    mutationFn: (file: File) => catalogService.uploadMedia(file, kind),
    onSuccess: data => { setError(''); onChange(data.url); },
    onError: err => setError(err.message),
  });
  function choose(file?: File) {
    if (!file || upload.isPending) return;
    setError('');
    if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
      setError('Chỉ chấp nhận ảnh PNG, JPEG hoặc WebP.');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('Ảnh không được vượt quá 5 MB.');
      return;
    }
    upload.mutate(file);
  }
  return <div className="col" aria-busy={upload.isPending} onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); choose(e.dataTransfer.files[0]); }}>
    <label className="f" htmlFor={id}>{label} (PNG, JPEG, WebP; tối đa 5 MB)</label>
    <input ref={input} id={id} className="in" style={{ minHeight: 44 }} type="file" accept="image/png,image/jpeg,image/webp" disabled={upload.isPending}
      onChange={e => { choose(e.target.files?.[0]); e.target.value = ''; }} />
    <p className="note">Chọn hoặc kéo thả ảnh vào đây.</p>
    {value && <img src={value.startsWith('/') ? `${resolveApiBaseUrl()}${value}` : value} alt={label} width={160} />}
    {upload.isPending && <p role="status">Đang tải ảnh…</p>}
    {error && <p role="alert">{error}</p>}
    {value && <div className="row">
      <button type="button" className="btn" style={{ minHeight: 44 }} disabled={upload.isPending} onClick={() => input.current?.click()}>Thay ảnh</button>
      <button type="button" className="btn" style={{ minHeight: 44 }} disabled={upload.isPending} onClick={() => { setError(''); onChange(null); }}>Bỏ ảnh</button>
    </div>}
  </div>;
}
