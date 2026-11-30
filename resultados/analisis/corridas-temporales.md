## Corridas con tiempos activados

Las doce corridas iniciales de este documento se hicieron con prioridad estricta sobre T4, ventanas temporales gestionadas por el monitor (`ControlTemporal`) y la configuración predeterminada de tiempos. La comparación adicional de configuraciones se presenta al final.

- **Tiempos α:** T2, T3, T7 y T8 en 110 ms; T5 en 120 ms; el resto de las transiciones son inmediatas (`ConfigPagos`).
- **Muestra:** 12 corridas, 6 con `random` y 6 con `priority` (T4 prioritaria), todas con 200 ciclos.

Las 12 corridas completaron 200 ciclos, cerraron los nueve hilos y obtuvieron `Veredicto: OK` en su registro de invariantes. En todas, el cruce entre finalizaciones de rama (T3, T5, T8) y ciclos completos dio `OK`, con 200 disparos de T9 y ningún token pendiente en P9.

### Registros generados

Cada corrida produce tres archivos con el mismo identificador (`<id>` = política + fecha y hora):

| Archivo | Contenido |
|---|---|
| `ejecucion_<id>.log` | Un disparo por línea: `T<t> <timestamp en ms>`. Es el registro que analiza `InvariantChecker`. |
| `ejecucion_<id>_invariantes.log` | Llegadas a P9 en orden (T3, T5, T8), ciclos completos por tipo con porcentajes, regex utilizadas, cruce entre llegadas y ciclos, residuo y veredicto. |
| `ejecucion_<id>_politica.log` | Una línea por llamada a la política: instante, hilo que la invocó, candidatas, transición elegida y motivo. |

Los logs se escriben en `resultados/logs/`, que Git ignora. Los 36 archivos de estas 12 corridas deben copiarse a `resultados/evidencias/` para que queden versionados como evidencia.

### Mediciones

La duración es el intervalo entre el primer y el último disparo del registro. La que imprime `Main` también incluye el arranque y el `join` de los hilos, por lo que es apenas mayor.

| Política | Corrida (`<id>`) | Tarjeta | Alto riesgo | Transferencia | Duración | Mínimo analítico | Diferencia |
|---|---|---:|---:|---:|---:|---:|---:|
| `random` | `random_2026-11-30_01-10-49-313` | 92 | 15 | 93 | 22,749 s | 22,26 s | 0,49 s |
| `random` | `random_2026-11-30_01-12-38-847` | 77 | 46 | 77 | 22,969 s | 22,46 s | 0,51 s |
| `random` | `random_2026-11-30_01-13-13-900` | 79 | 42 | 79 | 22,930 s | 22,42 s | 0,51 s |
| `random` | `random_2026-11-30_01-23-06-636` | 89 | 21 | 90 | 22,665 s | 22,32 s | 0,34 s |
| `random` | `random_2026-11-30_01-23-40-121` | 92 | 16 | 92 | 22,518 s | 22,16 s | 0,36 s |
| `random` | `random_2026-11-30_01-24-08-211` | 97 | 6 | 97 | 22,403 s | 22,06 s | 0,34 s |
| `priority` | `priority_2026-11-30_01-07-59-589` | 83 | 35 | 82 | 23,135 s | 22,46 s | 0,68 s |
| `priority` | `priority_2026-11-30_01-08-52-440` | 72 | 56 | 72 | 23,089 s | 22,56 s | 0,53 s |
| `priority` | `priority_2026-11-30_01-09-49-016` | 94 | 13 | 93 | 22,724 s | 22,24 s | 0,48 s |
| `priority` | `priority_2026-11-30_01-19-22-549` | 88 | 25 | 87 | 22,877 s | 22,36 s | 0,52 s |
| `priority` | `priority_2026-11-30_01-19-54-946` | 91 | 17 | 92 | 22,806 s | 22,28 s | 0,53 s |
| `priority` | `priority_2026-11-30_01-21-30-553` | 87 | 26 | 87 | 22,799 s | 22,26 s | 0,54 s |

Todas las corridas quedaron dentro del rango de 20 a 40 s. Con `random`, la duración media fue de 22,71 s (entre 22,403 y 22,969 s). Con `priority`, de 22,91 s (entre 22,724 y 23,135 s).

## Estimación analítica y comparación

Tarjeta ocupa el gateway durante T2 y T3. Transferencia ocupa el antifraude durante T7 y T8. Alto riesgo ocupa ambos recursos durante T5.

Para cada corrida calculamos:

- Tiempo mínimo del gateway = pagos con tarjeta × (T2 + T3) + pagos de alto riesgo × T5.
- Tiempo mínimo del antifraude = transferencias × (T7 + T8) + pagos de alto riesgo × T5.

El mínimo estimado de la corrida es el mayor de esos dos valores. Tomamos el mayor porque tarjeta y transferencia pueden usar sus recursos en paralelo.

