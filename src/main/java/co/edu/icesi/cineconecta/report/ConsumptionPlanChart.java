package co.edu.icesi.cineconecta.report;

import java.util.List;

public record ConsumptionPlanChart(String nombrePlan, List<ConsumptionBar> tipos) {
    public ConsumptionPlanChart {
        tipos = List.copyOf(tipos);
    }
}
