package co.edu.icesi.cineconecta.report;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.mongodb.MongoException;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Controller
public class ConsumptionReportController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ConsumptionReportController.class);
    private final ConsumptionReportService service;

    public ConsumptionReportController(ConsumptionReportService service) {
        this.service = service;
    }

    @GetMapping("/admin/reportes/consumo-por-plan")
    public String consumoPorPlan(
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Model model) {
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);

        if (desde == null && hasta == null) {
            return "report/consumo-por-plan";
        }
        if (desde == null || hasta == null) {
            model.addAttribute("error", "Selecciona las dos fechas para generar el informe.");
        } else if (!validRange(desde, hasta)) {
            model.addAttribute("error", "La fecha final debe ser igual o posterior a la inicial.");
        } else {
            try {
                model.addAttribute("informe", service.generate(desde, hasta));
            } catch (DataAccessException | MongoException ex) {
                LOGGER.warn("No se pudieron consultar Oracle y MongoDB para el informe de consumo por plan.", ex);
                model.addAttribute("error", "No fue posible consultar Oracle o MongoDB. Verifica las conexiones e intenta de nuevo.");
            }
        }

        return "report/consumo-por-plan";
    }

    @GetMapping("/admin/reportes/consumo-por-plan.csv")
    public ResponseEntity<byte[]> descargarCsv(
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        if (desde == null || hasta == null || !validRange(desde, hasta)) {
            throw new ResponseStatusException(BAD_REQUEST, "Selecciona un rango de fechas válido.");
        }

        final ConsumptionReport report;
        try {
            report = service.generate(desde, hasta);
        } catch (DataAccessException | MongoException ex) {
            LOGGER.warn("No se pudo exportar el informe de consumo por plan desde Oracle y MongoDB.", ex);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,
                    "No fue posible consultar Oracle o MongoDB. Intenta de nuevo más tarde.");
        }
        byte[] body = toCsv(report).getBytes(StandardCharsets.UTF_8);
        String fileName = "consumo-por-plan-" + desde + "-" + hasta + ".csv";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body);
    }

    private static String toCsv(ConsumptionReport report) {
        List<String> rows = new ArrayList<>();
        rows.add(ReportCsvExport.row("Plan histórico", "Tipo de contenido", "Sesiones",
                "Segundos consumidos", "Minutos visualizados", "Perfiles distintos"));
        for (ConsumptionReportRow row : report.filas()) {
            rows.add(ReportCsvExport.row(row.nombrePlan(), row.tipoContenido(), row.sesiones(),
                    row.segundosConsumidos(), row.minutosVisualizados(), row.perfilesUnicos()));
        }
        rows.add(ReportCsvExport.row("Total", "", report.sesionesTotales(), report.segundosTotales(),
                report.minutosTotales(), report.perfilesUnicos()));
        return ReportCsvExport.document(rows);
    }

    private static boolean validRange(LocalDate desde, LocalDate hasta) {
        return !hasta.isBefore(desde) && !LocalDate.MAX.equals(hasta);
    }
}