Por ejemplo, en la primera corrida con `priority` hubo 83 pagos con tarjeta, 35 de alto riesgo y 82 transferencias. El gateway acumuló `83 × 0,220 s + 35 × 0,120 s = 22,46 s` y el antifraude `82 × 0,220 s + 35 × 0,120 s = 22,24 s`. La duración medida fue de 23,135 s, unos 0,68 s por encima del mínimo.

| Política | Mínimo estimado medio | Duración media | Diferencia media |
|---|---:|---:|---:|
| `random` | 22,28 s | 22,71 s | 0,43 s |
| `priority` | 22,36 s | 22,91 s | 0,55 s |

El mínimo estimado se calcula con los conteos observados y los tiempos configurados. La duración medida también incluye la coordinación de los hilos, el registro de disparos y los intervalos en que los recursos quedan libres.

### Cota inferior independiente del reparto

Sean nC, nB y nR los pagos de tarjeta, transferencia y alto riesgo, con nC + nB + nR = 200. Como max(G, F) ≥ (G + F) / 2:

- Con T2 = T3 = T7 = T8 = 110 ms y T5 = 120 ms: (G + F) / 2 = 22 s + 0,01 s × nR ≥ 22 s.
- Con 100 ms en lugar de 110 ms: (G + F) / 2 = 20 s + 0,02 s × nR ≥ 20 s.

Con 110 ms la duración no puede bajar de 22 s, cualquiera sea el reparto entre flujos. Con 100 ms el límite inferior coincide con los 20 s en el caso extremo sin alto riesgo, y no deja margen para la coordinación de los hilos. Esta es la justificación de los 110 ms de `ConfigPagos`. Las 12 corridas midieron entre 22,40 y 23,14 s, de 0,34 a 0,68 s por encima de su mínimo analítico.

## Efecto de las políticas

| Política | Tarjeta | Alto riesgo | Transferencia |
|---|---:|---:|---:|
| `random` | 526 (43,83 %) | 146 (12,17 %) | 528 (44,00 %) |
| `priority` | 515 (42,92 %) | 172 (14,33 %) | 513 (42,75 %) |

La suma corresponde a 1200 pagos por política (6 corridas × 200 ciclos). La prioridad estricta sobre T4 aumentó la participación de alto riesgo del 12,17 % al 14,33 %, una diferencia de 2,17 puntos porcentuales.

La variabilidad entre corridas es mucho mayor que esa diferencia. Alto riesgo osciló entre 6 y 46 pagos por corrida con `random` (15, 46, 42, 21, 16, 6) y entre 13 y 56 con `priority` (35, 56, 13, 25, 17, 26). Los rangos se solapan casi por completo, por lo que con 6 corridas por política estas mediciones no permiten afirmar que la diferencia sea más que una tendencia. Tarjeta y transferencia procesaron pagos en las 12 corridas.

### Qué muestran los logs de política

Con `priority`, T4 fue elegida en las 172 llamadas a la política en que figuraba como candidata, de 482 llamadas por corrida en promedio: la prioridad estricta se cumple siempre que T4 llega a ser candidata. Con `random`, T4 figuró como candidata en 262 llamadas y fue elegida en 146 (55,7 %), coherente con un sorteo entre las candidatas de cada llamada.

Por lo tanto, la prioridad solo puede actuar cuando T4 está sensibilizada (token en P1, gateway y antifraude libres) y hay un hilo esperando en ella. Esa situación es poco frecuente porque tarjeta y transferencia mantienen los recursos ocupados la mayor parte de la corrida. Una explicación posible, que estos registros no verifican, es que T3 y T8 se disparan con pocos milisegundos de diferencia: si T1 o T6 retoma el recurso que acaba de liberarse antes de que se libere el otro, T4 deja de estar sensibilizada.


## Comparación adicional: variar T8

Se realizaron doce corridas nuevas el 30/11/2026 sobre el código del commit `4cf57f9`: tres por política y configuración, siempre con nueve trabajadores y 200 ciclos. Se volvió a medir la configuración base en la misma sesión para compararla con la variante; estas medias se mantienen separadas de las doce corridas iniciales.

| Configuración | T2 | T3 | T5 | T7 | T8 |
|---|---:|---:|---:|---:|---:|
| `base-110` | 110 ms | 110 ms | 120 ms | 110 ms | 110 ms |
| `t8-150` | 110 ms | 110 ms | 120 ms | 110 ms | 150 ms |

Las otras transiciones conservan α = 0. Se compiló la versión base y una copia aislada cambiando únicamente el valor predeterminado de T8; los JAR difieren solo en `ConfigPagos.class`. No se modificaron el monitor, las políticas, los trabajadores ni las matrices. La configuración predeterminada del proyecto permanece en 110 ms para T8.

Las corridas se ejecutaron secuencialmente, sin simulaciones simultáneas, alternando el orden de las configuraciones y políticas entre repeticiones. Las duraciones de las tablas se calculan entre el primer y el último disparo. El CSV conserva además la duración impresa por `Main`.

### Resultados individuales

