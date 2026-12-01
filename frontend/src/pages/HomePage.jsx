import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Check, Play, Plus, Search, X } from 'lucide-react';
import { PUBLIC_CATALOG_ITEMS, CATEGORY_TILES, SUBSCRIPTION_PLANS } from '../data/catalogPreview';
import { useAuth } from '../context/AuthContext';
import { addToMyList, getCatalogPreview, getMyList, removeFromMyList, searchCatalog } from '../services/cineconectaApi';
import { applyCoverFallback, resolveCoverUrl } from '../utils/covers';
import { Navbar } from '../components/Navbar';
import { HeroBanner } from '../components/HeroBanner';
import { CategoryTiles } from '../components/CategoryTiles';
import { ContentCarousel } from '../components/ContentCarousel';
import { PlansSection } from '../components/PlansSection';
import { Footer } from '../components/Footer';

const previewIds = PUBLIC_CATALOG_ITEMS.map(({ id }) => id);

function formatCop(value) {
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0,
  }).format(Number(value || 0));
}

function mapBackendItem(item) {
  const typeMap = { movie: 'Película', series: 'Serie', documentary: 'Documental' };
  const ref = PUBLIC_CATALOG_ITEMS.find((o) => o.id === item.id);
  return {
    id: item.id,
    title: item.title,
    type: item.type,
    typeLabel: typeMap[item.type] || item.type,
    year: item.releaseYear,
    ageRating: item.ageRating,
    durationLabel: ref?.durationLabel || `${item.releaseYear}`,
    genres: item.genres || [],
    director: ref?.director,
    featured: ref?.featured ?? false,
    isOriginal: item.id.startsWith('CNT-'),
    heroImage: resolveCoverUrl(item.id, item.coverUrl, true),
    cardImage: resolveCoverUrl(item.id, item.coverUrl, false),
    synopsis: ref?.synopsis || 'Título publicado en el catálogo de CineConecta.',
  };
}

