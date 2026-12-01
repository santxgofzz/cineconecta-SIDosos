const AVATAR_KEY = 'cineconecta_profile_avatars_v1';

export const BACKEND_BASE_URL = (import.meta.env.VITE_BACKEND_URL || '').replace(/\/$/, '');
export const ADMIN_LOGIN_URL = BACKEND_BASE_URL
  ? `${BACKEND_BASE_URL}/admin/login`
  : 'http://localhost:8080/admin/login';

export const AVATAR_OPTIONS = [
  { id: 'principal', label: 'Aventurero', src: '/images/avatar-principal.jpg' },
  { id: 'ninos', label: 'Infantil', src: '/images/avatar-ninos.jpg' },
  { id: 'cineasta', label: 'Cineasta', src: '/images/avatar-cineasta.jpg' },
  { id: 'invitado', label: 'Cósmico', src: '/images/avatar-invitado.jpg' },
];

export const AGE_RATINGS = [
  { ageValue: 0, label: 'Todo público' },
  { ageValue: 7, label: 'Mayores de 7 años' },
  { ageValue: 12, label: 'Mayores de 12 años' },
  { ageValue: 15, label: 'Mayores de 15 años' },
  { ageValue: 18, label: 'Mayores de 18 años' },
];

export class ApiClientError extends Error {
  constructor(status, code, message, fields = null) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.code = code;
    this.fields = fields;
  }
}

function defaultAvatarFor(profile) {
  if (profile.maxAgeRating <= 7) return '/images/avatar-ninos.jpg';
  if (!profile.active) return '/images/avatar-invitado.jpg';
  return '/images/avatar-principal.jpg';
}

function loadAvatarMap() {
  try {
    return JSON.parse(localStorage.getItem(AVATAR_KEY) || '{}');
  } catch {
    return {};
  }
}

export function getProfileAvatar(profile) {
  const map = loadAvatarMap();
  return map[String(profile.profileId)] || defaultAvatarFor(profile);
}

export function setProfileAvatar(profileId, avatarSrc) {
  if (!avatarSrc) return;
  const map = loadAvatarMap();
  map[String(profileId)] = avatarSrc;
  localStorage.setItem(AVATAR_KEY, JSON.stringify(map));
}

function apiUrl(path) {
  return `${BACKEND_BASE_URL}${path}`;
}

let cachedCsrf = null;

export function clearCsrfCache() {
  cachedCsrf = null;
}

export async function fetchCsrfToken(force = false) {
  if (!force && cachedCsrf?.token) {
    return cachedCsrf;
  }
  let res;
  try {
    res = await fetch(apiUrl('/api/auth/csrf'), {
      method: 'GET',
      credentials: 'include',
      headers: { Accept: 'application/json' },
    });
  } catch {
    throw new ApiClientError(
      503,
      'SERVICE_UNAVAILABLE',
      'No se pudo conectar con CineConecta. Intenta de nuevo.'
    );
  }
  if (!res.ok) {
    throw new ApiClientError(
      res.status,
      'CSRF_UNAVAILABLE',
      'No se pudo obtener el token de seguridad CSRF del servidor.'
    );
  }
  const data = await res.json();
  cachedCsrf = data;
  return data;
}

function friendlyMessageFor(status, code, serverMessage) {
  if (serverMessage) return serverMessage;
  if (status === 401) return 'Tu sesión expiró o no has iniciado sesión.';
  if (status === 403) {
    if (code === 'SUBSCRIPTION_REQUIRED') return 'Tu cuenta no tiene una suscripción vigente.';
    if (code === 'AGE_RATING_EXCEEDED') return 'Este contenido supera la clasificación de edad permitida para tu perfil.';
    return 'No tienes permiso para realizar esta operación.';
  }
  if (status === 503) return 'El servicio no está disponible temporalmente. Intenta de nuevo en unos momentos.';
  return `Error del servidor (${status}).`;
}

