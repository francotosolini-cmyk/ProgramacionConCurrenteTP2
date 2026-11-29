package ar.edu.unc.fcefyn.pcp.tpfinal.registro;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import ar.edu.unc.fcefyn.pcp.tpfinal.politica.Politica;
import ar.edu.unc.fcefyn.pcp.tpfinal.politica.PriorityPolicy;
import ar.edu.unc.fcefyn.pcp.tpfinal.red.ConfigPagos;

/**
 * Registrador de disparos de la Red de Petri.
 * Escribe de forma secuencial cada disparo y su instante temporal en un archivo de log.
 * No requiere ser 'synchronized' dado que el Monitor siempre lo invoca con el mutex tomado,
 * garantizando que el orden del archivo coincida exactamente con el orden temporal de los disparos.
 */
public class Logger {

    private final String logFilePath;
    private final BufferedWriter writer;

    // Referencias temporales para los logs de política e invariantes (t relativo al inicio)
    private final long inicioNs = System.nanoTime();
    private final long inicioMs = System.currentTimeMillis();
    // Política activa: solo se usa para encabezados y para el motivo de la elección
    private Politica politica;
    // Llamadas a la política acumuladas en memoria (con el mutex del monitor tomado) y volcadas en close()
    private final List<EntradaPolitica> entradasPolitica = new ArrayList<>(4096);

    /** Una llamada a la política: instante, hilo que llamó, candidatas (bit t = Tt) y elegida. */
    private record EntradaPolitica(long ns, String hilo, int candidatas, int elegida) {}

    /**
     * Constructor protegido sin argumentos para dobles de prueba (test mocks).
     */
    protected Logger() {
        this.logFilePath = null;
        this.writer = null;
    }

    /** Registra la política activa para los encabezados de los logs de política e invariantes. */
    public void setPolitica(Politica politica) {
        this.politica = politica;
    }

    /**
     * Inicializa el logger y abre el archivo especificado con un BufferedWriter.
     * El archivo permanece abierto durante toda la simulación para evitar el overhead
     * de I/O que alteraría las mediciones temporales.
     *
     * @param logFilePath Ruta del archivo de log.
     */
    public Logger(String logFilePath) {
        if (logFilePath == null || logFilePath.isBlank()) {
            throw new IllegalArgumentException("La ruta del archivo de log no puede ser vacía");
        }
        this.logFilePath = logFilePath;
        try {
            Path path = Paths.get(logFilePath);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            this.writer = new BufferedWriter(new FileWriter(logFilePath, StandardCharsets.UTF_8, false));
        } catch (IOException e) {
            throw new RuntimeException("No se pudo inicializar el archivo de log en: " + logFilePath, e);
        }
    }

    /**
     * Escribe en el archivo de log la transición disparada y el instante temporal.
     *
     * @param t Índice de la transición disparada (0 a 9).
     */
    public void logTransition(int t) {
        if (writer == null) {
            return;
        }
        try {
            writer.write("T" + t + " " + System.currentTimeMillis());
            writer.newLine();
        } catch (IOException e) {
            throw new RuntimeException("Error al registrar el disparo de T" + t + " en el log", e);
        }
    }

    /**
     * Registra una llamada a la política. El Monitor la invoca con el mutex tomado,
     * justo después de politica.elegir(): solo acumula en memoria (sin I/O ni formateo)
     * para no alargar la sección crítica. Se vuelca a disco en close().
     *
     * @param candidatas candidatas que recibió la política.
     * @param elegida    transición elegida por la política.
     */
    public void logPolitica(boolean[] candidatas, int elegida) {
        if (writer == null) {
            return;
        }
        int mascara = 0;
        for (int i = 0; i < candidatas.length; i++) {
            if (candidatas[i]) {
                mascara |= 1 << i;
            }
        }
        entradasPolitica.add(new EntradaPolitica(System.nanoTime(), Thread.currentThread().getName(), mascara, elegida));
    }

