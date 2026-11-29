package co.edu.icesi.cineconecta.subscription;

import co.edu.icesi.cineconecta.subscription.BillingModels.Plan;
import co.edu.icesi.cineconecta.subscription.BillingModels.PurchaseRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingPaymentInvariantTest {
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    @Mock BillingRepository repository;
    private BillingService billing;

    @BeforeEach
    void configurar() {
        billing = new BillingService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void compraLista(int cantidadPagos) {
        when(repository.lockAccount(17L)).thenReturn(true);
        when(repository.findPlan(3L)).thenReturn(Optional.of(
                new Plan(3L, "Basico", new BigDecimal("29900.00"), 2)));
        when(repository.nextSubscriptionId()).thenReturn(100L);
        when(repository.nextPaymentId()).thenReturn(200L);
        when(repository.countPaymentsForSubscription(100L)).thenReturn(cantidadPagos);
    }

    @Test
    void unPagoPermiteConfirmarCompra() {
        compraLista(1);
        var recibo = billing.purchase(17L, new PurchaseRequest(3L, true));
        assertEquals(100L, recibo.subscriptionId());
        verify(repository, times(1)).insertPayment(eq(200L), eq(100L),
                eq(new BigDecimal("29900.00")), anyString(), eq(NOW));
        verify(repository).countPaymentsForSubscription(100L);
    }

    @Test
    void siNoQuedoPagoNoSeConfirmaLaCompra() {
        compraLista(0);
        assertThrows(IllegalStateException.class,
                () -> billing.purchase(17L, new PurchaseRequest(3L, true)));
        verify(repository).insertSubscription(eq(100L), eq(17L), eq(3L), any(), any());
        verify(repository).countPaymentsForSubscription(100L);
    }

    @Test
    void siAparecenDosPagosNoSeConfirmaLaCompra() {
        compraLista(2);
        assertThrows(IllegalStateException.class,
                () -> billing.purchase(17L, new PurchaseRequest(3L, true)));
        verify(repository).countPaymentsForSubscription(100L);
    }
}
