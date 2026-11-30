package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;

public record ConsumptionBar(String etiqueta, BigDecimal minutos, String minutosFormateados,
                             int porcentaje, String cssClass) {
}
