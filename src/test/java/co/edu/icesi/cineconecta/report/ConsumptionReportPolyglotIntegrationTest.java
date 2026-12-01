package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Read-only integration of the consumption report across the configured MongoDB and Oracle sources. */
@SpringBootTest(properties = {
        "cineconecta.mongo.ensure-indexes=false",
        "server.port=0"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "RUN_REPORT_POLYGLOT_IT", matches = "(?i)true")
class ConsumptionReportPolyglotIntegrationTest {
    private static final Logger log = LoggerFactory.getLogger(ConsumptionReportPolyglotIntegrationTest.class);

    @Autowired
    private ConsumptionReportService service;

    @Autowired
    private MockMvc mvc;

    @Test
    void aggregatesMongoSessionsAndResolvesHistoricalPlansFromOracle() {
        ConsumptionReport report = service.generate(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertNotNull(report);
        assertEquals(report.sesionesTotales(), report.filas().stream()
                .mapToLong(ConsumptionReportRow::sesiones).sum());
        assertEquals(report.segundosTotales(), report.filas().stream()
                .mapToLong(ConsumptionReportRow::segundosConsumidos).sum());
        assertTrue(report.filas().stream().allMatch(row ->
                row.sesiones() >= 0 && row.segundosConsumidos() >= 0 && row.perfilesUnicos() >= 0));
        log.info("Polyglot report read-only evidence: rows={}, sessions={}, watchedSeconds={}, distinctProfiles={}, unresolvedSubscriptions={}",
                report.filas().size(), report.sesionesTotales(), report.segundosTotales(),
                report.perfilesUnicos(), report.suscripcionesSinPlan());
    }

    @Test
    void rendersRealAdministrativeReportViewsForScreenshotEvidence() throws Exception {
        String revenueHtml = requestAdminReport("/admin/reportes/ingresos-por-plan");
        assertTrue(revenueHtml.contains("Ingresos totales"));
        assertTrue(revenueHtml.contains("Suscripciones adquiridas por plan"));
        writeStandaloneView("ingresos-por-plan-real.html", revenueHtml);

        var consumptionResult = requestAdminReportResult("/admin/reportes/consumo-por-plan", "2026-11-01", "2026-11-30");
        String consumptionHtml = consumptionResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        var consumption = (ConsumptionReport) consumptionResult.getModelAndView().getModel().get("informe");
        assertTrue(consumptionHtml.contains("Minutos visualizados por plan y tipo"));
        assertTrue(consumptionHtml.contains("Perfiles distintos por plan"));
        assertEquals(consumption.suscripcionesSinPlan() > 0,
                consumptionHtml.contains("Referencias que requieren revisión"));
        writeStandaloneView("consumo-por-plan-real.html", consumptionHtml);
    }

    @Test
    void exportsFilteredRealReportRowsAndTotalsAsCsv() throws Exception {
        String desde = "2026-11-01";
        String hasta = "2026-11-30";

        MvcResult revenuePage = requestAdminReportResult("/admin/reportes/ingresos-por-plan", desde, hasta);
        PlanRevenueReport revenue = (PlanRevenueReport) revenuePage.getModelAndView().getModel().get("informe");
        assertNotNull(revenue);
        List<String> expectedRevenueRows = new ArrayList<>();
        expectedRevenueRows.add(ReportCsvExport.row("Plan", "Ingresos (COP)", "Suscripciones adquiridas"));
        revenue.filas().forEach(row -> expectedRevenueRows.add(
                ReportCsvExport.row(row.nombrePlan(), row.ingresos(), row.cantidadSuscripciones())));
        expectedRevenueRows.add(ReportCsvExport.row("Total", revenue.ingresosTotales(), revenue.suscripcionesTotales()));
        String revenueCsv = requestAdminCsv("/admin/reportes/ingresos-por-plan.csv", desde, hasta,
                "ingresos-por-plan-" + desde + "-" + hasta + ".csv");
        assertEquals(ReportCsvExport.document(expectedRevenueRows), revenueCsv);

        MvcResult consumptionPage = requestAdminReportResult("/admin/reportes/consumo-por-plan", desde, hasta);
        ConsumptionReport consumption = (ConsumptionReport) consumptionPage.getModelAndView().getModel().get("informe");
        assertNotNull(consumption);
        List<String> expectedConsumptionRows = new ArrayList<>();
        expectedConsumptionRows.add(ReportCsvExport.row("Plan histórico", "Tipo de contenido", "Sesiones",
                "Segundos consumidos", "Minutos visualizados", "Perfiles distintos"));
        consumption.filas().forEach(row -> expectedConsumptionRows.add(ReportCsvExport.row(
                row.nombrePlan(), row.tipoContenido(), row.sesiones(), row.segundosConsumidos(),
                row.minutosVisualizados(), row.perfilesUnicos())));
        expectedConsumptionRows.add(ReportCsvExport.row("Total", "", consumption.sesionesTotales(),
                consumption.segundosTotales(), consumption.minutosTotales(), consumption.perfilesUnicos()));
        String consumptionCsv = requestAdminCsv("/admin/reportes/consumo-por-plan.csv", desde, hasta,
                "consumo-por-plan-" + desde + "-" + hasta + ".csv");
        assertEquals(ReportCsvExport.document(expectedConsumptionRows), consumptionCsv);
        assertTrue(consumptionCsv.contains("\"Minutos visualizados\""));
    }

    private String requestAdminReport(String path) throws Exception {
        return requestAdminReportResult(path, "2026-11-01", "2026-11-30")
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MvcResult requestAdminReportResult(String path, String desde, String hasta) throws Exception {
        return mvc.perform(get(path)
                        .with(user("visual-evidence").roles("ADMIN"))
                        .param("desde", desde)
                        .param("hasta", hasta))
                .andExpect(status().isOk())
                .andReturn();
    }

    private String requestAdminCsv(String path, String desde, String hasta, String expectedFileName) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .with(user("visual-evidence").roles("ADMIN"))
                        .param("desde", desde)
                        .param("hasta", hasta))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString(expectedFileName)))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    private static void writeStandaloneView(String fileName, String renderedHtml) throws IOException {
        Path staticCss = Path.of("src/main/resources/static/css");
        String styles = List.of("site.css", "catalog.css", "reports.css").stream()
                .map(name -> {
                    try {
                        return "<style>" + Files.readString(staticCss.resolve(name), StandardCharsets.UTF_8)
                                + "</style>";
                    } catch (IOException ex) {
                        throw new java.io.UncheckedIOException(ex);
                    }
                })
                .collect(Collectors.joining("\n"));
        String standalone = renderedHtml
                .replaceAll("<link[^>]+/css/(site|catalog|reports)\\.css[^>]*>", "")
                .replaceAll("<script[^>]+/js/(catalog|reports)\\.js[^>]*></script>", "")
                .replace("</head>", "<link rel=\"icon\" href=\"data:,\">\n" + styles + "\n</head>");
        Path directory = Path.of("target", "report-evidence");
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(fileName), standalone, StandardCharsets.UTF_8);
    }
}