async function apiRequest(path, options = {}, retryCsrf = true) {
  const method = (options.method || 'GET').toUpperCase();
  const isMutation = !['GET', 'HEAD', 'OPTIONS'].includes(method);
  const headers = {
    Accept: 'application/json',
    ...(options.headers || {}),
  };

  if (isMutation) {
    const csrf = await fetchCsrfToken();
    headers[csrf.headerName || 'X-CSRF-TOKEN'] = csrf.token;
  }

  let res;
  try {
    res = await fetch(apiUrl(path), {
      ...options,
      method,
      credentials: 'include',
      headers,
    });
  } catch {
    throw new ApiClientError(
      503,
      'SERVICE_UNAVAILABLE',
      'No se pudo conectar con CineConecta. Verifica tu conexión.'
    );
  }

  const contentType = res.headers.get('content-type') || '';
  const body = contentType.includes('application/json') ? await res.json().catch(() => null) : null;

  // Si el token CSRF rotó (por ejemplo tras login/logout en otra pestaña), refrescar y reintentar una vez.
  if (res.status === 403 && isMutation && retryCsrf && body?.code === 'ACCESS_DENIED') {
    clearCsrfCache();
    return apiRequest(path, options, false);
  }

  if (res.redirected && res.url.includes('/login')) {
    throw new ApiClientError(401, 'UNAUTHENTICATED', 'Tu sesión no está activa. Inicia sesión nuevamente.');
  }

  if (!res.ok) {
    const code = body?.code || (res.status === 503 ? 'SERVICE_UNAVAILABLE' : `HTTP_${res.status}`);
    const message = friendlyMessageFor(res.status, code, body?.message);
    throw new ApiClientError(res.status, code, message, body?.fields || null);
  }

  if (res.status === 204) {
    return null;
  }
  return body;
}

// --- Autenticación y sesión real (Oracle) ---

export async function registerAccount({ fullName, email, password }) {
  return apiRequest('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      fullName: fullName.trim(),
      email: email.trim().toLowerCase(),
      password,
    }),
  });
}

export async function loginAccount({ email, password }) {
  const csrf = await fetchCsrfToken(true);
  const form = new URLSearchParams();
  form.set('username', email.trim().toLowerCase());
  form.set('password', password);
  form.set(csrf.parameterName || '_csrf', csrf.token);

  let res;
  try {
    res = await fetch(apiUrl('/login'), {
      method: 'POST',
      credentials: 'include',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/x-www-form-urlencoded',
        [csrf.headerName || 'X-CSRF-TOKEN']: csrf.token,
      },
      body: form.toString(),
    });
  } catch {
    throw new ApiClientError(
      503,
      'SERVICE_UNAVAILABLE',
      'No se pudo conectar con el servidor para iniciar sesión.'
    );
  }

  if (res.status === 401) {
    const err = await res.json().catch(() => null);
    throw new ApiClientError(401, 'INVALID_CREDENTIALS', err?.message || 'Correo o contraseña incorrectos.');
  }
  if (!res.ok && res.status !== 204) {
    const err = await res.json().catch(() => null);
    throw new ApiClientError(res.status, err?.code || 'LOGIN_FAILED', err?.message || 'No se pudo iniciar sesión.');
  }

  // Spring Security rota el token CSRF al autenticar.
  clearCsrfCache();
  await fetchCsrfToken(true);
  return getSessionState();
}

export async function logoutAccount() {
  try {
    await apiRequest('/logout', { method: 'POST' });
  } catch {
    // Si la sesión ya había expirado en el servidor, igual limpiamos estado local.
  } finally {
    clearCsrfCache();
  }
}

export async function getSessionState() {
  let account;
  try {
    account = await apiRequest('/api/accounts/me');
  } catch (err) {
    if (err instanceof ApiClientError && err.status === 401) {
      return {
        account: null,
        profiles: [],
        plans: [],
        subscriptionHistory: [],
        activeSubscription: null,
        activePlan: null,
      };
    }
    throw err;
  }

  const [profilesRaw, historyRaw, plansRaw] = await Promise.all([
    apiRequest('/api/profiles'),
    apiRequest('/api/subscriptions/history'),
    apiRequest('/api/subscriptions/plans'),
  ]);

  const plans = plansRaw || [];
  const subscriptionHistory = historyRaw || [];
  const activeSubscription = subscriptionHistory.find((s) => s.active) || null;
  const activePlan = activeSubscription
    ? plans.find((p) => p.planId === activeSubscription.planId) || null
    : null;
  const profiles = (profilesRaw || []).map((p) => ({
    ...p,
    avatarUrl: getProfileAvatar(p),
  }));

  return {
    account,
    profiles,
    plans,
    subscriptionHistory,
    activeSubscription,
    activePlan,
  };
}

// --- Suscripciones y planes (Oracle) ---

export async function getPlans() {
  return apiRequest('/api/subscriptions/plans');
}

