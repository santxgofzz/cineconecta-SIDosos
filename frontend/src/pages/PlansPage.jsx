import { useEffect, useId, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { CheckCircle2, CreditCard, RefreshCw, ShieldAlert, Users } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Navbar } from '../components/Navbar';

function formatCop(value) {
  const num = Number(value || 0);
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0,
  }).format(num);
}

function formatDate(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('es-CO', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function PlansPage() {
  const {
    account,
    profiles,
    plans,
    subscriptionHistory,
    activeSubscription,
    activePlan,
    purchase,
    refreshSession,
  } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const historyCaptionId = useId();

  const [selectedPlanId, setSelectedPlanId] = useState(null);
  const [approvePayment, setApprovePayment] = useState(true);
  const [purchasing, setPurchasing] = useState(false);
  const [receipt, setReceipt] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    refreshSession();
  }, [refreshSession]);

  useEffect(() => {
    if (selectedPlanId == null && plans.length > 0) {
      setSelectedPlanId(plans[0].planId);
    }
  }, [plans, selectedPlanId]);

  const activeProfilesCount = profiles.filter((p) => p.active).length;
  const selectedPlan = plans.find((p) => p.planId === selectedPlanId) || null;
  const excessProfiles = selectedPlan ? Math.max(0, activeProfilesCount - selectedPlan.maxProfiles) : 0;
  const subscriptionRequiredNotice = searchParams.get('required') === '1';

  const handlePurchase = async (e) => {
    e.preventDefault();
    if (!selectedPlan || purchasing || excessProfiles > 0) return;
    setError(null);
    setReceipt(null);
    setPurchasing(true);
    try {
      const result = await purchase({
        planId: selectedPlan.planId,
        approvePayment,
      });
      setReceipt(result);
    } catch (err) {
      setError({
        code: err.code,
        message: err.message || 'No se pudo completar la contratación.',
      });
    } finally {
      setPurchasing(false);
    }
  };

  return (
    <>
      <Navbar />
      <main className="cc-main cc-container cc-manage-main">
        <div className="cc-manage-topbar">
          <div>
            <h1>Planes y suscripciones</h1>
            <p className="cc-profiles-sub">
              Titular: <strong>{account?.fullName}</strong> · Perfiles activos actuales:{' '}
              <strong>{activeProfilesCount}</strong>
            </p>
          </div>
          <div className="cc-nav-actions">
            {activeSubscription && (
              <Link to="/profiles" className="cc-btn cc-btn-primary">
                Ir a perfiles
              </Link>
            )}
            <Link to="/profiles/manage" className="cc-btn cc-btn-ghost">
              Administrar perfiles
            </Link>
          </div>
        </div>

        {subscriptionRequiredNotice && !activeSubscription && (
          <p className="cc-alert cc-alert-info" role="status">
            Necesitas una suscripción vigente para crear perfiles o reproducir contenidos. Elige un plan para continuar.
          </p>
        )}

        {activeSubscription ? (
          <section className="cc-status-banner is-active" aria-label="Suscripción vigente">
            <CheckCircle2 size={22} aria-hidden="true" />
            <div>
              <strong>
                Suscripción vigente: Plan {activeSubscription.planName}
                {activePlan ? ` (hasta ${activePlan.maxProfiles} perfiles activos)` : ''}
              </strong>
              <p>
                Vigencia: {formatDate(activeSubscription.startsAt)} hasta {formatDate(activeSubscription.endsAt)} (30
                días, fin exclusivo).
              </p>
            </div>
          </section>
        ) : (
          <section className="cc-status-banner is-expired" aria-label="Sin suscripción vigente">
            <ShieldAlert size={22} aria-hidden="true" />
            <div>
              <strong>
                {subscriptionHistory.length > 0
                  ? 'Tu última suscripción venció — renueva para recuperar acceso'
                  : 'Aún no tienes una suscripción vigente'}
              </strong>
              <p>Selecciona un plan de Oracle y simula el pago para activar 30 días de acceso inmediato.</p>
            </div>
          </section>
        )}

        {receipt && (
          <section className="cc-alert cc-alert-success cc-receipt-box" role="status" aria-live="polite">
            <div>
              <strong>¡Suscripción #{receipt.subscriptionId} confirmada!</strong>
              <p>
                Plan <strong>{receipt.planName}</strong> · Monto cobrado:{' '}
                <strong>{formatCop(receipt.paidAmount)}</strong> · Referencia: <code>{receipt.paymentReference}</code>
              </p>
              <p>
                Vigencia: {formatDate(receipt.startsAt)} — {formatDate(receipt.endsAt)}
              </p>
            </div>
            <button type="button" className="cc-btn cc-btn-primary" onClick={() => navigate('/profiles')}>
              Continuar a perfiles
            </button>
          </section>
        )}

        {error && (
          <div className="cc-alert cc-alert-error" role="alert">
            <p>
              <strong>Error:</strong> {error.message}
            </p>
            {error.code === 'PAYMENT_REJECTED' && (
              <p className="cc-inline-hint">
                No se registró ni el pago ni la suscripción en Oracle. Puedes cambiar la decisión a &quot;Aprobar pago&quot; y reintentar.
              </p>
            )}
            {error.code === 'PROFILE_LIMIT' && (
              <p className="cc-inline-hint">
                Desactiva perfiles excedentes en <Link to="/profiles/manage">Administrar perfiles</Link> antes de
                contratar este plan.
              </p>
            )}
          </div>
        )}

        <section className="cc-section" aria-labelledby="planes-heading">
          <h2 id="planes-heading" className="cc-section-title">
            Planes disponibles en Oracle
          </h2>

          {plans.length === 0 ? (
            <p className="cc-alert cc-alert-info" role="status">
              No se encontraron planes configurados en Oracle.
            </p>
          ) : (
            <form onSubmit={handlePurchase} className="cc-billing-form" aria-labelledby="planes-heading">
              <fieldset className="cc-fieldset-clean">
                <legend className="visually-hidden">Selecciona un plan de suscripción</legend>
                <div className="cc-plans-grid">
                  {plans.map((plan) => {
                    const checked = selectedPlanId === plan.planId;
                    const exceedsProfiles = activeProfilesCount > plan.maxProfiles;
                    return (
                      <label
                        key={plan.planId}
                        className={`cc-plan-card cc-plan-selectable ${checked ? 'is-featured' : ''}`}
                      >
                        <div className="cc-plan-radio-row">
                          <input
                            type="radio"
                            name="planId"
                            value={plan.planId}
                            checked={checked}
                            onChange={() => {
                              setSelectedPlanId(plan.planId);
                              setError(null);
                            }}
                          />
                          <span className="cc-plan-name">{plan.name}</span>
                        </div>
                        <p className="cc-plan-price">
                          {formatCop(plan.price)} <span>/ 30 días</span>
                        </p>
                        <p className="cc-plan-meta">
                          <Users size={15} aria-hidden="true" /> Hasta{' '}
                          <strong>
                            {plan.maxProfiles} {plan.maxProfiles === 1 ? 'perfil activo' : 'perfiles activos'}
                          </strong>
                        </p>
                        {exceedsProfiles && (
                          <p className="cc-field-error">
                            Tienes {activeProfilesCount} perfiles activos (máximo {plan.maxProfiles}).
                          </p>
                        )}
                      </label>
                    );
                  })}
                </div>
              </fieldset>

              <fieldset className="cc-payment-sim-box">
                <legend>Simulación de pago (transacción atómica en Oracle)</legend>
                {!activeSubscription && excessProfiles > 0 && selectedPlan && (
                  <div className="cc-alert cc-alert-error" role="alert">
                    <p>
                      Tu cuenta tiene <strong>{activeProfilesCount}</strong> perfiles activos y el plan{' '}
                      <strong>{selectedPlan.name}</strong> permite máximo <strong>{selectedPlan.maxProfiles}</strong>.
                      Desactiva al menos <strong>{excessProfiles}</strong>{' '}
                      {excessProfiles === 1 ? 'perfil' : 'perfiles'} antes de contratar este plan.
                    </p>
                    <Link to="/profiles/manage" className="cc-btn cc-btn-ghost cc-btn-compact">
                      Ir a desactivar perfiles excedentes
                    </Link>
                  </div>
                )}
                <div className="cc-radio-group">
                  <label className="cc-radio-option">
                    <input
                      type="radio"
                      name="approvePayment"
                      value="true"
                      checked={approvePayment === true}
                      onChange={() => setApprovePayment(true)}
                    />
                    <span>Aprobar pago simulado (registra suscripción y pago juntos)</span>
                  </label>
                  <label className="cc-radio-option">
                    <input
                      type="radio"
                      name="approvePayment"
                      value="false"
                      checked={approvePayment === false}
                      onChange={() => setApprovePayment(false)}
                    />
                    <span>Rechazar pago simulado (prueba que no escribe nada en Oracle)</span>
                  </label>
                </div>

                <div className="cc-payment-actions">
                  <button
                    type="submit"
                    className="cc-btn cc-btn-primary"
                    disabled={purchasing || !selectedPlan || Boolean(activeSubscription) || excessProfiles > 0}
                  >
                    <CreditCard size={16} aria-hidden="true" />
                    <span>
                      {purchasing
                        ? 'Procesando transacción…'
                        : activeSubscription
                          ? 'Ya tienes una suscripción vigente'
                          : excessProfiles > 0
                            ? `Desactiva ${excessProfiles} perfil(es) primero`
                            : selectedPlan
                              ? `${approvePayment ? 'Pagar' : 'Simular rechazo'} ${formatCop(selectedPlan.price)} (${selectedPlan.name})`
                              : 'Contratar plan'}
                    </span>
                  </button>
                  <button
                    type="button"
                    className="cc-btn cc-btn-ghost"
                    onClick={() => {
                      setError(null);
                      refreshSession();
                    }}
                  >
                    <RefreshCw size={15} aria-hidden="true" />
                    <span>Actualizar estado</span>
                  </button>
                </div>
              </fieldset>
            </form>
          )}
        </section>

        <section className="cc-section" aria-labelledby={historyCaptionId}>
          <h2 id={historyCaptionId} className="cc-section-title">
            Historial de suscripciones y pagos ({subscriptionHistory.length})
          </h2>

          {subscriptionHistory.length === 0 ? (
            <p className="cc-muted-text">Aún no hay suscripciones ni pagos registrados en esta cuenta.</p>
          ) : (
            <div tabIndex={0} role="region" aria-labelledby={historyCaptionId} className="cc-table-wrapper">
              <table className="cc-data-table cc-history-table">
                <caption className="visually-hidden">Historial de suscripciones y pagos de la cuenta</caption>
                <thead>
                  <tr>
                    <th scope="col">Suscripción</th>
                    <th scope="col">Plan</th>
                    <th scope="col">Estado</th>
                    <th scope="col">Inicio</th>
                    <th scope="col">Fin (exclusivo)</th>
                    <th scope="col">Monto pagado</th>
                    <th scope="col">Referencia</th>
                  </tr>
                </thead>
                <tbody>
                  {subscriptionHistory.map((row) => (
                    <tr key={row.subscriptionId}>
                      <th scope="row">#{row.subscriptionId}</th>
                      <td>{row.planName}</td>
                      <td>
                        <span className={`cc-state-pill ${row.active ? 'is-active' : 'is-off'}`}>
                          {row.active ? 'Vigente' : 'Vencida'}
                        </span>
                      </td>
                      <td>{formatDate(row.startsAt)}</td>
                      <td>{formatDate(row.endsAt)}</td>
                      <td>{formatCop(row.paidAmount)}</td>
                      <td>
                        <code>{row.paymentReference}</code>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </main>
    </>
  );
}
