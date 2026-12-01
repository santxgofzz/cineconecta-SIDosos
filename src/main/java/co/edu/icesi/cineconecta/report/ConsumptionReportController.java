package co.edu.icesi.cineconecta.report;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.mongodb.MongoException;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Controller
public class ConsumptionReportController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ConsumptionReportController.class);
    private final ConsumptionReportService service;
    private final ReportPdfExport pdf;

    public ConsumptionReportController(ConsumptionReportService service, ReportPdfExport pdf) {
        this.service = service;
        this.pdf = pdf;
    }

    @GetMapping("/admin/reportes/consumo-por-plan")
    public String consumoPorPlan(
            @RequestParam(name = "anio", required = false) Integer anio,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Model model) {
        model.addAttribute("anio", anio);
        model.addAttribute("anioSugerido", ReportPeriod.currentYear());
        model.addAttribute("anioMaximo", ReportPeriod.MAX_YEAR);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        try {
            ReportPeriod period = ReportPeriod.resolve(anio, desde, hasta);
            if (period != null) {
                model.addAttribute("desde", period.desde());
                model.addAttribute("hasta", period.hasta());
                model.addAttribute("informe", service.generate(period.desde(), period.hasta()));
            }
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        } catch (DataAccessException | MongoException ex) {
            LOGGER.warn("No se pudieron consultar Oracle y MongoDB para el informe de consumo por plan.", ex);
            model.addAttribute("error", "No fue posible consultar Oracle o MongoDB. Verifica las conexiones e intenta de nuevo.");
        }

        return "report/consumo-por-plan";
    }

    @GetMapping("/admin/reportes/consumo-por-plan.csv")
    public ResponseEntity<byte[]> descargarCsv(
            @RequestParam(name = "anio", required = false) Integer anio,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        ReportPeriod period = ReportDownload.period(anio, desde, hasta);

        final ConsumptionReport report;
        try {
            report = service.generate(period.desde(), period.hasta());
        } catch (DataAccessException | MongoException ex) {
            LOGGER.warn("No se pudo exportar el informe de consumo por plan desde Oracle y MongoDB.", ex);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,
                    "No fue posible consultar Oracle o MongoDB. Intenta de nuevo más tarde.");
        }
        byte[] body = toCsv(report).getBytes(StandardCharsets.UTF_8);
        String fileName = "consumo-por-plan-" + period.fileSuffix() + ".csv";
        return ReportDownload.attachment(body, MediaType.parseMediaType("text/csv;charset=UTF-8"), fileName);
    }

    @GetMapping("/admin/reportes/consumo-por-plan.pdf")
    public ResponseEntity<byte[]> descargarPdf(
            @RequestParam(name = "anio", required = false) Integer anio,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        ReportPeriod period = ReportDownload.period(anio, desde, hasta);
        try {
            ConsumptionReport report = service.generate(period.desde(), period.hasta());
            return ReportDownload.attachment(pdf.consumption(period, report), MediaType.APPLICATION_PDF,
                    "consumo-por-plan-" + period.fileSuffix() + ".pdf");
        } catch (DataAccessException | MongoException ex) {
            LOGGER.warn("No se pudo consultar Oracle o MongoDB para exportar el informe en PDF.", ex);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "No fue posible consultar Oracle o MongoDB.");
        } catch (IOException ex) {
            LOGGER.error("No se pudo generar el informe en PDF.", ex);
            throw new ResponseStatusException(INTERNAL_SERVER_ERROR, "No fue posible generar el PDF.");
        }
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

}
