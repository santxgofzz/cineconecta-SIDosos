package co.edu.icesi.cineconecta.report;

import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;

record ReportPeriod(LocalDate desde, LocalDate hasta, Integer anio) {
    static final int MAX_YEAR = 9998; // The following January must also fit in Oracle.

    static int currentYear() {
        return Year.now(ZoneId.of("America/Bogota")).getValue();
    }

    static ReportPeriod resolve(Integer anio, LocalDate desde, LocalDate hasta) {
        if (anio != null) {
            if (desde != null || hasta != null) {
                throw new IllegalArgumentException("Selecciona un año o un rango de fechas.");
            }
            if (anio < 1 || anio > MAX_YEAR) {
                throw new IllegalArgumentException("Selecciona un año entre 1 y " + MAX_YEAR + ".");
            }
            Year year = Year.of(anio);
            return new ReportPeriod(year.atDay(1), year.atMonth(12).atEndOfMonth(), anio);
        }
        if (desde == null && hasta == null) {
            return null;
        }
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Selecciona las dos fechas para generar el informe.");
        }
        if (hasta.isBefore(desde) || LocalDate.MAX.equals(hasta)) {
            throw new IllegalArgumentException("La fecha final debe ser igual o posterior a la inicial y permitir calcular el día siguiente.");
        }
        return new ReportPeriod(desde, hasta, null);
    }

    String fileSuffix() {
        return anio == null ? desde + "-" + hasta : anio.toString();
    }
}
