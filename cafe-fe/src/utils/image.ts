export function imageUrl(url: string | null | undefined, { w, h }: { w: number; h: number }): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    if (parsed.hostname !== 'res.cloudinary.com') return url;
    return url.replace('/image/upload/', `/image/upload/f_auto,q_auto,c_fill,w_${w},h_${h}/`);
  } catch {
    return url;
  }
}