export async function getSubscriptionHistory() {
  return apiRequest('/api/subscriptions/history');
}

export async function purchasePlan({ planId, approvePayment }) {
  return apiRequest('/api/subscriptions/purchase', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ planId: Number(planId), approvePayment: Boolean(approvePayment) }),
  });
}

// --- Perfiles (Oracle) ---

export async function getProfiles() {
  const rows = await apiRequest('/api/profiles');
  return (rows || []).map((p) => ({ ...p, avatarUrl: getProfileAvatar(p) }));
}

export async function getProfile(profileId) {
  const row = await apiRequest(`/api/profiles/${profileId}`);
  return { ...row, avatarUrl: getProfileAvatar(row) };
}

export async function createProfile({ name, maxAgeRating, avatarUrl }) {
  const created = await apiRequest('/api/profiles', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name: name.trim(), maxAgeRating: Number(maxAgeRating) }),
  });
  if (avatarUrl) setProfileAvatar(created.profileId, avatarUrl);
  return { ...created, avatarUrl: getProfileAvatar(created) };
}

export async function updateProfile(profileId, { name, maxAgeRating, avatarUrl }) {
  const updated = await apiRequest(`/api/profiles/${profileId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name: name.trim(), maxAgeRating: Number(maxAgeRating) }),
  });
  if (avatarUrl) setProfileAvatar(profileId, avatarUrl);
  return { ...updated, avatarUrl: getProfileAvatar(updated) };
}

export async function toggleProfileActive(profileId, activate) {
  const action = activate ? 'reactivate' : 'deactivate';
  const updated = await apiRequest(`/api/profiles/${profileId}/${action}`, { method: 'POST' });
  return { ...updated, avatarUrl: getProfileAvatar(updated) };
}

// --- Catálogo publicado (MongoDB + autorización Oracle) ---

export async function getCatalogPreview(ids) {
  const params = new URLSearchParams({ ids: ids.join(',') });
  return apiRequest(`/api/catalog/preview?${params}`, { cache: 'no-store' });
}

export async function searchCatalog(profileId, filters = {}) {
  const params = new URLSearchParams();
  if (filters.q) params.set('q', filters.q.trim());
  if (filters.type) params.set('type', filters.type);
  if (filters.genre) params.set('genre', filters.genre.trim());
  if (filters.language) params.set('language', filters.language.trim());
  if (filters.year) params.set('year', String(filters.year));
  params.set('page', String(filters.page ?? 0));
  params.set('size', String(filters.size ?? 12));
  return apiRequest(`/api/profiles/${profileId}/catalog?${params.toString()}`, { cache: 'no-store' });
}

export async function getCatalogDetail(profileId, contentId, signal) {
  return apiRequest(`/api/profiles/${profileId}/catalog/${encodeURIComponent(contentId)}`, {
    cache: 'no-store', signal,
  });
}

// --- Mi lista (MongoDB + validación perfil Oracle) ---

export async function getMyList(profileId) {
  return apiRequest(`/api/profiles/${profileId}/my-list`);
}

export async function addToMyList(profileId, contentId) {
  return apiRequest(`/api/profiles/${profileId}/my-list/${encodeURIComponent(contentId)}`, {
    method: 'PUT',
  });
}

export async function removeFromMyList(profileId, contentId) {
  return apiRequest(`/api/profiles/${profileId}/my-list/${encodeURIComponent(contentId)}`, {
    method: 'DELETE',
  });
}

// --- Continuar viendo, historial y reproducción simulada (MongoDB + Oracle) ---

export async function getContinueWatching(profileId, limit = 12) {
  return apiRequest(`/api/profiles/${profileId}/continue-watching?limit=${limit}`);
}

export async function getViewingHistory(profileId, page = 0, size = 20) {
  return apiRequest(`/api/profiles/${profileId}/history?page=${page}&size=${size}`);
}

export async function startPlaybackSession(profileId, { contentId, episodeId = null }) {
  return apiRequest(`/api/profiles/${profileId}/playback/sessions`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ contentId, episodeId }),
  });
}

export async function getPlaybackSession(profileId, sessionId) {
  return apiRequest(`/api/profiles/${profileId}/playback/sessions/${encodeURIComponent(sessionId)}`);
}

export async function sendPlaybackEvent(profileId, sessionId, event) {
  return apiRequest(`/api/profiles/${profileId}/playback/sessions/${encodeURIComponent(sessionId)}/events`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(event),
  });
}
