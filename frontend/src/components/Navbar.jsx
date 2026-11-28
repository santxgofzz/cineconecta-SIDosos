import { useEffect, useRef } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { CreditCard, LogIn, LogOut, Menu, Shield, SlidersHorizontal, UserPlus } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ADMIN_LOGIN_URL } from '../services/cineconectaApi';

export function Navbar({ activeCategory, onSelectCategory }) {
  const { account, activeProfile, logout } = useAuth();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const headerRef = useRef(null);
  const navRef = useRef(null);
  const menuRef = useRef(null);
  const actionsRef = useRef(null);

  const isHome = location.pathname === '/';
  const currentCatalogType = searchParams.get('type') || '';

  useEffect(() => {
    const header = headerRef.current;
    const menu = menuRef.current;
    if (!header || !menu) return undefined;

    const syncLayout = () => {
      header.classList.add('is-measuring');
      header.classList.add('is-wide');
      menu.removeAttribute('popover');

      const navEl = navRef.current;
      const actionsEl = actionsRef.current;
      const noOverlap =
        !navEl || !actionsEl || navEl.getBoundingClientRect().right + 16 <= actionsEl.getBoundingClientRect().left;
      const fits = header.scrollWidth <= header.clientWidth + 1 && noOverlap;
      if (!fits) {
        header.classList.remove('is-wide');
        menu.setAttribute('popover', 'auto');
      }

      requestAnimationFrame(() => {
        header.classList.remove('is-measuring');
      });
    };

    syncLayout();
    const ro = new ResizeObserver(syncLayout);
    ro.observe(header);
    if (navRef.current) ro.observe(navRef.current);
    if (actionsRef.current) ro.observe(actionsRef.current);

    return () => ro.disconnect();
  }, [account, activeProfile]);

  const closeMobileMenu = () => {
    const menu = menuRef.current;
    if (menu && menu.hasAttribute('popover') && typeof menu.hidePopover === 'function') {
      try {
        menu.hidePopover();
      } catch {
        // Ignore when already closed
      }
    }
  };

  const handleLogout = async () => {
    closeMobileMenu();
    await logout(() => navigate('/login?logout=1', { replace: true }));
  };

  const catalogBase = activeProfile ? `/profiles/${activeProfile.profileId}/catalog` : null;

  return (
    <header ref={headerRef} className="cc-nav is-wide">
      <div className="cc-nav-left">
        <Link className="cc-brand" to="/" aria-label="CineConecta Inicio" onClick={closeMobileMenu}>
          <img
            src="/images/cineconecta-logo.png"
            alt="CineConecta"
            className="cc-logo-img"
            width="154"
            height="42"
          />
        </Link>

        <nav ref={navRef} className="cc-primary-nav" aria-label="Navegación principal">
          <button
            type="button"
            className="cc-menu-toggle cc-btn cc-btn-ghost cc-btn-compact"
            popoverTarget="cc-nav-menu"
            popoverTargetAction="toggle"
            aria-controls="cc-nav-menu"
          >
            <Menu size={16} aria-hidden="true" />
            <span>Menú</span>
          </button>

          <ul id="cc-nav-menu" ref={menuRef} className="cc-nav-links">
            <li>
              <Link
                className="cc-nav-link"
                to="/"
                aria-current={isHome && (!activeCategory || activeCategory === 'all') ? 'page' : undefined}
                onClick={() => {
                  closeMobileMenu();
                  onSelectCategory?.('all');
                }}
              >
                Inicio
              </Link>
            </li>

            {catalogBase ? (
              <>
                <li>
                  <Link
                    className="cc-nav-link"
                    to={catalogBase}
                    aria-current={
                      location.pathname === catalogBase && !currentCatalogType ? 'page' : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Catálogo
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to={`${catalogBase}?type=movie`}
                    aria-current={
                      location.pathname === catalogBase && currentCatalogType === 'movie' ? 'page' : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Películas
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to={`${catalogBase}?type=series`}
                    aria-current={
                      location.pathname === catalogBase && currentCatalogType === 'series' ? 'page' : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Series
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to={`${catalogBase}?type=documentary`}
                    aria-current={
                      location.pathname === catalogBase && currentCatalogType === 'documentary' ? 'page' : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Documentales
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to="/mi-lista"
                    aria-current={
                      location.pathname === '/mi-lista' || location.pathname.endsWith('/mi-lista')
                        ? 'page'
                        : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Mi lista
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to={`/profiles/${activeProfile.profileId}/activity`}
                    aria-current={location.pathname.includes('/activity') ? 'page' : undefined}
                    onClick={closeMobileMenu}
                  >
                    Mi actividad
                  </Link>
                </li>
              </>
            ) : account ? (
              <li>
                <Link
                  className="cc-nav-link"
                  to="/mi-lista"
                  aria-current={location.pathname === '/mi-lista' ? 'page' : undefined}
                  onClick={closeMobileMenu}
                >
                  Mi lista
                </Link>
              </li>
            ) : (
              <>
                {['movie', 'series', 'documentary'].map((cat) => (
                  <li key={cat}>
                    <button
                      type="button"
                      className="cc-nav-link"
                      aria-current={isHome && activeCategory === cat ? 'page' : undefined}
                      onClick={() => {
                        closeMobileMenu();
                        if (!isHome) {
                          navigate('/');
                          return;
                        }
                        onSelectCategory?.(cat);
                        document.getElementById('catalogo')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
                      }}
                    >
                      {cat === 'movie' ? 'Películas' : cat === 'series' ? 'Series' : 'Documentales'}
                    </button>
                  </li>
                ))}
              </>
            )}

            {account ? (
              <>
                <li>
                  <Link
                    className="cc-nav-link"
                    to="/plans"
                    aria-current={
                      location.pathname === '/plans' || location.pathname === '/subscriptions' ? 'page' : undefined
                    }
                    onClick={closeMobileMenu}
                  >
                    Planes
                  </Link>
                </li>
                <li>
                  <Link
                    className="cc-nav-link"
                    to="/profiles"
                    aria-current={location.pathname === '/profiles' ? 'page' : undefined}
                    onClick={closeMobileMenu}
                  >
                    Perfiles
                  </Link>
                </li>
              </>
            ) : (
              isHome && (
                <li>
                  <a className="cc-nav-link" href="#planes" onClick={closeMobileMenu}>
                    Planes
                  </a>
                </li>
              )
            )}

            <li>
              <a
                className="cc-nav-link"
                href={ADMIN_LOGIN_URL}
                title="Acceso administrativo (Thymeleaf + MongoDB)"
                onClick={closeMobileMenu}
              >
                Admin
              </a>
            </li>
          </ul>
        </nav>
      </div>

      <div ref={actionsRef} className="cc-nav-actions">
        {account ? (
          <>
            <Link to="/profiles" className="cc-profile-chip" title="Cambiar perfil">
              {activeProfile ? (
                <>
                  <img
                    src={activeProfile.avatarUrl}
                    alt=""
                    className="cc-profile-chip-img"
                    width="32"
                    height="32"
                  />
                  <span>{activeProfile.name}</span>
                  <span className="cc-age-pill">{activeProfile.maxAgeRating}+</span>
                </>
              ) : (
                <span>Elegir perfil</span>
              )}
            </Link>
            <Link to="/plans" className="cc-btn cc-btn-ghost cc-btn-compact" title="Planes y suscripción">
              <CreditCard size={16} aria-hidden="true" />
              <span>Plan</span>
            </Link>
            <Link to="/profiles/manage" className="cc-btn cc-btn-ghost cc-btn-compact">
              <SlidersHorizontal size={16} aria-hidden="true" />
              <span>Administrar</span>
            </Link>
            <button type="button" className="cc-btn cc-btn-ghost cc-btn-compact" onClick={handleLogout}>
              <LogOut size={16} aria-hidden="true" />
              <span>Salir</span>
            </button>
          </>
        ) : (
          <>
            <a href={ADMIN_LOGIN_URL} className="cc-btn cc-btn-ghost cc-btn-compact" title="Portal administrativo">
              <Shield size={16} aria-hidden="true" />
              <span>Admin</span>
            </a>
            <Link to="/register" className="cc-btn cc-btn-ghost">
              <UserPlus size={16} aria-hidden="true" />
              <span>Crear cuenta</span>
            </Link>
            <Link to="/login" className="cc-btn cc-btn-primary">
              <LogIn size={16} aria-hidden="true" />
              <span>Iniciar sesión</span>
            </Link>
          </>
        )}
      </div>
    </header>
  );
}
