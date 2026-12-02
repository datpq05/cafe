import { useEffect, useEffectEvent } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { onSessionExpired } from '../stores/session';

export function SessionExpiryListener() {
  const { pathname, search, hash } = useLocation();
  const navigate = useNavigate();
  const handleExpiry = useEffectEvent(() => {
    const returnTo = encodeURIComponent(pathname + search + hash);
    void navigate(`/pos/login?returnTo=${returnTo}`, { replace: true });
  });
  useEffect(() => onSessionExpired(() => handleExpiry()), []);
  return null;
}
