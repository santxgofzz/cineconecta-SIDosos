package co.edu.icesi.cineconecta.report;

import co.edu.icesi.cineconecta.config.AdminSecurityConfig;
import co.edu.icesi.cineconecta.config.SecurityConfig;
import co.edu.icesi.cineconecta.persistence.mongo.repository.AdminUserRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {PlanRevenueReportController.class, ConsumptionReportController.class,
        AdminReportCenterController.class},
        excludeAutoConfiguration = org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration.class)
@Import({AdminSecurityConfig.class, SecurityConfig.class, ReportPdfExport.class})
class AdministrativeReportsControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminUserRepository adminUsers;
    @MockitoBean PlanRevenueReportService revenue;
    @MockitoBean ConsumptionReportService consumption;

    private PlanRevenueReport revenueReport;
    private ConsumptionReport consumptionReport;

    @BeforeEach
    void setUp() {
        revenueReport = PlanRevenueReport.from(List.of(
                new PlanRevenueReportRow(2, "Familiar", new BigDecimal("99800.00"), 2),
                new PlanRevenueReportRow(3, "Premium", BigDecimal.ZERO, 0)));
        var row = new ConsumptionReportRow(2L, "Familiar", "Película", 1, 60, 1);
        consumptionReport = new ConsumptionReport(List.of(row), 1, 60, 1, "movie", "Familiar", 0,
                List.of(new ConsumptionPlanChart("Familiar", List.of(
                        new ConsumptionBar("Película", new BigDecimal("1.00"), "1,00", 100, "movie")))),
                List.of(new ConsumptionBar("Película", new BigDecimal("1.00"), "1,00", 100, "movie")),
                List.of(new ConsumptionProfileBar("Familiar", 1, 100)));
        when(revenue.generate(any(), any())).thenReturn(revenueReport);
        when(consumption.generate(any(), any())).thenReturn(consumptionReport);
    }

    @Test
    void reportsAndCsvRequireAdministratorRole() throws Exception {
        for (String path : List.of("/admin/reportes", "/admin/reportes/ingresos-por-plan",
                "/admin/reportes/consumo-por-plan", "/admin/reportes/ingresos-por-plan.csv",
                "/admin/reportes/consumo-por-plan.csv", "/admin/reportes/ingresos-por-plan.pdf",
                "/admin/reportes/consumo-por-plan.pdf")) {
            mvc.perform(get(path).param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                    .andExpect(status().is3xxRedirection());
            mvc.perform(get(path).with(user("titular").roles("CUSTOMER"))
                            .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(revenue, consumption);
    }

    @Test
    void adminViewsUseTheReportRowsForTableAndCharts() throws Exception {
        mvc.perform(get("/admin/reportes/ingresos-por-plan").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ingresos totales")))
                .andExpect(content().string(containsString("COP 99.800")))
                .andExpect(content().string(containsString("Suscripciones adquiridas por plan")))
                .andExpect(content().string(containsString("Familiar")));

        mvc.perform(get("/admin/reportes/consumo-por-plan").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1,00")))
                .andExpect(content().string(containsString("Minutos visualizados por plan y tipo")))
                .andExpect(content().string(containsString("Perfiles distintos por plan")))
                .andExpect(content().string(containsString("Película")));
        verify(revenue).generate(java.time.LocalDate.parse("2026-11-01"), java.time.LocalDate.parse("2026-11-30"));
        verify(consumption).generate(java.time.LocalDate.parse("2026-11-01"), java.time.LocalDate.parse("2026-11-30"));
    }

    @Test
    void csvExportsIncludeCopMinutesAndTheSameTotalsAsTheReport() throws Exception {
        mvc.perform(get("/admin/reportes/ingresos-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("ingresos-por-plan-2026-11-01-2026-11-30.csv")))
                .andExpect(content().string(containsString("Ingresos (COP)")))
                .andExpect(content().string(containsString("\"Familiar\",\"99800.00\",\"2\"")))
                .andExpect(content().string(containsString("\"Total\",\"99800.00\",\"2\"")));

        mvc.perform(get("/admin/reportes/consumo-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("consumo-por-plan-2026-11-01-2026-11-30.csv")))
                .andExpect(content().string(containsString("Minutos visualizados")))
                .andExpect(content().string(containsString("1.00")))
                .andExpect(content().string(containsString("Perfiles distintos")));
    }

    @Test
    void annualPagesAndExportsUseTheWholeCalendarYear() throws Exception {
        for (String report : List.of("ingresos-por-plan", "consumo-por-plan")) {
            String path = "/admin/reportes/" + report;
            mvc.perform(get(path).with(user("admin").roles("ADMIN")).param("anio", "2024"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Año 2024")))
                    .andExpect(content().string(containsString("Elegir un rango personalizado")))
                    .andExpect(content().string(containsString(report + ".csv?anio=2024")))
                    .andExpect(content().string(containsString("report-chart-axis")));
            mvc.perform(get(path + ".csv").with(user("admin").roles("ADMIN")).param("anio", "2024"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", containsString(report + "-2024.csv")));
        }
        LocalDate firstDay = LocalDate.of(2024, 1, 1);
        LocalDate lastDay = LocalDate.of(2024, 12, 31);
        verify(revenue, times(2)).generate(firstDay, lastDay);
        verify(consumption, times(2)).generate(firstDay, lastDay);
    }

    @Test
    void pdfExportsContainActualReportDataAndTheSelectedPeriod() throws Exception {
        var annual = mvc.perform(get("/admin/reportes/ingresos-por-plan.pdf").with(user("admin").roles("ADMIN"))
                        .param("anio", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", containsString("ingresos-por-plan-2026.pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        try (var pdf = Loader.loadPDF(annual)) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Año 2026", "Familiar", "99.800",
                    "Ingresos por plan (COP)", "Total");
        }
        verify(revenue).generate(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        var custom = mvc.perform(get("/admin/reportes/consumo-por-plan.pdf").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("consumo-por-plan-2026-11-01-2026-11-30.pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        try (var pdf = Loader.loadPDF(custom)) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("2026-11-01 a 2026-11-30", "Familiar",
                    "Película", "Minutos visualizados por plan y tipo", "Total");
        }
        verify(consumption).generate(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
    }

    @Test
    void invalidOrMixedYearsDoNotConsultTheDatabases() throws Exception {
        mvc.perform(get("/admin/reportes/ingresos-por-plan").with(user("admin").roles("ADMIN"))
                        .param("anio", "2026").param("desde", "2026-11-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Selecciona un año o un rango de fechas")));
        mvc.perform(get("/admin/reportes/consumo-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("anio", "9999"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/admin/reportes/ingresos-por-plan.pdf").with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(revenue, consumption);
    }

    @Test
    void reportShowsEveryPlanTiedAtTheTop() throws Exception {
        when(revenue.generate(any(), any())).thenReturn(PlanRevenueReport.from(List.of(
                new PlanRevenueReportRow(3, "Premium", new BigDecimal("99800"), 2),
                new PlanRevenueReportRow(2, "Familiar", new BigDecimal("99800.00"), 2))));
        mvc.perform(get("/admin/reportes/ingresos-por-plan").with(user("admin").roles("ADMIN"))
                        .param("anio", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Empate: Familiar, Premium")));
    }

    @Test
    void invalidRangesAreRejectedOrRenderedWithoutQuerying() throws Exception {
        mvc.perform(get("/admin/reportes/ingresos-por-plan").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-30").param("hasta", "2026-11-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La fecha final debe ser igual o posterior")));
        mvc.perform(get("/admin/reportes/consumo-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-30").param("hasta", "2026-11-01"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(revenue, consumption);
    }

    @Test
    void connectionErrorsAreGenericForPagesAndCsv() throws Exception {
        when(revenue.generate(any(), any())).thenThrow(new DataAccessResourceFailureException("ORA-12345 internal"));
        mvc.perform(get("/admin/reportes/ingresos-por-plan").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No fue posible consultar Oracle")))
                .andExpect(content().string(not(containsString("ORA-12345"))));
        mvc.perform(get("/admin/reportes/ingresos-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(not(containsString("ORA-12345"))));

        when(consumption.generate(any(), any())).thenThrow(new DataAccessResourceFailureException("Mongo timeout internal"));
        mvc.perform(get("/admin/reportes/consumo-por-plan").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No fue posible consultar Oracle o MongoDB")))
                .andExpect(content().string(not(containsString("Mongo timeout internal"))));
        mvc.perform(get("/admin/reportes/consumo-por-plan.csv").with(user("admin").roles("ADMIN"))
                        .param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(not(containsString("Mongo timeout internal"))));
    }
}
