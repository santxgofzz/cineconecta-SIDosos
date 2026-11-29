package co.edu.icesi.cineconecta.subscription;

import co.edu.icesi.cineconecta.common.error.ApiException;
import co.edu.icesi.cineconecta.subscription.BillingModels.Plan;
import co.edu.icesi.cineconecta.subscription.BillingModels.PurchaseRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingConcurrencyRulesTest {
    @Mock BillingRepository repository;
    BillingService billing;

    @BeforeEach
    void preparar() {
        billing = new BillingService(repository,
                Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void esperaAgotadaDevuelveConflictoSinEscrituras() {
        when(repository.lockAccount(17L)).thenThrow(new CannotAcquireLockException("oracle ocupado"));
        ApiException error = assertThrows(ApiException.class,
                () -> billing.purchase(17L, new PurchaseRequest(3L, true)));
        assertEquals("PURCHASE_BUSY", error.code());
        verify(repository).lockAccount(17L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void seBloqueaLaCuentaAntesDeConsultarCuposYPagos() {
        when(repository.lockAccount(17L)).thenReturn(true);
        when(repository.findPlan(3L)).thenReturn(Optional.of(
                new Plan(3L, "Basico", new BigDecimal("29900.00"), 2)));
        when(repository.nextSubscriptionId()).thenReturn(100L);
        when(repository.nextPaymentId()).thenReturn(200L);
        when(repository.countPaymentsForSubscription(100L)).thenReturn(1);

        billing.purchase(17L, new PurchaseRequest(3L, true));
        InOrder orden = inOrder(repository);
        orden.verify(repository).lockAccount(17L);
        orden.verify(repository).findPlan(3L);
        orden.verify(repository).hasOverlappingSubscription(eq(17L), any(), any());
        orden.verify(repository).countActiveProfiles(17L);
        orden.verify(repository).nextSubscriptionId();
        orden.verify(repository).nextPaymentId();
        orden.verify(repository).insertSubscription(eq(100L), eq(17L), eq(3L), any(), any());
        orden.verify(repository).insertPayment(eq(200L), eq(100L),
                eq(new BigDecimal("29900.00")), anyString(), any());
        orden.verify(repository).countPaymentsForSubscription(100L);
        orden.verifyNoMoreInteractions();
    }
}
