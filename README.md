# ProgramacionConCurrenteTP2
TRABAJO PRACTICO FINAL PROGRAMACIÓN CONCURRENTE Y PARALELA

## Requisitos

- JDK 21 o superior (`java -version` para verificar).

No hace falta instalar Maven ni usar un IDE en particular: el proyecto incluye el Maven Wrapper
(`mvnw` / `mvnw.cmd`), que descarga automáticamente la versión correcta de Maven la primera vez.

## Compilar y ejecutar

Linux / macOS:

```bash
./mvnw package
java -jar target/tpfinal.jar random
java -jar target/tpfinal.jar priority
```

Windows:

```bat
.\mvnw.cmd package
java -jar .\target\tpfinal.jar random
java -jar .\target\tpfinal.jar priority
```

Sin argumentos se utiliza la política `random`. Con `priority` se aplica prioridad estricta a T4, que inicia el flujo de alto riesgo: siempre se la elige cuando es candidata para despertar un hilo. Ninguna de las dos políticas recibe parámetros adicionales.

Para correr solo los tests: `./mvnw test` (o `.\mvnw.cmd test` en Windows).

Los comandos deben ejecutarse desde la raíz del repositorio. La configuración de la red
y los tiempos se define en `ConfigPagos.java`, y los logs se escriben en `resultados/logs/`.

## Tiempos de ejecución

La configuración predeterminada utiliza 110 ms para T2, T3, T7 y T8, y 120 ms para T5.
Cada ejecución completa 200 ciclos y termina los nueve hilos.

Con esos tiempos, toda corrida tiene una cota inferior de 22 s, sea cual sea el reparto entre flujos,
y las 12 corridas iniciales con la configuración predeterminada duraron entre 22,4 y 23,1 s, dentro del rango de 20 a 40 s.
Las mediciones y el análisis están en
[resultados/analisis/corridas-temporales.md](resultados/analisis/corridas-temporales.md).

Después de modificar el código o los tiempos, volver a ejecutar `package` para actualizar el JAR.

## Logs y resultados

Cada corrida genera tres archivos en `resultados/logs/`. Los tres comparten un identificador que incluye la política y la fecha y hora:

- `ejecucion_<id>.log`: un disparo por línea (`T<t> <timestamp>`). Es el registro que se valida.
- `ejecucion_<id>_invariantes.log`: llegadas a P9, ciclos completos por tipo con porcentajes, expresiones regulares utilizadas y veredicto.
- `ejecucion_<id>_politica.log`: una línea por llamada a la política, con las candidatas, la transición elegida y el motivo.

Al finalizar, el programa valida el registro y muestra la cantidad y el porcentaje de pagos
por flujo, junto con la duración total.

Los logs están ignorados por Git. Para conservar como evidencia los archivos utilizados en el análisis, copiarlos a `resultados/evidencias/`.