import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verificador independiente de T-invariantes y resumen de ejecucion sobre logs de la Red de Petri.
 * Uso: java ReScript.java <ruta_log> [total_esperado]
 */
public class ReScript {

    private static final int TRANSICIONES_ESPERADAS = 10; // T0..T9
    private static final Pattern P_TOKEN_TRANSICION = Pattern.compile("\\bT(\\d+)\\b");

    // Regex para Invariante 1 (Tarjeta: T0 T1 T2 T3 T9)
    private static final Pattern P_TARJETA = Pattern.compile(
        "\\bT0\\b((?:(?!\\bT0\\b).)*?)\\bT1\\b((?:(?!\\bT2\\b).)*?)\\bT2\\b((?:(?!\\bT3\\b).)*?)\\bT3\\b((?:(?!\\bT9\\b).)*?)\\bT9\\b"
    );

    // Regex para Invariante 2 (Alto Riesgo: T0 T4 T5 T9)
    private static final Pattern P_ALTO_RIESGO = Pattern.compile(
        "\\bT0\\b((?:(?!\\bT0\\b).)*?)\\bT4\\b((?:(?!\\bT5\\b).)*?)\\bT5\\b((?:(?!\\bT9\\b).)*?)\\bT9\\b"
    );

    // Regex para Invariante 3 (Transferencia: T0 T6 T7 T8 T9)
    private static final Pattern P_TRANSFERENCIA = Pattern.compile(
        "\\bT0\\b((?:(?!\\bT0\\b).)*?)\\bT6\\b((?:(?!\\bT7\\b).)*?)\\bT7\\b((?:(?!\\bT8\\b).)*?)\\bT8\\b((?:(?!\\bT9\\b).)*?)\\bT9\\b"
    );

    public static void main(String[] args) {
        String logFilePath;
        int totalEsperado = -1;

        if (args.length > 0 && !args[0].isBlank()) {
            logFilePath = args[0];
        } else {
            System.out.print("Ingresá la ruta del archivo de log: ");
            try (Scanner sc = new Scanner(System.in)) {
                logFilePath = sc.nextLine().trim().replace("\"", "");
            }
        }

        if (args.length > 1 && !args[1].isBlank()) {
            try {
                totalEsperado = Integer.parseInt(args[1].trim());
                if (totalEsperado <= 0) {
                    System.err.println("El total esperado debe ser mayor que 0.");
                    System.exit(1);
                }
            } catch (NumberFormatException e) {
                System.err.println("Total esperado inválido: " + args[1]);
                System.exit(1);
            }
        }

        Path path = Path.of(logFilePath);
        if (!Files.exists(path)) {
            System.err.println("No se encontró el archivo: " + logFilePath);
            System.exit(1);
        }
        if (!Files.isRegularFile(path)) {
            System.err.println("La ruta indicada no es un archivo (¿pasaste una carpeta?): " + logFilePath);
            System.exit(1);
        }

        DatosLog datos = leerLog(logFilePath);
        ResultadoConteo res = reducirSecuencia(datos.secuencia, totalEsperado);
        imprimirReporte(logFilePath, datos, res, totalEsperado);

        if (!res.valido) {
            System.exit(2);
        }
    }

    /** Procesa un archivo de log completo devolviendo el resumen de reducción. */
    public static ResultadoConteo procesarLog(String logFilePath) {
        return procesarLog(logFilePath, -1);
    }

    /** Procesa un archivo de log exigiendo opcionalmente un total exacto de invariantes. */
    public static ResultadoConteo procesarLog(String logFilePath, int totalEsperado) {
        DatosLog datos = leerLog(logFilePath);
        return reducirSecuencia(datos.secuencia, totalEsperado);
    }

