package ar.edu.unc.fcefyn.pcp.tpfinal.registro;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LoggerTest {

    @Test
    @DisplayName("Logger debe crear el archivo y registrar secuencialmente las transiciones con timestamp")
    void testLoggerEscribeTransiciones(@TempDir Path tempDir) throws IOException {
        Path logPath = tempDir.resolve("logs/test-ejecucion.log");
        Logger logger = new Logger(logPath.toString());

        long antes = System.currentTimeMillis();
        logger.logTransition(0);
        logger.logTransition(1);
        logger.logTransition(2);
        logger.logTransition(3);
        logger.logTransition(9);
        long despues = System.currentTimeMillis();

        logger.close();

        assertTrue(Files.exists(logPath), "El archivo de log debe existir");
        List<String> lineas = Files.readAllLines(logPath);

        assertEquals(5, lineas.size(), "Debe haber 5 lineas registradas");
        assertTrue(lineas.get(0).startsWith("T0 "));
        assertTrue(lineas.get(1).startsWith("T1 "));
        assertTrue(lineas.get(2).startsWith("T2 "));
        assertTrue(lineas.get(3).startsWith("T3 "));
        assertTrue(lineas.get(4).startsWith("T9 "));

        // Verificar que los timestamps sean consistentes
        for (String linea : lineas) {
            String[] partes = linea.split(" ");
            assertEquals(2, partes.length);
            long ts = Long.parseLong(partes[1]);
            assertTrue(ts >= antes && ts <= despues);
        }
    }

    @Test
    @DisplayName("El log de invariantes distingue la llegada a P9 de un ciclo completo (falta T9)")
    void testInvariantesSinT9NoCuentaCicloCompleto(@TempDir Path tempDir) throws IOException {
        String txt = escribirInvariantesPara(tempDir, 0, 1, 2, 3); // T9 ausente

        assertTrue(txt.contains("Finalizaciones de rama / llegada a P9"));
        assertFalse(txt.contains("Invariantes completados"));
        assertTrue(txt.contains("Tarjeta       llega a P9 (T3)"));
        assertTrue(txt.contains("Disparos de T9: 0 | finalizaciones sin T9 (tokens en P9): 1"));
        assertTrue(txt.contains("Total=0 (esperado 1)"));
        assertTrue(txt.contains("Veredicto: FALLA"));
    }

    @Test
    @DisplayName("El log de invariantes cuenta el ciclo completo cuando T9 lo cierra")
    void testInvariantesConT9CuentaCicloCompleto(@TempDir Path tempDir) throws IOException {
        String txt = escribirInvariantesPara(tempDir, 0, 1, 2, 3, 9);

        assertTrue(txt.contains("Tarjeta       llega a P9 (T3)"));
        assertTrue(txt.contains("Disparos de T9: 1 | finalizaciones sin T9 (tokens en P9): 0"));
        assertTrue(txt.contains("Total=1 (esperado 1)"));
        assertTrue(txt.contains("Veredicto: OK"));
    }

    /** Registra la secuencia, verifica con la regex exigiendo 1 ciclo y devuelve el log de invariantes. */
    private static String escribirInvariantesPara(Path tempDir, int... secuencia) throws IOException {
        Path logPath = tempDir.resolve("ejecucion.log");
        Logger logger = new Logger(logPath.toString());
        for (int t : secuencia) {
            logger.logTransition(t);
        }
        logger.close();
        InvariantChecker.ResultadoConteo res = InvariantChecker.procesarLog(logPath.toString(), 1);
        logger.escribirInvariantes(res, 1);
        return Files.readString(tempDir.resolve("ejecucion_invariantes.log"));
    }

    @Test
    @DisplayName("Logger no arroja excepcion si se invoca con constructor por defecto")
    void testLoggerDefaultConstructor() {
        Logger mockLogger = new Logger();
        assertDoesNotThrow(() -> mockLogger.logTransition(4));
        assertDoesNotThrow(mockLogger::close);
        assertNull(mockLogger.getLogFilePath());
    }
}
