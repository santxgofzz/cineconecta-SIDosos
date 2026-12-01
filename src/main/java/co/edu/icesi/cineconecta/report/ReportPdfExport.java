package co.edu.icesi.cineconecta.report;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Component
final class ReportPdfExport {
    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");
    private final SpringTemplateEngine templates;

    ReportPdfExport(SpringTemplateEngine templates) {
        this.templates = templates;
    }

    byte[] revenue(ReportPeriod period, PlanRevenueReport report) throws IOException {
        Context context = context(period, "Ingresos y suscripciones por plan");
        context.setVariable("revenue", report);
        return render(context);
    }

    byte[] consumption(ReportPeriod period, ConsumptionReport report) throws IOException {
        Context context = context(period, "Consumo por plan histórico");
        context.setVariable("consumption", report);
        return render(context);
    }

    private static Context context(ReportPeriod period, String title) {
        Context context = new Context(COLOMBIA);
        context.setVariable("title", title);
        context.setVariable("year", period.anio());
        context.setVariable("from", period.desde());
        context.setVariable("to", period.hasta());
        return context;
    }

    private byte[] render(Context context) throws IOException {
        String html = templates.process("report/pdf", context);
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            new PdfRendererBuilder().withHtmlContent(html, null).toStream(output).run();
            return output.toByteArray();
        }
    }
}