    /**
     * Lee el archivo de log extrayendo la secuencia de transiciones, conteos por transición,
     * timestamps (si existen) y eventuales tokens desconocidos.
     */
    public static DatosLog leerLog(String logFilePath) {
        StringBuilder sb = new StringBuilder();
        int[] conteoPorTransicion = new int[TRANSICIONES_ESPERADAS];
        List<String> transicionesDesconocidas = new ArrayList<>();
        int totalDisparos = 0;
        Long primerTimestamp = null;
        Long ultimoTimestamp = null;

        try (BufferedReader reader = new BufferedReader(new FileReader(logFilePath, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                Matcher matcher = P_TOKEN_TRANSICION.matcher(trimmed);
                int encontradosEnLinea = 0;
                while (matcher.find()) {
                    encontradosEnLinea++;
                    String token = "T" + matcher.group(1);
                    sb.append(token).append(' ');
                    totalDisparos++;

                    int indice = Integer.parseInt(matcher.group(1));
                    if (indice >= 0 && indice < TRANSICIONES_ESPERADAS) {
                        conteoPorTransicion[indice]++;
                    } else {
                        transicionesDesconocidas.add(token);
                    }
                }

                // Si la línea tiene el formato estándar "T<n> <timestamp>", captura el instante temporal
                if (encontradosEnLinea == 1) {
                    Long ts = extraerTimestamp(trimmed);
                    if (ts != null) {
                        if (primerTimestamp == null) {
                            primerTimestamp = ts;
                        }
                        ultimoTimestamp = ts;
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al leer el archivo de log en: " + logFilePath, e);
        }

        return new DatosLog(
            sb.toString(),
            totalDisparos,
            conteoPorTransicion,
            transicionesDesconocidas,
            primerTimestamp,
            ultimoTimestamp
        );
    }

    private static Long extraerTimestamp(String trimmedLine) {
        String[] partes = trimmedLine.split("\\s+");
        if (partes.length < 2) {
            return null;
        }
        try {
            return Long.parseLong(partes[1]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Reduce iterativamente la secuencia de transiciones sin exigir total fijo. */
    public static ResultadoConteo reducirSecuencia(String secuencia) {
        return reducirSecuencia(secuencia, -1);
    }

    /**
     * Reduce iterativamente la secuencia de transiciones eliminando invariantes completos
     * mientras preserva las transiciones intercaladas.
     */
    public static ResultadoConteo reducirSecuencia(String secuencia, int totalEsperado) {
        String s = secuencia;
        int countTarjeta = 0;
        int countAltoRiesgo = 0;
        int countTransferencia = 0;

        boolean redujo = true;
        while (redujo) {
            redujo = false;

            Matcher mTarjeta = P_TARJETA.matcher(s);
            if (mTarjeta.find()) {
                s = mTarjeta.replaceFirst("$1$2$3$4");
                countTarjeta++;
                redujo = true;
                continue;
            }

            Matcher mAltoRiesgo = P_ALTO_RIESGO.matcher(s);
            if (mAltoRiesgo.find()) {
                s = mAltoRiesgo.replaceFirst("$1$2$3");
                countAltoRiesgo++;
                redujo = true;
                continue;
            }

            Matcher mTransferencia = P_TRANSFERENCIA.matcher(s);
            if (mTransferencia.find()) {
                s = mTransferencia.replaceFirst("$1$2$3$4");
                countTransferencia++;
                redujo = true;
                continue;
            }
        }

        String resto = s.trim().replaceAll("\\s+", " ");
        int totalInvariantes = countTarjeta + countAltoRiesgo + countTransferencia;
        boolean valido = resto.isEmpty() && totalInvariantes > 0
                && (totalEsperado < 0 || totalInvariantes == totalEsperado);

        return new ResultadoConteo(valido, countTarjeta, countAltoRiesgo, countTransferencia, resto);
    }

    private static void imprimirReporte(String logFilePath, DatosLog datos, ResultadoConteo res, int totalEsperado) {
        int disparosT9 = datos.conteoPorTransicion[9];
        int cierresTarjeta = datos.conteoPorTransicion[3];
        int cierresAltoRiesgo = datos.conteoPorTransicion[5];
        int cierresTransferencia = datos.conteoPorTransicion[8];
        int totalCierresRama = cierresTarjeta + cierresAltoRiesgo + cierresTransferencia;
        boolean cruceOk = cierresTarjeta == res.tarjeta
                && cierresAltoRiesgo == res.altoRiesgo
                && cierresTransferencia == res.transferencia;

        System.out.println("=== Análisis de Log de Red de Petri ===");
        System.out.println("Archivo: " + logFilePath);

        if (totalEsperado > 0) {
            System.out.println("Red finalizada (T9 == " + totalEsperado + "): " + (disparosT9 == totalEsperado));
        } else {
            System.out.println("Disparos de salida (T9): " + disparosT9);
        }

        System.out.println("Invariantes de transición válidos: " + res.valido);

        if (!res.valido) {
            if (datos.totalDisparos == 0) {
                System.out.println("  Error: no se encontraron disparos de transición en el log.");
            }
            if (totalEsperado > 0 && res.getTotalInvariantes() != totalEsperado) {
                System.out.println("  Total completado: " + res.getTotalInvariantes()
                        + " (esperado " + totalEsperado + ")");
            }
            if (!res.resto.isEmpty()) {
                int cantResto = res.resto.split("\\s+").length;
                System.out.println("  Error: quedaron " + cantResto + " transición(es) sin reducir: '" + res.resto + "'");
            }
        }

        if (!datos.transicionesDesconocidas.isEmpty()) {
            System.out.println("  Advertencia: transiciones fuera de T0..T9 detectadas: " + datos.transicionesDesconocidas);
        }

        System.out.println();
        System.out.println("Distribución por invariante (total " + res.getTotalInvariantes() + "):");
        System.out.printf("  Tarjeta       (T0 T1 T2 T3 T9) = %3d (%6.2f%%)%n", res.tarjeta, res.getPorcentajeTarjeta());
        System.out.printf("  Alto Riesgo   (T0 T4 T5 T9)    = %3d (%6.2f%%)%n", res.altoRiesgo, res.getPorcentajeAltoRiesgo());
        System.out.printf("  Transferencia (T0 T6 T7 T8 T9) = %3d (%6.2f%%)%n", res.transferencia, res.getPorcentajeTransferencia());

        System.out.println();
        System.out.println("Disparos registrados (total " + datos.totalDisparos + "):");
        StringBuilder lineaDisparos = new StringBuilder("  ");
        for (int t = 0; t < TRANSICIONES_ESPERADAS; t++) {
            if (t > 0) {
                lineaDisparos.append(" | ");
            }
            lineaDisparos.append("T").append(t).append('=').append(datos.conteoPorTransicion[t]);
        }
        System.out.println(lineaDisparos);

        System.out.printf(
            "  Finalizaciones de rama (T3=%d, T5=%d, T8=%d) = %d | T9=%d | Pendientes en P9: %d%n",
            cierresTarjeta, cierresAltoRiesgo, cierresTransferencia,
            totalCierresRama, disparosT9, totalCierresRama - disparosT9
        );
        System.out.printf(
            "  Cruce finalizaciones de rama vs ciclos completos: Tarjeta=%d AltoRiesgo=%d Transferencia=%d -> %s%n",
            cierresTarjeta, cierresAltoRiesgo, cierresTransferencia, cruceOk ? "OK" : "DIFIERE"
        );

        Long duracionMs = datos.getDuracionMs();
        if (duracionMs != null) {
            System.out.println("Duración registrada entre primer y último disparo: " + duracionMs + " ms.");
        } else {
            System.out.println("Duración registrada: N/D (el log no contiene timestamps).");
        }

        System.out.println("Veredicto: " + (res.valido ? "OK" : "FALLA"));
    }

    /** Datos crudos extraídos del archivo de log. */
    public static class DatosLog {
        public final String secuencia;
        public final int totalDisparos;
        public final int[] conteoPorTransicion;
        public final List<String> transicionesDesconocidas;
        public final Long primerTimestamp;
        public final Long ultimoTimestamp;

        public DatosLog(
                String secuencia,
                int totalDisparos,
                int[] conteoPorTransicion,
                List<String> transicionesDesconocidas,
                Long primerTimestamp,
                Long ultimoTimestamp) {
            this.secuencia = secuencia;
            this.totalDisparos = totalDisparos;
            this.conteoPorTransicion = conteoPorTransicion;
            this.transicionesDesconocidas = transicionesDesconocidas;
            this.primerTimestamp = primerTimestamp;
            this.ultimoTimestamp = ultimoTimestamp;
        }

        public Long getDuracionMs() {
            if (primerTimestamp == null || ultimoTimestamp == null) {
                return null;
            }
            return ultimoTimestamp - primerTimestamp;
        }
    }

    /** Estructura inmutable que transporta el resultado detallado del análisis de invariantes. */
    public static class ResultadoConteo {
        public final boolean valido;
        public final int tarjeta;
        public final int altoRiesgo;
        public final int transferencia;
        public final String resto;

        public ResultadoConteo(boolean valido, int tarjeta, int altoRiesgo, int transferencia, String resto) {
            this.valido = valido;
            this.tarjeta = tarjeta;
            this.altoRiesgo = altoRiesgo;
            this.transferencia = transferencia;
            this.resto = resto;
        }

        public int getTotalInvariantes() {
            return tarjeta + altoRiesgo + transferencia;
        }

        private double porcentaje(int cantidad) {
            int total = getTotalInvariantes();
            return total == 0 ? 0.0 : cantidad * 100.0 / total;
        }

        public double getPorcentajeTarjeta() {
            return porcentaje(tarjeta);
        }

        public double getPorcentajeAltoRiesgo() {
            return porcentaje(altoRiesgo);
        }

        public double getPorcentajeTransferencia() {
            return porcentaje(transferencia);
        }
    }
}
