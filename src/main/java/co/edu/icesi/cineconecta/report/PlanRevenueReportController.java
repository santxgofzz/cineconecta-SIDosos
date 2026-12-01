package co.edu.icesi.cineconecta.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Controller
public class PlanRevenueReportController {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlanRevenueReportController.class);
    private final PlanRevenueReportService service;
    private final ReportPdfExport pdf;

    public PlanRevenueReportController(PlanRevenueReportService service, ReportPdfExport pdf) {
        this.service = service;
        this.pdf = pdf;
    }

    /** Mantiene el enlace previo sin exponer el contenido del informe. */
    @GetMapping("/reportes/ingresos-por-plan")
    public String redirigirRutaAnterior() {
        return "redirect:/admin/reportes/ingresos-por-plan";
    }

    @GetMapping("/admin/reportes/ingresos-por-plan")
    public String ingresosPorPlan(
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
        } catch (DataAccessException ex) {
            LOGGER.warn("No se pudo consultar Oracle para el informe de ingresos por plan.", ex);
            model.addAttribute("error", "No fue posible consultar Oracle. Verifica la conexión e intenta de nuevo.");
        }

        return "report/ingresos-por-plan";
    }

    @GetMapping("/admin/reportes/ingresos-por-plan.csv")
    public ResponseEntity<byte[]> descargarCsv(
            @RequestParam(name = "anio", required = false) Integer anio,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        ReportPeriod period = ReportDownload.period(anio, desde, hasta);

        final PlanRevenueReport informe;
        try {
            informe = service.generate(period.desde(), period.hasta());
        } catch (DataAccessException ex) {
            LOGGER.warn("No se pudo exportar el informe de ingresos por plan desde Oracle.", ex);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,
                    "No fue posible consultar Oracle. Intenta de nuevo más tarde.");
        }
        List<String> rows = new ArrayList<>();
        rows.add(ReportCsvExport.row("Plan", "Ingresos (COP)", "Suscripciones adquiridas"));
        for (PlanRevenueReportRow resultado : informe.filas()) {
            rows.add(ReportCsvExport.row(
                    resultado.nombrePlan(), resultado.ingresos(), resultado.cantidadSuscripciones()));
        }
        rows.add(ReportCsvExport.row("Total", informe.ingresosTotales(), informe.suscripcionesTotales()));

        byte[] body = ReportCsvExport.document(rows).getBytes(StandardCharsets.UTF_8);
        String fileName = "ingresos-por-plan-" + period.fileSuffix() + ".csv";
        return ReportDownload.attachment(body, MediaType.parseMediaType("text/csv;charset=UTF-8"), fileName);
    }

    @GetMapping("/admin/reportes/ingresos-por-plan.pdf")
    public ResponseEntity<byte[]> descargarPdf(
            @RequestParam(name = "anio", required = false) Integer anio,
            @RequestParam(name = "desde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(name = "hasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        ReportPeriod period = ReportDownload.period(anio, desde, hasta);
        try {
            PlanRevenueReport report = service.generate(period.desde(), period.hasta());
            return ReportDownload.attachment(pdf.revenue(period, report), MediaType.APPLICATION_PDF,
                    "ingresos-por-plan-" + period.fileSuffix() + ".pdf");
        } catch (DataAccessException ex) {
            LOGGER.warn("No se pudo consultar Oracle para exportar el informe en PDF.", ex);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "No fue posible consultar Oracle.");
        } catch (IOException ex) {
            LOGGER.error("No se pudo generar el informe en PDF.", ex);
            throw new ResponseStatusException(INTERNAL_SERVER_ERROR, "No fue posible generar el PDF.");
        }
    }

}
