package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

        String consumptionHtml = requestAdminReport("/admin/reportes/consumo-por-plan");
        assertTrue(consumptionHtml.contains("Minutos visualizados por plan y tipo"));
        assertTrue(consumptionHtml.contains("Perfiles distintos por plan"));
        assertTrue(consumptionHtml.contains("Referencias que requieren revisión"));
        writeStandaloneView("consumo-por-plan-real.html", consumptionHtml);
    }

    private String requestAdminReport(String path) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .with(user("visual-evidence").roles("ADMIN"))
                        .param("desde", "2026-11-01")
                        .param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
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
