import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  AGE_RATINGS,
  AVATAR_OPTIONS,
  ApiClientError,
  createProfile as apiCreateProfile,
  getSessionState,
  loginAccount as apiLoginAccount,
  logoutAccount as apiLogoutAccount,
  purchasePlan as apiPurchasePlan,
  registerAccount as apiRegisterAccount,
  toggleProfileActive as apiToggleProfileActive,
  updateProfile as apiUpdateProfile,
} from '../services/cineconectaApi';

const ACTIVE_PROFILE_KEY = 'cineconecta_active_profile_v1';
const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [loading, setLoading] = useState(true);
  const [serviceError, setServiceError] = useState('');
  const [justLoggedOut, setJustLoggedOut] = useState(false);
  const [account, setAccount] = useState(null);
  const [profiles, setProfiles] = useState([]);
  const [plans, setPlans] = useState([]);
  const [subscriptionHistory, setSubscriptionHistory] = useState([]);
  const [activeSubscription, setActiveSubscription] = useState(null);
  const [activePlan, setActivePlan] = useState(null);
  const [activeProfileId, setActiveProfileId] = useState(() => {
    const saved = localStorage.getItem(ACTIVE_PROFILE_KEY);
    return saved ? Number(saved) : null;
  });

  const applySession = useCallback((state) => {
    setAccount(state.account);
    setProfiles(state.profiles);
    setPlans(state.plans);
    setSubscriptionHistory(state.subscriptionHistory);
    setActiveSubscription(state.activeSubscription);
    setActivePlan(state.activePlan);
    setServiceError('');

    setActiveProfileId((prev) => {
      if (!state.account) {
        localStorage.removeItem(ACTIVE_PROFILE_KEY);
        return null;
      }
      const stillValid = state.profiles.some((p) => p.profileId === prev && p.active);
      if (!stillValid) {
        localStorage.removeItem(ACTIVE_PROFILE_KEY);
        return null;
      }
      return prev;
    });
  }, []);

  const refreshSession = useCallback(async () => {
    try {
      const state = await getSessionState();
      applySession(state);
      return state;
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 503) {
        setServiceError(err.message);
      }
      return null;
    } finally {
      setLoading(false);
    }
  }, [applySession]);

  useEffect(() => {
    refreshSession();
  }, [refreshSession]);

  // Refresca perfiles/clasificación/suscripción al volver a la pestaña (cambios desde otro dispositivo).
  useEffect(() => {
    const onFocus = () => {
      if (account) {
        refreshSession();
      }
    };
    window.addEventListener('focus', onFocus);
    return () => window.removeEventListener('focus', onFocus);
  }, [account, refreshSession]);

  const activeProfile = profiles.find((p) => p.profileId === activeProfileId && p.active) || null;

  const login = async (credentials) => {
    setJustLoggedOut(false);
    const state = await apiLoginAccount(credentials);
    applySession(state);
    return state;
  };

  const register = async (payload) => {
    return apiRegisterAccount(payload);
  };

  const logout = async (beforeStateClear) => {
    await apiLogoutAccount();
    setJustLoggedOut(true);
    beforeStateClear?.();
    localStorage.removeItem(ACTIVE_PROFILE_KEY);
    setAccount(null);
    setProfiles([]);
    setPlans([]);
    setSubscriptionHistory([]);
    setActiveSubscription(null);
    setActivePlan(null);
    setActiveProfileId(null);
    setServiceError('');
  };

  const selectProfile = (profile) => {
    if (!profile?.active) return false;
    setActiveProfileId(profile.profileId);
    localStorage.setItem(ACTIVE_PROFILE_KEY, String(profile.profileId));
    return true;
  };

  const purchase = async (payload) => {
    const receipt = await apiPurchasePlan(payload);
    await refreshSession();
    return receipt;
  };

  const createProfile = async (payload) => {
    if (!account) throw new ApiClientError(401, 'UNAUTHENTICATED', 'Inicia sesión primero.');
    const created = await apiCreateProfile(payload);
    await refreshSession();
    return created;
  };

  const updateProfile = async (profileId, payload) => {
    if (!account) throw new ApiClientError(401, 'UNAUTHENTICATED', 'Inicia sesión primero.');
    const updated = await apiUpdateProfile(profileId, payload);
    await refreshSession();
    return updated;
  };

  const toggleProfileActive = async (profileId, activate) => {
    if (!account) throw new ApiClientError(401, 'UNAUTHENTICATED', 'Inicia sesión primero.');
    const updated = await apiToggleProfileActive(profileId, activate);
    await refreshSession();
    return updated;
  };

  return (
    <AuthContext.Provider
      value={{
        loading,
        serviceError,
        justLoggedOut,
        account,
        profiles,
        plans,
        subscriptionHistory,
        activeSubscription,
        activePlan,
        activeProfile,
        ageRatings: AGE_RATINGS,
        avatarOptions: AVATAR_OPTIONS,
        refreshSession,
        login,
        register,
        logout,
        selectProfile,
        purchase,
        createProfile,
        updateProfile,
        toggleProfileActive,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth debe usarse dentro de AuthProvider.');
  return ctx;
}