| Configuración | Política | Corrida | Tarjeta | Alto riesgo | Transferencia | Duración del log | Cota analítica |
|---|---|---:|---:|---:|---:|---:|---:|
| `base-110` | `random` | 1 | 73 | 54 | 73 | 23,999 s | 22,54 s |
| `base-110` | `random` | 2 | 70 | 60 | 70 | 23,936 s | 22,60 s |
| `base-110` | `random` | 3 | 78 | 45 | 77 | 23,998 s | 22,56 s |
| `base-110` | `priority` | 1 | 80 | 40 | 80 | 24,083 s | 22,40 s |
| `base-110` | `priority` | 2 | 69 | 62 | 69 | 24,054 s | 22,62 s |
| `base-110` | `priority` | 3 | 93 | 15 | 92 | 24,424 s | 22,26 s |
| `t8-150` | `random` | 1 | 104 | 7 | 89 | 25,667 s | 23,98 s |
| `t8-150` | `random` | 2 | 104 | 7 | 89 | 25,348 s | 23,98 s |
| `t8-150` | `random` | 3 | 105 | 3 | 92 | 25,948 s | 24,28 s |
| `t8-150` | `priority` | 1 | 105 | 4 | 91 | 25,284 s | 24,14 s |
| `t8-150` | `priority` | 2 | 106 | 3 | 91 | 25,283 s | 24,02 s |
| `t8-150` | `priority` | 3 | 105 | 4 | 91 | 25,924 s | 24,14 s |

Las doce corridas finalizaron sus nueve trabajadores, completaron 200 ciclos, validaron el registro y quedaron entre 23,936 y 25,948 s, dentro de 20 a 40 s. La reconstrucción de cada traza respetó las condiciones de consumo, los tres P-invariantes y el marcado final inicial.

### Comparación analítica y práctica

Se mantuvo `G = 0,220 × nC + 0,120 × nR`. En la base, `F = 0,220 × nB + 0,120 × nR`; en la variante, `F = 0,260 × nB + 0,120 × nR`. Para cada corrida se calculó `Tmin = máximo(G, F)` usando sus conteos observados y luego se promediaron las tres cotas de cada combinación.

| Configuración | Política | Duración media | Cota analítica media | Diferencia media | Alto riesgo (sobre 600) |
|---|---|---:|---:|---:|---:|
| `base-110` | `random` | 23,98 s | 22,57 s | 1,41 s | 159 (26,50 %) |
| `base-110` | `priority` | 24,19 s | 22,43 s | 1,76 s | 117 (19,50 %) |
| `t8-150` | `random` | 25,65 s | 24,08 s | 1,57 s | 17 (2,83 %) |
| `t8-150` | `priority` | 25,50 s | 24,10 s | 1,40 s | 11 (1,83 %) |

### Distribución y conclusiones

Cada fila suma 600 pagos, correspondientes a tres corridas.

| Configuración | Política | Tarjeta | Alto riesgo | Transferencia | T4 candidata / elegida |
|---|---|---:|---:|---:|---:|
| `base-110` | `random` | 221 | 159 | 220 | 264 / 158 |
| `base-110` | `priority` | 242 | 117 | 241 | 117 / 117 |
| `t8-150` | `random` | 313 | 17 | 270 | 29 / 16 |
| `t8-150` | `priority` | 316 | 11 | 273 | 11 / 11 |

Los disparos totales de T4 pueden superar sus elecciones en el log de política: un trabajador que llega al monitor y encuentra T4 habilitada puede disparar sin esperar en una cola. La política elige a quién despertar después de un disparo exitoso.

Al aumentar únicamente T8, la duración media aumentó 1,68 s con `random` y 1,31 s con `priority`. Cada transferencia requiere 40 ms adicionales de ocupación mínima del antifraude, pero tarjeta puede seguir avanzando con el gateway. Por eso no corresponde sumar 40 ms por cada transferencia directamente a la duración total: también cambia el reparto y se solapan los dos flujos.

En ambas configuraciones de esta muestra, `priority` tuvo menos pagos de alto riesgo que `random`, aunque eligió T4 siempre que fue candidata. La cantidad de oportunidades de selección también varió entre corridas: la prioridad no garantiza un porcentaje fijo de los 200 pagos. Los resultados corresponden a tres repeticiones por combinación y no demuestran un reparto determinista ni una diferencia estadísticamente significativa entre políticas.

### Evidencias y reproducción

Los archivos están en [`comparacion-tiempos-2026-11-30`](../evidencias/comparacion-tiempos-2026-11-30/). Cada subcarpeta de configuración contiene los tres registros de cada corrida y su salida de consola en UTF-8. [`resultados.csv`](../evidencias/comparacion-tiempos-2026-11-30/resultados.csv) relaciona el orden de ejecución, la política, los conteos, ambas duraciones, las cotas y el nombre del registro. [`configuraciones.json`](../evidencias/comparacion-tiempos-2026-11-30/configuraciones.json) indica la revisión, los tiempos, el entorno, los hashes de los JAR y los pasos para repetir el ensayo. `sha256.txt` permite comprobar la integridad de las evidencias.