    /**
     * Vacía el buffer y cierra el archivo de log.
     * Debe ser invocado por Main una vez que todos los hilos hayan finalizado (join).
     * Además vuelca el log de política acumulado en memoria.
     */
    public void close() {
        if (writer == null) {
            return;
        }
        try {
            writer.flush();
            writer.close();
        } catch (IOException e) {
            throw new RuntimeException("Error al cerrar el archivo de log: " + logFilePath, e);
        }
        escribirLogPolitica();
    }

    /** Escribe {@code <base>_politica.log} con una línea por llamada a la política. */
    private void escribirLogPolitica() {
        String ruta = rutaDerivada("_politica.log");
        int prioritaria = politica instanceof PriorityPolicy pp ? pp.getTransicionPrioritaria() : -1;
        try (BufferedWriter w = new BufferedWriter(new FileWriter(ruta, StandardCharsets.UTF_8, false))) {
            w.write("# Log de política - " + Paths.get(logFilePath).getFileName());
            w.newLine();
            w.write("# Política: " + nombrePolitica() + " | llamadas: " + entradasPolitica.size()
                    + " | t_rel en ms desde el inicio del Logger");
            w.newLine();
            w.write(String.format("# %6s  %10s  %-16s  %-22s  %-7s  %s",
                    "n", "t_rel_ms", "hilo", "candidatas", "elegida", "motivo"));
            w.newLine();
            int n = 0;
            for (EntradaPolitica e : entradasPolitica) {
                n++;
                StringJoiner cand = new StringJoiner(",", "[", "]");
                int cantidad = 0;
                for (int t = 0; t < 32; t++) {
                    if ((e.candidatas() & (1 << t)) != 0) {
                        cand.add("T" + t);
                        cantidad++;
                    }
                }
                String motivo;
                if (prioritaria >= 0 && (e.candidatas() & (1 << prioritaria)) != 0) {
                    motivo = "T" + prioritaria + " candidata -> prioridad estricta";
                } else if (prioritaria >= 0) {
                    motivo = "T" + prioritaria + " no candidata -> aleatoria entre " + cantidad;
                } else {
                    motivo = "aleatoria entre " + cantidad;
                }
                w.write(String.format("  %6d  %10.3f  %-16s  %-22s  %-7s  %s",
                        n, (e.ns() - inicioNs) / 1_000_000.0, e.hilo(), cand, "T" + e.elegida(), motivo));
                w.newLine();
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir el log de política: " + ruta, e);
        }
    }

    /**
     * Escribe {@code <base>_invariantes.log} con la política, las finalizaciones de rama en orden
     * (T3/T5/T8 depositan en P9; el ciclo recién se completa con T9), los ciclos completos por tipo
     * con sus porcentajes y el resultado de la verificación por regex.
     * Debe invocarse después de close() y de InvariantChecker.procesarLog().
     *
     * @param res      resultado de la verificación por regex.
     * @param esperado total de invariantes exigido.
     */
    public void escribirInvariantes(InvariantChecker.ResultadoConteo res, int esperado) {
        if (writer == null) {
            return;
        }
        String ruta = rutaDerivada("_invariantes.log");
        try (BufferedWriter w = new BufferedWriter(new FileWriter(ruta, StandardCharsets.UTF_8, false))) {
            w.write("# Log de invariantes de transición - " + Paths.get(logFilePath).getFileName());
            w.newLine();
            w.write("Política: " + nombrePolitica());
            w.newLine();
            w.newLine();

            // T3/T5/T8 terminan la rama y depositan en P9; el ciclo se completa recién con T9
            w.write("Finalizaciones de rama / llegada a P9 (T3 / T5 / T8; el ciclo se completa con T9):");
            w.newLine();
            int[] cierres = new int[3];
            int disparosT9 = 0;
            int n = 0;
            for (String linea : Files.readAllLines(Paths.get(logFilePath), StandardCharsets.UTF_8)) {
                String[] partes = linea.trim().split("\\s+");
                if (partes.length < 2 || !partes[0].startsWith("T")) {
                    continue;
                }
                int t = Integer.parseInt(partes[0].substring(1));
                String tipo;
                if (t == ConfigPagos.T3) {
                    tipo = "Tarjeta       llega a P9 (T3)";
                    cierres[0]++;
                } else if (t == ConfigPagos.T5) {
                    tipo = "Alto Riesgo   llega a P9 (T5)";
                    cierres[1]++;
                } else if (t == ConfigPagos.T8) {
                    tipo = "Transferencia llega a P9 (T8)";
                    cierres[2]++;
                } else if (t == ConfigPagos.T9) {
                    disparosT9++;
                    continue;
                } else {
                    continue;
                }
                n++;
                w.write(String.format("  %4d  %s  t_rel=%6d ms", n, tipo, Long.parseLong(partes[1]) - inicioMs));
                w.newLine();
            }
            w.write(String.format("  Disparos de T9: %d | finalizaciones sin T9 (tokens en P9): %d",
                    disparosT9, n - disparosT9));
            w.newLine();
            w.newLine();

            w.write("Ciclos completos por tipo (regex, total " + res.getTotalInvariantes() + "):");
            w.newLine();
            w.write(String.format("  TI1 Tarjeta       = %3d (%6.2f%%)%n", res.tarjeta, res.getPorcentajeTarjeta()));
            w.write(String.format("  TI2 Alto Riesgo   = %3d (%6.2f%%)%n", res.altoRiesgo, res.getPorcentajeAltoRiesgo()));
            w.write(String.format("  TI3 Transferencia = %3d (%6.2f%%)%n", res.transferencia, res.getPorcentajeTransferencia()));
            w.newLine();

            w.write("Verificación por regex (reducción iterativa con replaceFirst, en este orden):");
            w.newLine();
            w.write("  TI1 Tarjeta       : " + InvariantChecker.P_TARJETA.pattern());
            w.newLine();
            w.write("  TI2 Alto Riesgo   : " + InvariantChecker.P_ALTO_RIESGO.pattern());
            w.newLine();
            w.write("  TI3 Transferencia : " + InvariantChecker.P_TRANSFERENCIA.pattern());
            w.newLine();
            w.write(String.format("  Coincidencias: TI1=%d  TI2=%d  TI3=%d  Total=%d (esperado %d)",
                    res.tarjeta, res.altoRiesgo, res.transferencia, res.getTotalInvariantes(), esperado));
            w.newLine();
            boolean cruceOk = cierres[0] == res.tarjeta && cierres[1] == res.altoRiesgo
                    && cierres[2] == res.transferencia;
            w.write(String.format("  Cruce finalizaciones de rama vs ciclos completos: Tarjeta=%d AltoRiesgo=%d Transferencia=%d -> %s",
                    cierres[0], cierres[1], cierres[2], cruceOk ? "OK" : "DIFIERE"));
            w.newLine();
            w.write("  Residuo: '" + res.resto + "'" + (res.resto.isEmpty() ? " (vacío)" : ""));
            w.newLine();
            w.newLine();
            w.write("Veredicto: " + (res.valido ? "OK" : "FALLA"));
            w.newLine();
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir el log de invariantes: " + ruta, e);
        }
    }

    private String nombrePolitica() {
        if (politica == null) {
            return "desconocida";
        }
        if (politica instanceof PriorityPolicy pp) {
            return "PriorityPolicy (prioritaria T" + pp.getTransicionPrioritaria() + ")";
        }
        return politica.getClass().getSimpleName();
    }

    /** Ruta hermana del log de transiciones: mismo id, distinto sufijo. */
    private String rutaDerivada(String sufijo) {
        String base = logFilePath.endsWith(".log")
                ? logFilePath.substring(0, logFilePath.length() - ".log".length())
                : logFilePath;
        return base + sufijo;
    }

    public String getLogFilePath() {
        return logFilePath;
    }
}
