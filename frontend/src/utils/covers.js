export const LOCAL_COVER_MAP = {
  'CNT-001': { heroImage: '/images/hero-viento.jpg', cardImage: '/images/poster-viento.jpg' },
  'CNT-002': { heroImage: '/images/poster-mar.jpg', cardImage: '/images/poster-mar.jpg' },
  'CNT-003': { heroImage: '/images/poster-semillas.jpg', cardImage: '/images/poster-semillas.jpg' },
  'CNT-004': { heroImage: '/images/poster-ciudad.jpg', cardImage: '/images/poster-ciudad.jpg' },
  'CNT-007': { heroImage: '/images/poster-agua.jpg', cardImage: '/images/poster-agua.jpg' },
  'CNT-008': { heroImage: '/images/poster-codigo.jpg', cardImage: '/images/poster-codigo.jpg' },
};

const DEFAULT_POSTER = '/images/poster-viento.jpg';
const DEFAULT_HERO = '/images/hero-viento.jpg';

export function resolveCoverUrl(contentId, coverUrl, isHero = false) {
  const local = LOCAL_COVER_MAP[contentId];
  if (coverUrl && !coverUrl.includes('example.org')) {
    return coverUrl;
  }
  if (local) {
    return isHero ? local.heroImage : local.cardImage;
  }
  return isHero ? DEFAULT_HERO : DEFAULT_POSTER;
}

export function applyCoverFallback(event, contentId, isHero = false) {
  const img = event.currentTarget;
  img.onerror = null;
  const fallback = LOCAL_COVER_MAP[contentId]?.[isHero ? 'heroImage' : 'cardImage']
    || (isHero ? DEFAULT_HERO : DEFAULT_POSTER);
  if (img.src !== fallback) {
    img.src = fallback;
  }
}
