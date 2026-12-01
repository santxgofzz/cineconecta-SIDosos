package co.edu.icesi.cineconecta.report;

import java.time.LocalDate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

final class ReportDownload {
    private ReportDownload() {}

    static ReportPeriod period(Integer year, LocalDate from, LocalDate to) {
        try {
            ReportPeriod period = ReportPeriod.resolve(year, from, to);
            if (period == null) {
                throw new IllegalArgumentException("Selecciona un año o un rango de fechas.");
            }
            return period;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(BAD_REQUEST, ex.getMessage());
        }
    }

    static ResponseEntity<byte[]> attachment(byte[] body, MediaType mediaType, String fileName) {
        return ResponseEntity.ok().contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body);
    }
}
