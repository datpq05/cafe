import { Coffee, ShoppingBag, User } from 'lucide-react';
import { Link } from 'react-router';

interface HeaderProps { cartCount: number; onOpenCart: () => void }
export function Header({ cartCount, onOpenCart }: HeaderProps) {
  return <header className="flex items-center gap-3 px-4 py-2 border-b border-[var(--color-border)]">
    <Link className="flex items-center gap-2 min-h-11 flex-1 font-serif tracking-widest font-bold" to="/">
      <Coffee aria-hidden="true" /> ARTISAN
    </Link>
    <button className="inline-flex items-center justify-center gap-1 min-h-11 min-w-11" onClick={onOpenCart}
      aria-label={`Giỏ hàng, ${cartCount} món`}><ShoppingBag aria-hidden="true" />{cartCount}</button>
    <Link className="grid min-h-11 min-w-11 place-items-center" to="/profile" aria-label="Tài khoản"><User /></Link>
  </header>;
}