export function HomePage() {
  const { account, activeProfile, activeSubscription, plans: oraclePlans } = useAuth();
  const navigate = useNavigate();
  const searchId = useId();

  const [heroIndex, setHeroIndex] = useState(0);
  const [activeCategory, setActiveCategory] = useState('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [myListIds, setMyListIds] = useState([]);
  const [realItems, setRealItems] = useState([]);
  const [previewItems, setPreviewItems] = useState(PUBLIC_CATALOG_ITEMS);
  const [catalogError, setCatalogError] = useState('');
  const [detailId, setDetailId] = useState(null);
  const [toast, setToast] = useState('');
  const [busyList, setBusyList] = useState(false);
  const dialogRef = useRef(null);

  const hasAuthorizedProfile = Boolean(account && activeProfile && activeSubscription);

  useEffect(() => {
    if (hasAuthorizedProfile) return;

    let request = 0;
    const refreshPreview = async () => {
      const currentRequest = ++request;
      try {
        const items = await getCatalogPreview(previewIds);
        if (currentRequest !== request) return;
        const byId = new Map(items.map((item) => [item.id, item]));
        setPreviewItems(PUBLIC_CATALOG_ITEMS.filter(({ id }) => byId.has(id)).map((preview) => {
          const live = byId.get(preview.id);
          const hasLiveCover = live.coverUrl && !live.coverUrl.includes('example.org');
          return {
            ...preview,
            ...mapBackendItem(live),
            heroImage: hasLiveCover ? live.coverUrl : preview.heroImage,
            cardImage: hasLiveCover ? live.coverUrl : preview.cardImage,
          };
        }));
      } catch {
        // Keep the last available preview if the backend is temporarily offline.
      }
    };

    refreshPreview();
    window.addEventListener('focus', refreshPreview);
    return () => {
      request++;
      window.removeEventListener('focus', refreshPreview);
    };
  }, [hasAuthorizedProfile]);

  useEffect(() => {
    if (!hasAuthorizedProfile) {
      setRealItems([]);
      setMyListIds([]);
      setCatalogError('');
      return;
    }

    let cancelled = false;
    Promise.all([
      searchCatalog(activeProfile.profileId, { size: 60, page: 0 }),
      getMyList(activeProfile.profileId).catch(() => []),
    ])
      .then(([catalogRes, listRes]) => {
        if (cancelled) return;
        setRealItems((catalogRes?.items || []).map(mapBackendItem));
        setMyListIds((listRes || []).map((entry) => entry.contentId));
        setCatalogError('');
      })
      .catch((err) => {
        if (cancelled) return;
        setRealItems([]);
        setCatalogError(err.message || 'No se pudo cargar el catálogo.');
      });

    return () => {
      cancelled = true;
    };
  }, [hasAuthorizedProfile, activeProfile]);

  const displayCatalog = hasAuthorizedProfile ? realItems : previewItems;
  const detailItem = displayCatalog.find(({ id }) => id === detailId);

  const featuredItems = useMemo(() => {
    const featured = displayCatalog.filter((item) => item.featured);
    return featured.length > 0 ? featured : displayCatalog.slice(0, 3);
  }, [displayCatalog]);

  const trimmedQuery = searchQuery.trim().toLowerCase();

  const filteredItems = useMemo(() => {
    return displayCatalog.filter((item) => {
      const matchesCat =
        activeCategory === 'all' ||
        (activeCategory === 'kids' ? item.ageRating <= 7 : item.type === activeCategory);
      if (!matchesCat) return false;
      if (!trimmedQuery) return true;
      return (
        item.title.toLowerCase().includes(trimmedQuery) ||
        item.genres.some((g) => g.toLowerCase().includes(trimmedQuery))
      );
    });
  }, [activeCategory, displayCatalog, trimmedQuery]);

  const moviesRow = useMemo(() => displayCatalog.filter((item) => item.type === 'movie').slice(0, 18), [displayCatalog]);
  const seriesAndDocsRow = useMemo(
    () => displayCatalog.filter((item) => item.type === 'series' || item.type === 'documentary'),
    [displayCatalog]
  );

  const carouselTitle = useMemo(() => {
    const tile = CATEGORY_TILES.find((t) => t.key === activeCategory);
    if (trimmedQuery) return `Resultados para "${searchQuery.trim()}" (${filteredItems.length})`;
    return tile ? `${tile.label} (${filteredItems.length})` : 'Catálogo CineConecta';
  }, [activeCategory, filteredItems.length, searchQuery, trimmedQuery]);

  useEffect(() => {
    if (heroIndex >= featuredItems.length) setHeroIndex(0);
  }, [featuredItems.length, heroIndex]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (detailItem && !dialog.open) dialog.showModal();
    else if (!detailItem && dialog.open) dialog.close();
  }, [detailItem]);

  useEffect(() => {
    if (!toast) return undefined;
    const id = setTimeout(() => setToast(''), 4200);
    return () => clearTimeout(id);
  }, [toast]);

  const toggleMyList = async (contentId) => {
    if (!hasAuthorizedProfile) {
      navigate(account ? (activeSubscription ? '/profiles' : '/plans') : '/login');
      return;
    }
    if (busyList) return;
    setBusyList(true);
    try {
      if (myListIds.includes(contentId)) {
        await removeFromMyList(activeProfile.profileId, contentId);
        setMyListIds((prev) => prev.filter((id) => id !== contentId));
        setToast('Quitado de Mi lista.');
      } else {
        await addToMyList(activeProfile.profileId, contentId);
        setMyListIds((prev) => [...prev, contentId]);
        setToast('Agregado a Mi lista.');
      }
    } catch (err) {
      setToast(err.message || 'No se pudo actualizar Mi lista.');
    } finally {
      setBusyList(false);
    }
  };

  const handleCategorySelect = (key) => {
    if (hasAuthorizedProfile && ['movie', 'series', 'documentary'].includes(key)) {
      navigate(`/profiles/${activeProfile.profileId}/catalog?type=${key}`);
      return;
    }
    setActiveCategory(key);
  };

  const displayedPlans = useMemo(() => {
    if (oraclePlans && oraclePlans.length > 0) {
      return oraclePlans.map((p) => ({
        id: p.planId,
        name: p.name,
        priceFormatted: formatCop(p.price),
        maxProfiles: p.maxProfiles,
        featured: p.maxProfiles === 3,
        features: [
          `Hasta ${p.maxProfiles} ${p.maxProfiles === 1 ? 'perfil activo' : 'perfiles activos'}`,
          'Catálogo real filtrado por edad',
          'Mi lista y progreso sincronizado',
        ],
      }));
    }
    return SUBSCRIPTION_PLANS;
  }, [oraclePlans]);

  const showGroupedRows = activeCategory === 'all' && !trimmedQuery;

  return (
    <>
      <Navbar activeCategory={activeCategory} onSelectCategory={setActiveCategory} />

      <main className="cc-main">
        {account && (
          <div className="cc-active-banner cc-container">
            {activeProfile && activeSubscription ? (
              <>
                <span>
                  Viendo como <strong>{activeProfile.name}</strong> · Clasificación máxima{' '}
                  <strong>{activeProfile.maxAgeRating}+</strong>
                </span>
                <div className="cc-nav-actions">
                  <Link to={`/profiles/${activeProfile.profileId}/catalog`} className="cc-link-inline">
                    Abrir catálogo completo
                  </Link>
                  <Link to="/profiles" className="cc-link-inline">
                    Cambiar perfil
                  </Link>
                </div>
              </>
            ) : (
              <>
                <span>
                  Sesión iniciada como <strong>{account.fullName}</strong> ·{' '}
                  {activeSubscription ? 'Selecciona un perfil para ver tu catálogo real.' : 'Contrata un plan para comenzar.'}
                </span>
                <Link to={activeSubscription ? '/profiles' : '/plans'} className="cc-link-inline">
                  {activeSubscription ? 'Elegir perfil' : 'Ir a planes'}
                </Link>
              </>
            )}
          </div>
        )}

        {catalogError && (
          <div className="cc-container">
            <p className="cc-alert cc-alert-error" role="alert">
              {catalogError}
            </p>
          </div>
        )}

        {featuredItems.length > 0 && (
          <HeroBanner
            items={featuredItems}
            activeIndex={heroIndex}
            onSelectIndex={setHeroIndex}
            inMyList={myListIds.includes(featuredItems[heroIndex]?.id)}
            onToggleMyList={toggleMyList}
            onOpenDetail={(item) => {
              if (hasAuthorizedProfile) {
                navigate(`/profiles/${activeProfile.profileId}/catalog/${encodeURIComponent(item.id)}`);
              } else {
                setDetailId(item.id);
              }
            }}
          />
        )}

        <CategoryTiles
          tiles={CATEGORY_TILES}
          activeCategory={activeCategory}
          onSelectCategory={handleCategorySelect}
        />

        {hasAuthorizedProfile && (
          <section className="cc-search-bar cc-container" aria-label="Buscar en tu catálogo">
            <div className="cc-search-wrap">
              <Search size={18} className="cc-search-icon" aria-hidden="true" />
              <label htmlFor={searchId} className="visually-hidden">
                Buscar por título o género
              </label>
              <input
                id={searchId}
                type="search"
                placeholder="Buscar películas, series o documentales en tu catálogo…"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
              {searchQuery && (
                <button
                  type="button"
                  className="cc-search-clear"
                  aria-label="Limpiar búsqueda"
                  onClick={() => setSearchQuery('')}
                >
                  <X size={16} aria-hidden="true" />
                </button>
              )}
            </div>
          </section>
        )}

        {showGroupedRows ? (
          <>
            <ContentCarousel
              id="catalogo"
              title={hasAuthorizedProfile ? 'Películas para tu perfil' : 'Estrenos y originales CineConecta'}
              subtitle={
                hasAuthorizedProfile
                  ? `Películas disponibles (${moviesRow.length})`
                  : 'Inicia sesión y selecciona un perfil para acceder al catálogo completo, Mi lista y reproducción.'
              }
              items={moviesRow}
              myListIds={myListIds}
              onOpenDetail={(item) => {
                if (hasAuthorizedProfile) {
                  navigate(`/profiles/${activeProfile.profileId}/catalog/${encodeURIComponent(item.id)}`);
                } else {
                  setDetailId(item.id);
                }
              }}
              variant="portrait"
            />

            <ContentCarousel
              id="docs-series"
              title="Series y Documentales"
              items={seriesAndDocsRow}
              myListIds={myListIds}
              onOpenDetail={(item) => {
                if (hasAuthorizedProfile) {
                  navigate(`/profiles/${activeProfile.profileId}/catalog/${encodeURIComponent(item.id)}`);
                } else {
                  setDetailId(item.id);
                }
              }}
              variant="landscape"
            />
          </>
        ) : (
          <ContentCarousel
            id="catalogo"
            title={carouselTitle}
            subtitle={
              hasAuthorizedProfile
                ? `Contenidos visibles para ${activeProfile.name} (${activeProfile.maxAgeRating}+)`
                : 'Vista previa — inicia sesión para acceder a todo el catálogo'
            }
            items={filteredItems}
            myListIds={myListIds}
            onOpenDetail={(item) => {
              if (hasAuthorizedProfile) {
                navigate(`/profiles/${activeProfile.profileId}/catalog/${encodeURIComponent(item.id)}`);
              } else {
                setDetailId(item.id);
              }
            }}
            variant="portrait"
          />
        )}

        <PlansSection
          plans={displayedPlans}
          onSelectPlan={() => navigate(account ? '/plans' : '/register')}
        />
      </main>

      <Footer />

      <dialog
        ref={dialogRef}
        className="cc-dialog"
        aria-labelledby="cc-dialog-title"
        onClose={() => setDetailId(null)}
        onClick={(e) => {
          if (e.target === dialogRef.current) setDetailId(null);
        }}
      >
        {detailItem && (
          <>
            <img
              src={detailItem.heroImage}
              alt={detailItem.title}
              className="cc-dialog-media"
              referrerPolicy="no-referrer"
              width="640"
              height="360"
              onError={(e) => applyCoverFallback(e, detailItem.id, true)}
            />
            <div className="cc-dialog-body">
              <span className="cc-eyebrow">{detailItem.typeLabel} · {detailItem.id}</span>
              <h3 id="cc-dialog-title">{detailItem.title}</h3>
              <div className="cc-hero-meta">
                <span>{detailItem.year}</span>
                <span className="cc-age-pill">{detailItem.ageRating}+</span>
                <span>{detailItem.genres.join(' · ')}</span>
              </div>
              <p className="cc-hero-synopsis">{detailItem.synopsis}</p>
              <div className="cc-hero-cta">
                {hasAuthorizedProfile ? (
                  <>
                    {detailItem.type !== 'series' && (
                      <Link
                        to={`/profiles/${activeProfile.profileId}/player?contentId=${encodeURIComponent(detailItem.id)}`}
                        className="cc-btn cc-btn-primary"
                      >
                        <Play size={18} aria-hidden="true" />
                        <span>Reproducir</span>
                      </Link>
                    )}
                    <button
                      type="button"
                      className="cc-btn cc-btn-ghost"
                      disabled={busyList}
                      onClick={() => toggleMyList(detailItem.id)}
                    >
                      {myListIds.includes(detailItem.id) ? (
                        <>
                          <Check size={18} aria-hidden="true" />
                          <span>Quitar de Mi lista</span>
                        </>
                      ) : (
                        <>
                          <Plus size={18} aria-hidden="true" />
                          <span>Agregar a Mi lista</span>
                        </>
                      )}
                    </button>
                  </>
                ) : (
                  <Link
                    to={account ? (activeSubscription ? '/profiles' : '/plans') : '/login'}
                    className="cc-btn cc-btn-primary"
                  >
                    {account ? (activeSubscription ? 'Elegir perfil para ver' : 'Contratar plan') : 'Iniciar sesión para ver'}
                  </Link>
                )}
                <button type="button" className="cc-btn cc-btn-ghost" onClick={() => setDetailId(null)}>
                  <X size={18} aria-hidden="true" />
                  <span>Cerrar</span>
                </button>
              </div>
            </div>
          </>
        )}
      </dialog>

      {toast && (
        <div className="cc-toast" role="status" aria-live="polite">
          {toast}
        </div>
      )}
    </>
  );
}
