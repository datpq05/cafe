import { Link } from 'react-router';

export function StatusPage({ forbidden = false }: { forbidden?: boolean }) {
  return <section className="grid gap-3 p-6">
    <span>{forbidden ? '403' : '404'}</span>
    <h1>{forbidden ? 'Không có quyền' : 'Không tìm thấy'}</h1>
    <p>{forbidden ? 'Bạn không có quyền truy cập trang này.' : 'Đường dẫn này không tồn tại.'}</p>
    <Link className="underline w-fit py-3" to="/">Về trang chủ</Link>
  </section>;
}
