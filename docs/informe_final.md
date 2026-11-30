# Informe Trabajo Práctico Final
## Programación Concurrente y Paralela — 2026

**Sistema de procesamiento de transacciones de pago**

**Grupo:** Programación Con Currente

### Integrantes

- Chiavazza Labeguerié, Fiamma Itziar — 46851396
- Scagliotti, Marcos — 46070301
- Arias, Valentín — 45734482
- Tosolini, Franco Alberto — 45702152

**Repositorio:** https://github.com/francotosolini-cmyk/ProgramacionConCurrenteTP2

### 1. Objetivo

El trabajo consiste en implementar en Java una simulación concurrente de un sistema de procesamiento de pagos modelado mediante una red de Petri.

La implementación utiliza un monitor que coordina los hilos y protege el marcado de la red. Cada disparo debe respetar la disponibilidad de tokens y conservar los invariantes de plaza. El monitor recibe las solicitudes de los trabajadores, controla los tiempos de las transiciones temporales y consulta una política para resolver la competencia entre los flujos.

Se comparan una política aleatoria y una política que favorece el procesamiento de pagos de alto riesgo. Cada ejecución debe completar 200 ciclos de procesamiento, finalizar todos sus hilos y producir un registro que permita verificar los invariantes de transición mediante expresiones regulares.

El análisis incluye la distribución de pagos por flujo, la duración de las ejecuciones con los tiempos configurados y el registro de las decisiones de la política.

### 2. Descripción del sistema

La red representa un sistema que recibe transacciones, las admite y las procesa por uno de tres flujos.

| Flujo | Etapas | Recurso requerido |
|---|---|---|
| Tarjeta | Autorización y captura de fondos | Gateway de tarjetas |
| Alto riesgo | Evaluación de riesgo | Gateway y motor antifraude simultáneamente |
| Transferencia | Validación de cuenta y ejecución bancaria | Motor antifraude |

El gateway y el motor antifraude son recursos exclusivos. Cada uno puede estar ocupado por una sola transacción a la vez y se mantiene reservado durante todo el flujo que lo utiliza.

Tarjeta y transferencia pueden avanzar concurrentemente porque utilizan recursos distintos. Alto riesgo requiere adquirir ambos recursos en un único disparo y los libera al finalizar su procesamiento.

El marcado inicial contiene tres tokens en la cola de arribo y un token en cada plaza de recurso disponible. Los tokens de transacción circulan por el sistema y vuelven a la cola de arribo después de completar un pago. Por lo tanto, los 200 ciclos exigidos se alcanzan mediante la reutilización de esos tres tokens.

Los tres flujos confluyen en un buffer de salida. Desde allí, la transición de salida confirma la finalización del pago y devuelve su token a la cola de arribo.

### 3. Modelo mediante red de Petri

La red tiene diez plazas y diez transiciones. Todos sus arcos tienen peso uno. El marcado indica cuántas transacciones se encuentran en cada etapa y cuáles recursos están disponibles.

#### 3.1. Plazas y marcado inicial

| Plaza | Significado | Tokens iniciales | Cota |
|---|---|---:|---:|
| P0 | Cola de arribo | 3 | 3 |
| P1 | Transacciones admitidas pendientes de ruteo | 0 | 3 |
| P2 | Tarjeta en etapa de autorización | 0 | 1 |
| P3 | Tarjeta en etapa de captura | 0 | 1 |
| P4 | Pago de alto riesgo en procesamiento | 0 | 1 |
| P5 | Transferencia en validación de cuenta | 0 | 1 |
| P6 | Transferencia en ejecución bancaria | 0 | 1 |
| P7 | Gateway disponible | 1 | 1 |
| P8 | Motor antifraude disponible | 1 | 1 |
| P9 | Buffer de pagos procesados | 0 | 3 |

El marcado inicial, ordenado desde P0 hasta P9, es:

M0 = (3, 0, 0, 0, 0, 0, 0, 1, 1, 0)

Un token en P7 o P8 indica que el recurso correspondiente está libre. Al comenzar un flujo, su transición de entrada consume los tokens de los recursos requeridos. La transición final del flujo los devuelve.

![Red de Petri y marcado inicial](capturas/Captura1.png)

*Figura 1. Red de Petri del sistema de pagos con su marcado inicial.*

#### 3.2. Transiciones y eventos

| Transición | Evento | Consume de | Produce en | Tipo |
|---|---|---|---|---|
| T0 | Admisión de una transacción | P0 | P1 | Inmediata |
| T1 | Inicio del pago con tarjeta y reserva del gateway | P1, P7 | P2 | Inmediata |
| T2 | Fin de autorización y comienzo de captura | P2 | P3 | Temporal |
| T3 | Fin de captura y liberación del gateway | P3 | P7, P9 | Temporal |
| T4 | Inicio de alto riesgo y reserva de ambos recursos | P1, P7, P8 | P4 | Inmediata |
| T5 | Fin de alto riesgo y liberación de ambos recursos | P4 | P7, P8, P9 | Temporal |
| T6 | Inicio de transferencia y reserva del antifraude | P1, P8 | P5 | Inmediata |
| T7 | Fin de validación y comienzo de ejecución bancaria | P5 | P6 | Temporal |
| T8 | Fin de transferencia y liberación del antifraude | P6 | P8, P9 | Temporal |
| T9 | Confirmación de salida y retorno a la cola de arribo | P9 | P0 | Inmediata |

T4 adquiere P7 y P8 en el mismo disparo. Esto evita que una operación de alto riesgo retenga uno de esos recursos mientras espera adquirir el otro.

Las transiciones temporales tienen un tiempo mínimo de sensibilización α y no tienen límite superior (β = ∞). Sus valores figuran en la sección 10.1.

#### 3.3. Representación matricial

La clase `ConfigPagos` define las matrices de consumo I− y producción I+. Cada fila corresponde a una plaza y cada columna a una transición.

La clase `RedPetri` calcula la matriz de incidencia combinada:

I = I+ − I−

Para disparar una transición t, primero comprueba sus requisitos mediante I−. Después actualiza el marcado sumando la columna t de I:

M' = M + I[:, t]

La comprobación y la actualización se realizan bajo la exclusión mutua del monitor. Después de cada disparo se verifican los invariantes de plaza.

![Matrices de incidencia de la red](capturas/Captura6A.png)

*Figura 2. Matrices de producción y consumo obtenidas en PIPE.*

![Matriz combinada y marcado](capturas/Captura6B.png)

*Figura 3. Matriz de incidencia combinada y marcado de la red.*

### 4. Propiedades e invariantes de la red

#### 4.1. Clasificación estructural

La red es ordinaria porque todos sus arcos tienen peso uno. También es pura, ya que ninguna plaza es simultáneamente entrada y salida de una misma transición.

No es una máquina de estados, ya que en esta red, por ejemplo, T4 tiene tres entradas y T5 tiene tres salidas. Ni tampoco es un grafo de eventos, porque P1 tiene tres transiciones de salida y P9 tiene tres de entrada.

La red presenta conflictos estructurales. T1, T4 y T6 comparten P1. Además, T1 y T4 comparten el gateway P7, mientras que T4 y T6 comparten el antifraude P8. En el marcado con un token en P1 y ambos recursos libres, las tres transiciones están sensibilizadas individualmente, pero disparar una deshabilita a las otras.

No cumple libre elección extendida porque las transiciones que comparten una entrada tienen conjuntos de entradas diferentes:

- T1 requiere P1 y P7.
- T4 requiere P1, P7 y P8.
- T6 requiere P1 y P8.

Por ese motivo tampoco cumple libre elección. La red no es persistente, ya que existe un marcado alcanzable donde el disparo de una transición deshabilita otra que estaba sensibilizada.

Al incorporar condiciones temporales en T2, T3, T5, T7 y T8, el modelo se considera no autónomo.

#### 4.2. Acotación y seguridad

La red es 3-acotada. Ninguna plaza puede superar los tres tokens, como se deduce de los invariantes de plaza.

No es segura, ya que P0 contiene tres tokens desde el marcado inicial y las plazas P1 y P9 tambien pueden alcanzar tres tokens. Las restantes están acotadas a uno.

![Análisis del espacio de estados](capturas/Captura3.png)

*Figura 4. PIPE informa que la red es acotada, no es segura y está libre de deadlock.*

#### 4.3. Invariantes de plaza

En esta red se identifican tres P-invariantes básicos:

1. Conservación del gateway:

   M(P2) + M(P3) + M(P4) + M(P7) = 1

2. Conservación del motor antifraude:

   M(P4) + M(P5) + M(P6) + M(P8) = 1

3. Conservación de las transacciones:

   M(P0) + M(P1) + M(P2) + M(P3) + M(P4) + M(P5) + M(P6) + M(P9) = 3

Los dos primeros garantizan que cada recurso esté libre o reservado por una única transacción. El tercero conserva los tres tokens que circulan por las etapas de procesamiento y las colas.

La implementación comprueba estas tres ecuaciones después de cada disparo. Si alguna falla, lanza una excepción para señalar la inconsistencia.

#### 4.4. Invariantes de transición

Los tres T-invariantes básicos son:

| Flujo | Secuencia de un ciclo aislado | Vector en orden T0–T9 |
|---|---|---|
| Tarjeta | T0, T1, T2, T3, T9 | (1,1,1,1,0,0,0,0,0,1) |
| Alto riesgo | T0, T4, T5, T9 | (1,0,0,0,1,1,0,0,0,1) |
| Transferencia | T0, T6, T7, T8, T9 | (1,0,0,0,0,0,1,1,1,1) |

Cada ciclo admite una transacción, completa su procesamiento, libera los recursos y devuelve un token a P0. En una ejecución concurrente, los disparos de distintos ciclos pueden aparecer intercalados.

Al finalizar, el verificador analiza el registro mediante expresiones regulares para identificar los ciclos completos y comprobar que su total sea 200.

![Invariantes de plaza y transición](capturas/Captura2.png)

*Figura 5. P-invariantes y T-invariantes obtenidos mediante Invariant Analysis.*

#### 4.5. Vivacidad, home state y reversibilidad

El análisis sin restricciones temporales ni prioridades produce un grafo de alcanzabilidad de 52 estados.

Desde cualquier marcado alcanzable pueden terminarse los flujos en proceso, liberando sus recursos. Luego pueden procesarse las transacciones restantes de P1 y devolverse las de P9 a P0 mediante T9. De esta forma se puede regresar al marcado inicial:

M0 = (3, 0, 0, 0, 0, 0, 0, 1, 1, 0)

Por lo tanto, M0 es un home state y la red es reversible respecto de ese marcado, bajo las condiciones de este análisis.

Desde M0 puede ejecutarse cualquiera de los tres ciclos básicos, que en conjunto incluyen todas las transiciones. Como se puede regresar a M0 desde cualquier marcado alcanzable, todas las transiciones pueden volver a dispararse mediante alguna continuación. Así se justifica la vivacidad de la red sin prioridades.

La red también está libre de deadlock bajo esas condiciones.

![Grafo de alcanzabilidad sin prioridad entre transiciones](capturas/Captura4.png)

*Figura 6. Grafo de 52 estados utilizado para analizar la red sin prioridades.*

#### 4.6. Efecto de las prioridades y finalización del programa

Las propiedades anteriores corresponden a la red sin prioridades. Una política puede restringir las secuencias que efectivamente se ejecutan.

En PIPE, al dar prioridad a las transiciones inmediatas sobre las temporales, el grafo obtenido tiene 33 estados. Puede alcanzarse un régimen donde tarjeta y transferencia se alternan ocupando los recursos y alto riesgo deja de tener oportunidades. T4 y T5 pierden vivacidad bajo esa semántica, aunque el sistema puede seguir procesando pagos.

![Grafo de alcanzabilidad con prioridad de transiciones inmediatas](capturas/Captura5.png)

*Figura 7. Grafo de 33 estados bajo la semántica GSPN de PIPE.*

En Java, la política `priority` aplica prioridad estricta a T4: cada vez que T4 es candidata para despertar un hilo, se la elige. T4 solo es candidata cuando está sensibilizada (hay un token en P1 y ambos recursos están libres) y hay un trabajador esperando en ella. Por eso la prioridad no impide que tarjeta y transferencia usen los recursos mientras T4 no puede dispararse.

En las 12 corridas realizadas, los tres flujos procesaron pagos con ambas políticas. Esa evidencia experimental no demuestra ausencia de inanición para toda ejecución posible. Los resultados se analizan en la sección 10.

La simulación incorpora además una condición de cierre. Después de 200 admisiones se impiden nuevos disparos de T0. Al completarse las 200 salidas mediante T9, el monitor despierta a los hilos para que terminen. Este cierre es una restricción de la aplicación sobre la red cíclica.

### 5. Organización del programa

La implementación se organiza en paquetes que distribuyen las responsabilidades de configuración, ejecución, sincronización, políticas y registro.

| Paquete | Clases principales | Responsabilidad |
|---|---|---|
| `app` | `Main` | Construir el sistema, iniciar los hilos, esperar su finalización y mostrar los resultados. |
| `red` | `ConfigPagos`, `RedPetri` | Definir la red, mantener el marcado, comprobar la sensibilización y aplicar los disparos. |
| `monitor` | `MonitorInterface`, `Monitor`, `ControlTemporal`, `Mutex`, `Colas` | Proteger el estado compartido, controlar las ventanas temporales y coordinar las solicitudes de disparo. |
| `politica` | `Politica`, `RandomPolicy`, `PriorityPolicy` | Seleccionar la transición a despertar entre las candidatas. |
| `hilos` | `Worker` y sus subclases | Ejecutar repetidamente las secuencias asignadas a cada trabajador. |
| `registro` | `Logger`, `InvariantChecker` | Registrar los disparos, las llamadas a la política y los invariantes, y analizar los ciclos completados. |

#### 5.1. Configuración de la red

`ConfigPagos` centraliza los datos del modelo de pagos:

- Matrices de consumo y producción.
- Marcado inicial.
- Tiempos de las transiciones.
- Invariantes de plaza y sus constantes.
- Transiciones de admisión y salida.
- Objetivo de 200 ciclos.
- Ruta del archivo de registro.

Dispone de constructores que permiten utilizar la configuración predeterminada o proporcionar otra ruta de registro y otros tiempos.

`Main` entrega al monitor la red, la política, el registro y los tiempos α obtenidos de `getAlphaTimes()`. De esta manera, la lógica de sincronización puede operar sin identificar directamente las plazas o transiciones del sistema de pagos.

#### 5.2. Estado y dinámica de la red

`RedPetri` conserva el marcado actual y los contadores de disparos. Sus operaciones principales son:

| Método | Función |
|---|---|
| `isSensitised(t)` | Comprueba los requisitos de entrada de una transición y el límite de admisiones. |
| `getSensitisedTransitions()` | Construye el vector de sensibilización. |
| `fire(t)` | Actualiza el marcado, incrementa el contador y verifica los invariantes de plaza. |
| `isFinished()` | Indica si se alcanzó el objetivo de salidas. |
| `getMarcadoActual()` | Devuelve una copia del marcado para consultar el estado. |
| `getFireCount(t)` | Devuelve la cantidad de disparos de una transición. |

`RedPetri` delega la coordinación concurrente en el monitor. Durante la simulación, los trabajadores solicitan sus disparos mediante `MonitorInterface`.

#### 5.3. Arranque y finalización

`Main` selecciona la política a partir de los argumentos, prepara la configuración y construye la red, el registro y el monitor.

Después crea los nueve hilos, los inicia y espera su finalización mediante `join()`. Una vez que todos terminaron, cierra el registro, solicita su análisis exigiendo exactamente 200 ciclos completos y escribe el log de invariantes.

La salida informa los conteos y porcentajes por flujo, la validez del registro y la duración de la simulación. Cada corrida genera tres archivos cuyo nombre identifica la política y la fecha y hora (sección 9.1).

![Diagrama de clases](capturas/diagrama-clases.png)

*Figura 8. Clases del sistema y sus relaciones.*

### 6. Monitor y sincronización

El monitor concentra las solicitudes de disparo de los trabajadores. Su estado compartido incluye la red, la política, el control temporal y la información de las colas de espera.

Implementa `MonitorInterface`, que expone la operación:

boolean fireTransition(int transition)

El método devuelve `true` cuando la transición solicitada se dispara. Devuelve `false` cuando la simulación terminó o cuando el hilo fue interrumpido, indicando al trabajador que debe finalizar.

El monitor obtiene la cantidad de transiciones desde la red y consulta sus operaciones de sensibilización y disparo. Recibe además el vector de tiempos α y delega las ventanas temporales en `ControlTemporal`. La política solo interviene para elegir a quién despertar. La prioridad de alto riesgo pertenece a `PriorityPolicy`.

#### 6.1. Exclusión mutua

La clase `Mutex` utiliza un semáforo binario justo (FIFO) para controlar el acceso al monitor. Un hilo debe adquirirlo antes de consultar y modificar el estado compartido.

Bajo esta protección se realizan las siguientes operaciones:

- Comprobar si la simulación terminó.
- Consultar la sensibilización de la transición y el estado de su ventana temporal.
- Disparar una transición y verificar los invariantes de plaza.
- Registrar el disparo.
- Actualizar los contadores de espera, consultar a la política y registrar su decisión.

La comprobación y la actualización del marcado quedan dentro de la misma sección crítica. Esto evita que dos hilos decidan utilizar simultáneamente un recurso basándose en el mismo estado anterior. Las esperas, tanto temporales como en las colas, se realizan fuera del mutex.

#### 6.2. Espera por transición

`Colas` dispone de un semáforo inicializado en cero por cada transición. Estos semáforos permiten bloquear a los trabajadores que todavía no pueden avanzar.

El monitor mantiene un contador atómico `esperando[t]` por transición. El trabajador se contabiliza con el mutex tomado y antes de cederlo. Así puede ser seleccionado para despertar incluso si todavía no alcanzó la llamada bloqueante al semáforo.

Si la señal llega antes de que el trabajador se bloquee, el permiso queda disponible en el semáforo y su siguiente adquisición puede continuar.

Un despertar descuenta la espera con `retirarEspera(t)`, que solo decrementa el contador si es mayor que cero. Así, cuando un hilo interrumpido ya retiró su propia espera, no se despierta a un hilo de más.

#### 6.3. Control temporal

`ControlTemporal` guarda, para cada transición, el instante en que quedó sensibilizada. Después de cada disparo actualiza ese instante en las transiciones que pasaron a estar sensibilizadas y en la disparada, si sigue sensibilizada.

Cuando un trabajador solicita una transición sensibilizada, el control evalúa su ventana:

| Resultado | Condición |
|---|---|
| `NO_TEMPORAL` | α = 0: la transición es inmediata. |
| `ANTES_DE_VENTANA` | El tiempo transcurrido desde la sensibilización es menor que α. |
| `DENTRO_DE_VENTANA` | Ya transcurrió al menos α. No existe un estado posterior porque β = ∞. |

Si el resultado es `ANTES_DE_VENTANA`, el hilo marca `esperandoVentana[t]`, libera el mutex y duerme el tiempo restante fuera de la sección crítica. Después readquiere el mutex, baja la marca y vuelve a evaluar la transición.

A lo sumo un hilo duerme la ventana de una misma transición. Mientras tanto, los demás hilos que solicitan esa transición la encuentran como no sensibilizada y se anotan en su cola de espera. Además, la transición no es candidata para despertar a nadie.

El tiempo α es un mínimo. Si al volver el hilo debe esperar el mutex o su planificación se demora, la transición se dispara más tarde.

#### 6.4. Solicitud de un disparo

Cuando un trabajador llama a `fireTransition(t)`, el monitor sigue este procedimiento:

1. Adquiere el mutex. Si interrumpen al hilo, devuelve `false`.
2. Comprueba si se completó el objetivo de la simulación. Si terminó, libera el mutex y devuelve `false`.
3. Considera que `t` está sensibilizada si la red la tiene sensibilizada y ningún otro hilo duerme su ventana.
4. Si está sensibilizada pero antes de su ventana, espera como se describió en la sección 6.3 y reevalúa.
5. Si está sensibilizada y es inmediata o su ventana ya abrió, dispara, actualiza los instantes de sensibilización y registra el disparo. Si ese disparo terminó la simulación, despierta a todos los hilos, libera el mutex y devuelve `true`. En caso contrario, llama a `signalNext()` y devuelve `true`.
6. Si no está sensibilizada, incrementa `esperando[t]`, libera el mutex y espera en la cola de esa transición.
7. Cuando despierta, comprueba si la red terminó. Si continúa activa, recibió el testigo y vuelve a evaluar la solicitud dentro del bucle.

El monitor no consulta a la política antes de disparar. La política solo interviene en `signalNext()`, después de un disparo exitoso.

#### 6.5. Selección y paso de testigo

`signalNext()` calcula las transiciones candidatas: las que tienen trabajadores esperando, están sensibilizadas y no tienen otro hilo durmiendo su ventana.

Si existe al menos una candidata, llama a `politica.elegir(...)` y registra la llamada con `logger.logPolitica(...)`. Después descuenta un trabajador del contador de espera y libera un permiso en la cola de la transición elegida.

El hilo señalizador devuelve el control sin liberar el semáforo global del mutex. El trabajador despertado continúa con el acceso al monitor transferido mediante este protocolo. Mientras tanto, los nuevos hilos que intentan entrar siguen esperando en el mutex.

Este mecanismo se denomina paso de testigo. Si no existen candidatas, o si el trabajador elegido ya había retirado su espera por una interrupción, `signalNext()` libera el mutex y permite el ingreso de otro trabajador.

La política se consulta como máximo una vez por disparo exitoso y solo cuando hay al menos una candidata.

#### 6.6. Esperas temporales y paralelismo

Las esperas temporales se realizan en el monitor, pero fuera del mutex. Durante ellas, el hilo que duerme no bloquea a los demás.

Por ejemplo, después de T1 el flujo de tarjeta mantiene reservado el gateway mientras se cumplen las ventanas de T2 y T3. En ese intervalo, el trabajador de transferencia puede avanzar utilizando el antifraude.

Los disparos modifican el marcado bajo exclusión mutua, mientras que las esperas de flujos que utilizan recursos distintos pueden solaparse. Alto riesgo, en cambio, mantiene ocupados ambos recursos durante la ventana de T5.

#### 6.7. Interrupciones y cierre de los trabajadores

Cuando se alcanza la salida número 200, el monitor libera permisos en todas las colas para despertar a los trabajadores bloqueados y permitir que también avancen los que lleguen tarde a esperar.

Los trabajadores despertados por el cierre reciben `false` y terminan. En este caso salen sin liberar nuevamente el mutex, porque el despertar de cierre no les transfiere el testigo.

Los hilos que todavía esperan en la entrada del monitor adquieren el mutex, detectan la finalización, lo liberan y reciben `false`.

Si un trabajador es interrumpido, el monitor deja consistente su estado según dónde se encuentre el hilo:

- En la entrada del mutex, `adquirir()` devuelve `false` y el hilo sale sin entrar al monitor.
- Durante la espera de una ventana, readquiere el mutex sin interrupción, baja la marca `esperandoVentana[t]`, conserva la marca de interrupción, libera el mutex y devuelve `false`.
- En la cola de una transición, retira su espera. Si un `signalNext()` ya la había descontado, consume el permiso asignado y libera el mutex que le habían transferido, salvo que la red haya terminado.
- Si recibió el testigo pero estaba interrumpido, libera el mutex y devuelve `false`.

Finalmente, `Main` espera a todos mediante `join()` antes de cerrar y analizar el registro.

![Diagrama de secuencia](capturas/diagrama-secuencia.png)

*Figura 9. Solicitud de disparo, control temporal, consulta a la política y coordinación mediante paso de testigo.*

### 7. Trabajadores y distribución de hilos

`Worker` es una clase abstracta que implementa `Runnable`. Cada trabajador recibe el monitor y una secuencia de transiciones.

En su método `run()`, recorre repetidamente la secuencia asignada y llama a `fireTransition(t)` para cada transición. Las esperas temporales las gestiona el monitor, no el trabajador.

Si la llamada devuelve `true`, el trabajador continúa con la siguiente transición. Si devuelve `false`, finaliza su ejecución. El bucle también termina si el hilo está interrumpido.

Un trabajador puede procesar muchas transacciones durante una corrida. Los tokens representan las transacciones y los recursos dentro del modelo, mientras que los hilos ejecutan los segmentos asignados.

#### 7.1. Asignación de responsabilidades

La implementación utiliza nueve hilos distribuidos de la siguiente manera:

| Clase | Secuencia repetida | Cantidad de hilos |
|---|---|---:|
| `AdmisionWorker` | T0 | 3 |
| `TarjetaWorker` | T1, T2, T3 | 1 |
| `AltoRiesgoWorker` | T4, T5 | 1 |
| `TransferenciaWorker` | T6, T7, T8 | 1 |
| `SalidaWorker` | T9 | 3 |
| **Total** | | **9** |

Los constructores de las subclases proporcionan la secuencia correspondiente a la clase base. La lógica de repetición y finalización se concentra en `Worker`.

![Distribución de responsabilidades de los hilos](capturas/DiagramaHilos.drawio.png)

*Figura 10. Segmentos de la red asignados a los trabajadores.*

#### 7.2. Justificación del reparto

El conflicto de ruteo se encuentra en P1, donde las transacciones pueden continuar por T1, T4 o T6. Se asigna un hilo a cada uno de los tres flujos posteriores a ese conflicto.

Los invariantes de recurso limitan a una la cantidad de transacciones simultáneas en cada flujo. Tarjeta y transferencia pueden ejecutarse concurrentemente porque utilizan recursos diferentes. Alto riesgo ocupa ambos recursos durante su procesamiento.

En P9 confluyen los tres caminos. Como esta plaza puede acumular hasta tres tokens, se asignan tres trabajadores a T9, siguiendo el criterio del enunciado para el tramo posterior a la confluencia.

Para T0 se adoptan tres trabajadores, tomando como referencia los tres tokens de P0 y el criterio ilustrado en la figura de ejemplo del enunciado. El texto del caso anterior al conflicto también admite la interpretación de asignar un solo hilo a T0, lo que daría siete hilos en total. El grupo adoptó la alternativa de nueve hilos. Como T0 es inmediata y su disparo se ejecuta dentro del monitor, el aporte de sus trabajadores se concentra en atender las admisiones disponibles.

#### 7.3. Alcance del paralelismo

La cantidad de hilos indica cuántos trabajadores participan en la ejecución. Los disparos se realizan de a uno bajo la protección del monitor.

El solapamiento se produce durante las esperas temporales, que el monitor realiza fuera de la sección crítica. En particular, tarjeta y transferencia pueden mantener una transacción en proceso cada una. Cuando alto riesgo está en procesamiento, ambos recursos quedan reservados por ese flujo.

La finalización de cada trabajador depende del valor devuelto por el monitor. Esto permite que todos compartan el mismo criterio de cierre al completarse las 200 transacciones.

### 8. Políticas de selección

La interfaz `Politica` define una única operación:

| Método | Responsabilidad |
|---|---|
| `elegir(candidatas)` | Seleccionar la transición a despertar entre las candidatas. |

Una transición es candidata cuando está sensibilizada, tiene al menos un trabajador esperando y ningún otro hilo duerme su ventana temporal. El monitor invoca la política una sola vez por disparo exitoso, desde `signalNext()`, y solo cuando hay al menos una candidata. La operación devuelve el índice de la transición elegida, o `-1` si no hay candidatas.

La política no decide si una transición puede dispararse, porque eso lo determinan la red y el control temporal. Solo resuelve a qué trabajador se le pasa el testigo.

#### 8.1. Política aleatoria

`RandomPolicy.elegir(...)` cuenta las candidatas, sortea una posición entre ellas y devuelve el índice de la transición correspondiente. Todas las candidatas de esa llamada tienen la misma probabilidad de ser seleccionadas. Si el conjunto está vacío, devuelve `-1`.

El reparto final por flujo depende de los conjuntos de candidatas que aparecen durante la ejecución, de los recursos disponibles, de los tiempos y del orden de llegada de los trabajadores.

#### 8.2. Política priorizada

`PriorityPolicy` recibe por constructor el índice de la transición prioritaria, que `Main` configura en T4. Si esa transición es candidata, la elige siempre. En caso contrario, delega la elección en `RandomPolicy`.

Se trata de una prioridad estricta. No recibe parámetros adicionales y no utiliza probabilidades.

#### 8.3. Alcance de la prioridad

T4 solo es candidata cuando hay un token en P1, los dos recursos están libres y un trabajador espera en ella. La prioridad ordena únicamente a las candidatas de una misma llamada. No reserva los recursos ni retrasa a T1 y T6 cuando T4 no puede dispararse.

En las corridas con `priority`, T4 fue elegida en todas las llamadas en que figuraba como candidata. Sin embargo, la participación de alto riesgo fue solo algo mayor que con `random`, porque T4 pocas veces llegó a ser candidata (sección 10.5).

#### 8.4. Garantías

Con prioridad estricta, si T4 fuera candidata en todas las llamadas, tarjeta y transferencia no recibirían oportunidades. En las corridas realizadas ambos flujos procesaron pagos, pero esa evidencia no garantiza un tiempo máximo de espera ni demuestra ausencia de inanición en toda ejecución posible.

### 9. Registro y verificación de la ejecución

#### 9.1. Registros de la ejecución

`Logger` abre un archivo mediante `BufferedWriter` y lo mantiene abierto durante la corrida. Después de cada disparo exitoso, el monitor llama a `logTransition(t)` para escribir la transición y su instante temporal. Además, cada vez que consulta a la política, llama a `logPolitica(candidatas, elegida)`, que solo acumula la entrada en memoria.

Durante la ejecución normal, ambas llamadas se realizan dentro de la sección crítica del monitor. Esto conserva el orden de los eventos. Las entradas de política se vuelcan a disco recién al cerrar el registro, para no alargar la sección crítica.

Cada corrida genera tres archivos que comparten el identificador `<política>_<fecha y hora>`. Por ejemplo, `ejecucion_priority_2026-11-30_01-07-59-589`:

| Archivo | Contenido |
|---|---|
| `ejecucion_<id>.log` | Una línea por disparo: `T<t> <timestamp en ms>`. Es el registro que analiza `InvariantChecker`. |
| `ejecucion_<id>_politica.log` | Una línea por llamada a la política: número, instante relativo, hilo, candidatas, transición elegida y motivo. |
| `ejecucion_<id>_invariantes.log` | Llegadas a P9 en orden, ciclos completos por tipo con sus porcentajes, expresiones regulares utilizadas, cruce de resultados, residuo y veredicto. |

Por ejemplo, una línea del log de política con prioridad estricta es:

    3  306,465  Tarjeta-0  [T4,T9]  T4  T4 candidata -> prioridad estricta

Indica que el hilo `Tarjeta-0` invocó a la política con T4 y T9 como candidatas y que se eligió T4 porque es la transición prioritaria.

Una vez que terminaron los trabajadores, `Main` cierra el registro, lo que vuelca a disco el log de política. Después analiza el registro de disparos y escribe el log de invariantes.

#### 9.2. Verificación de invariantes de plaza

Después de cada disparo, `RedPetri` evalúa los tres invariantes de plaza definidos en la sección 4.3.

Cada comprobación calcula la suma ponderada de tokens y la compara con su constante. Si alguna ecuación falla, se lanza una excepción.

Esta verificación controla la conservación de las transacciones y de los recursos durante toda la corrida.

#### 9.3. Verificación de invariantes de transición

`InvariantChecker` lee las transiciones del archivo y construye una secuencia para analizarla mediante expresiones regulares.

El análisis busca los tres ciclos básicos:

- Tarjeta: T0, T1, T2, T3, T9.
- Alto riesgo: T0, T4, T5, T9.
- Transferencia: T0, T6, T7, T8, T9.

Los patrones permiten reconocer estos ciclos cuando sus etapas aparecen intercaladas con disparos de otros flujos. Al identificar un ciclo, se eliminan sus transiciones y se preservan los disparos intermedios para continuar el análisis.

El procedimiento se repite hasta que ya no puede reducir la secuencia. La corrida se acepta cuando el registro se reduce completamente y se reconocen exactamente 200 ciclos.

`Main` utiliza `procesarLog(ruta, totalEsperado)` para obtener en una sola operación la validez, los conteos por flujo y las transiciones restantes.

El log de invariantes agrega un cruce de resultados. T3, T5 y T8 depositan un token en P9 y el ciclo se completa con T9. El cruce compara la cantidad de llegadas a P9 de cada tipo con los ciclos que reconocieron las expresiones regulares, y comprueba que no queden tokens pendientes en P9.

#### 9.4. Pruebas y comprobaciones

Las pruebas unitarias del proyecto cubren los siguientes aspectos:

| Clase de prueba | Qué comprueba |
|---|---|
| `RedPetriTest` | Marcado inicial y sensibilización, los tres ciclos, concurrencia de tarjeta y transferencia, disparo de una transición no sensibilizada y freno de admisiones en 200. |
| `ControlTemporalTest` | Evaluación de la ventana temporal, actualización de los instantes de sensibilización, marca de espera por transición e interrupción del sueño. |
| `MonitorTest` | Exclusión mutua, espera y reactivación de trabajadores, finalización del sistema, ventana temporal, un único hilo durmiendo cada ventana, no consultar la política al esperar una ventana e interrupciones en la ventana y en la cola. |
| `RandomPolicyTest` | Una candidata, ninguna candidata y varias candidatas. |
| `PriorityPolicyTest` | T4 siempre elegida cuando es candidata, elección entre las restantes cuando no lo es, ausencia de candidatas, índice negativo inválido y prioridad de la transición recibida por constructor. |
| `InvariantCheckerTest` | Los tres invariantes, ciclos intercalados, secuencias incompletas, transiciones huérfanas, total esperado y porcentajes. |
| `WorkerTest` | Secuencia de disparos hasta que el monitor devuelve `false` y finalización ante una interrupción. |
| `LoggerTest` | Construcción por defecto, escritura ordenada de transiciones con timestamps y distinción entre llegada a P9 y ciclo completo, con y sin T9. |

Las corridas completas que se presentan a continuación complementan esas pruebas con ambas políticas, tiempos activados y verificación del registro.


### 10. Resultados y análisis temporal

#### 10.1. Configuración utilizada

Las doce corridas iniciales se realizaron con la configuración predeterminada de `ConfigPagos`:

| Transición | Tiempo α |
|---|---:|
| T2 | 110 ms |
| T3 | 110 ms |
| T5 | 120 ms |
| T7 | 110 ms |
| T8 | 110 ms |

Las demás transiciones tienen tiempo de espera configurado en cero.

Se ejecutaron 6 corridas con cada política. Todas completaron 200 ciclos, validaron el registro y finalizaron los nueve hilos. En todas, el log de invariantes terminó con `Veredicto: OK` y el cruce entre llegadas a P9 y ciclos completos dio `OK`.

Una versión anterior del programa, con prioridad probabilística y otros tiempos, no es comparable con la actual y no se utiliza en este análisis.

#### 10.2. Mediciones

La corrida se identifica por su hora de inicio del 30/11/2026. Los identificadores completos de los archivos figuran en `resultados/analisis/corridas-temporales.md`. La duración es el intervalo entre el primer y el último disparo del registro.

| Política | Corrida | Tarjeta | Alto riesgo | Transferencia | Duración |
|---|---|---:|---:|---:|---:|
| `random` | 01:10:49 | 92 | 15 | 93 | 22,749 s |
| `random` | 01:12:38 | 77 | 46 | 77 | 22,969 s |
| `random` | 01:13:13 | 79 | 42 | 79 | 22,930 s |
| `random` | 01:23:06 | 89 | 21 | 90 | 22,665 s |
| `random` | 01:23:40 | 92 | 16 | 92 | 22,518 s |
| `random` | 01:24:08 | 97 | 6 | 97 | 22,403 s |
| `priority` | 01:07:59 | 83 | 35 | 82 | 23,135 s |
| `priority` | 01:08:52 | 72 | 56 | 72 | 23,089 s |
| `priority` | 01:09:49 | 94 | 13 | 93 | 22,724 s |
| `priority` | 01:19:22 | 88 | 25 | 87 | 22,877 s |
| `priority` | 01:19:54 | 91 | 17 | 92 | 22,806 s |
| `priority` | 01:21:30 | 87 | 26 | 87 | 22,799 s |

Los registros de las 12 corridas se conservan en `resultados/evidencias/`.

#### 10.3. Estimación analítica

Tarjeta ocupa el gateway durante las esperas de T2 y T3. Transferencia ocupa el antifraude durante las esperas de T7 y T8. Alto riesgo ocupa ambos recursos durante la espera de T5.

Sean:

- nC: cantidad de pagos con tarjeta.
- nR: cantidad de pagos de alto riesgo.
- nB: cantidad de transferencias.
- αt: tiempo configurado para la transición t.

Para cada corrida, las ocupaciones mínimas acumuladas son:

G = nC × (α2 + α3) + nR × α5

F = nB × (α7 + α8) + nR × α5

La duración de la corrida debe ser al menos:

Tmin = máximo(G, F)

Se toma el máximo porque tarjeta y transferencia pueden utilizar sus recursos en paralelo. Los pagos de alto riesgo requieren ambos recursos y se incluyen en las dos sumas.

Esta estimación utiliza el reparto observado en cada corrida. Permite comprobar la coherencia de la duración medida con los tiempos de ocupación requeridos por esos pagos.

Por ejemplo, en la primera corrida con `priority`, el gateway acumuló:

83 × 0,220 s + 35 × 0,120 s = 22,46 s

La duración medida fue de 23,135 s, aproximadamente 0,68 s por encima del mínimo.

Como G + F = 0,22 × (nC + nB) + 0,24 × nR y nC + nB + nR = 200, se cumple:

Tmin ≥ (G + F) / 2 = 22 s + 0,01 s × nR ≥ 22 s

Con los tiempos configurados, la duración de una corrida no puede ser menor que 22 s, cualquiera sea el reparto entre flujos. Con 100 ms en lugar de 110 ms, esa cota sería 20 s + 0,02 s × nR, que coincide con el límite inferior de 20 s cuando no hay pagos de alto riesgo y no deja margen para la coordinación de los hilos. Por ese motivo `ConfigPagos` utiliza 110 ms.

#### 10.4. Comparación de tiempos medios

Se calculó el mínimo estimado de cada corrida y se promediaron las seis corridas de cada política.

| Política | Mínimo estimado medio | Duración media | Diferencia media |
|---|---:|---:|---:|
| `random` | 22,28 s | 22,71 s | 0,43 s |
| `priority` | 22,36 s | 22,91 s | 0,55 s |

La duración medida incluye las esperas configuradas, la coordinación de los hilos, el registro y los intervalos en que los recursos quedan libres. Además, la reanudación de un hilo después de una espera depende de la planificación del sistema operativo.

Las 12 corridas duraron entre 22,40 y 23,14 s, de 0,34 a 0,68 s por encima de su mínimo estimado, y todas quedaron dentro del rango de 20 a 40 segundos. Con `priority` la duración media fue algo mayor (22,91 s frente a 22,71 s). Una parte se explica por la cota de la sección 10.3, que crece 0,01 s por cada pago de alto riesgo.

#### 10.5. Efecto de las políticas

Al sumar las seis corridas de cada política se obtiene:

| Política | Tarjeta | Alto riesgo | Transferencia |
|---|---:|---:|---:|
| `random` | 526 (43,83 %) | 146 (12,17 %) | 528 (44,00 %) |
| `priority` | 515 (42,92 %) | 172 (14,33 %) | 513 (42,75 %) |

La prioridad estricta sobre T4 aumentó la participación de alto riesgo del 12,17 % al 14,33 %, una diferencia de 2,17 puntos porcentuales.

La variabilidad entre corridas es mucho mayor que esa diferencia. Alto riesgo osciló entre 6 y 46 pagos por corrida con `random` (15, 46, 42, 21, 16, 6) y entre 13 y 56 con `priority` (35, 56, 13, 25, 17, 26). Los rangos se solapan casi por completo. Por eso, con seis corridas por política, estas mediciones muestran una tendencia pero no permiten afirmar que la diferencia sea estadísticamente significativa.

Tarjeta y transferencia procesaron pagos en las 12 corridas. Su cantidad difirió como máximo en un pago dentro de cada corrida, lo que es coherente con que ambos flujos avancen en paralelo sobre recursos distintos.

#### 10.6. Registro de la política

El log de política permite observar cómo actuó cada política. Con `priority`, T4 figuró como candidata en 172 llamadas y fue elegida en 172: la prioridad estricta se cumplió en todas. Con `random`, T4 figuró como candidata en 262 llamadas y fue elegida en 146 (55,7 %), lo que concuerda con un sorteo entre las candidatas de cada llamada. El promedio fue de 469 llamadas por corrida con `random` y de 482 con `priority`.

La prioridad solo puede actuar cuando T4 llega a ser candidata, y eso ocurrió pocas veces. Tarjeta y transferencia mantienen los recursos ocupados casi todo el tiempo: en la primera corrida con `priority`, el gateway estuvo reservado como mínimo 22,46 s de los 23,14 s de la corrida. Una explicación posible, que estos registros no verifican, es que T3 y T8 se disparan con pocos milisegundos de diferencia. Si T1 o T6 retoma el recurso que acaba de liberarse antes de que se libere el otro, T4 deja de estar sensibilizada.

Las mediciones iniciales se limitan a seis corridas por política. Permiten comparar los escenarios ensayados y comprobar el rango temporal en esas ejecuciones, mientras que una caracterización estadística más amplia requeriría más repeticiones.


#### 10.7. Comparación al variar los tiempos

Se realizaron doce corridas adicionales sobre el commit `4cf57f9`, tres por política y configuración, manteniendo los nueve trabajadores, los 200 ciclos y el resto del programa. Se comparó la configuración predeterminada (`base-110`) con una copia aislada donde únicamente T8 pasó de 110 a 150 ms (`t8-150`). T2, T3 y T7 permanecieron en 110 ms y T5 en 120 ms. El proyecto conserva su configuración predeterminada.

Se volvió a medir la base en la misma sesión. Las corridas fueron secuenciales y el orden de configuraciones y políticas se alternó entre repeticiones. La duración corresponde al primer y último disparo del log, igual que en la sección 10.2.

| Configuración | Política | Duración media | Cota analítica media | Diferencia media | Alto riesgo (sobre 600) |
|---|---|---:|---:|---:|---:|
| `base-110` | `random` | 23,98 s | 22,57 s | 1,41 s | 159 (26,50 %) |
| `base-110` | `priority` | 24,19 s | 22,43 s | 1,76 s | 117 (19,50 %) |
| `t8-150` | `random` | 25,65 s | 24,08 s | 1,57 s | 17 (2,83 %) |
| `t8-150` | `priority` | 25,50 s | 24,10 s | 1,40 s | 11 (1,83 %) |

Para la cota se utilizó `G = 0,220 × nC + 0,120 × nR`. El antifraude requiere `F = 0,220 × nB + 0,120 × nR` en la base y `F = 0,260 × nB + 0,120 × nR` en la variante. La cota de cada corrida es `máximo(G, F)` y la tabla promedia las tres cotas de cada combinación.

Al aumentar únicamente T8, la duración media aumentó 1,68 s con `random` y 1,31 s con `priority`. Cada transferencia requiere 40 ms adicionales de ocupación mínima del antifraude, pero tarjeta puede seguir avanzando con el gateway. Por eso no corresponde sumar 40 ms por cada transferencia directamente a la duración total: también cambia el reparto y se solapan los dos flujos.

En ambas configuraciones de esta muestra, `priority` tuvo menos pagos de alto riesgo que `random`, aunque eligió T4 siempre que fue candidata. La cantidad de oportunidades de selección también varió entre corridas: la prioridad no garantiza un porcentaje fijo de los 200 pagos. Los resultados corresponden a tres repeticiones por combinación y no demuestran un reparto determinista ni una diferencia estadísticamente significativa entre políticas.

Las doce ejecuciones completaron 200 ciclos, validaron los registros y finalizaron los nueve trabajadores. Duraron entre 23,936 y 25,948 s. Los resultados individuales y la distribución por flujo están en la comparación adicional de `resultados/analisis/corridas-temporales.md`; los registros, salidas y parámetros de reproducción se conservan en `resultados/evidencias/comparacion-tiempos-2026-11-30/`.


### 11. Conclusiones y ejecución

#### 11.1. Conclusiones

La implementación reproduce la dinámica de la red de Petri mediante trabajadores coordinados por un monitor. La comprobación y el disparo bajo exclusión mutua permiten reservar los recursos de acuerdo con el marcado.

El paso de testigo coordina la continuidad de los trabajadores en espera. El monitor gestiona las ventanas temporales con `ControlTemporal`: el hilo que encuentra una transición antes de su ventana duerme fuera del mutex, lo que permite el solapamiento de tarjeta y transferencia cuando utilizan recursos distintos.

Los invariantes de plaza se verifican después de cada disparo. Los tres registros de cada corrida permiten comprobar los ciclos completos, identificar su distribución por flujo, exigir el total de 200 y revisar cada decisión de la política.

En las doce corridas iniciales, la prioridad estricta sobre T4 aumentó la participación de alto riesgo del 12,17 % al 14,33 % en promedio, una diferencia menor que la variabilidad entre corridas. Los registros de política muestran que T4 fue elegida siempre que fue candidata, pero que pocas veces lo fue. El reparto observado depende de la política, de los tiempos y de la planificación de los trabajadores.

Con los tiempos de 110 ms y 120 ms, las 12 corridas iniciales duraron entre 22,40 y 23,14 s, dentro del rango de 20 a 40 segundos, con registros válidos y todos los hilos terminados. La estimación analítica establece una cota inferior de 22 s válida para cualquier reparto entre flujos; la duración concreta sí depende del reparto y de la ejecución.

#### 11.2. Compilación y pruebas

El proyecto requiere JDK 21 o superior e incluye Maven Wrapper.

Desde PowerShell, en la raíz del repositorio:

    .\mvnw.cmd package

Desde Linux o macOS:

    ./mvnw package

El comando compila el proyecto, ejecuta las pruebas y genera `target/tpfinal.jar`.

Para ejecutar solamente las pruebas:

    .\mvnw.cmd test

En Linux o macOS:

    ./mvnw test

#### 11.3. Ejecución de las políticas

En Windows:

    java -jar .\target\tpfinal.jar random
    java -jar .\target\tpfinal.jar priority

En Linux o macOS:

    java -jar target/tpfinal.jar random
    java -jar target/tpfinal.jar priority

Sin argumentos se utiliza `random`. La política `priority` aplica prioridad estricta a T4 y no recibe parámetros adicionales.

Después de modificar el código o los tiempos es necesario volver a generar el JAR.

#### 11.4. Archivos de resultados

Cada corrida genera tres registros en `resultados/logs/`: el de disparos, el de política y el de invariantes. El nombre contiene la política y la fecha y hora.

El resumen final informa si se alcanzó el objetivo de salidas, la validez del registro, los conteos y porcentajes por flujo y la duración de la ejecución.

Git ignora `resultados/logs/`. Los registros utilizados para el análisis deben copiarse a `resultados/evidencias/` y conservarse junto con los resultados de las mediciones.

### 12. Referencias

1. Cátedra de Programación Concurrente y Paralela. *Enunciado del Trabajo Práctico Final 2026*.

2. *Algoritmos para determinar cantidad y responsabilidad de hilos en sistemas embebidos modelados con Redes de Petri S³PR*. Referencia indicada en el enunciado.
   https://www.researchgate.net/publication/358104149_Algoritmos_para_determinar_cantidad_y_responsabilidad_de_hilos_en_sistemas_embebidos_modelados_con_Redes_de_Petri_S_3_PR1

3. Grupo Programación Con Currente. *Análisis de la red de Petri en PIPE*.
   Documento del proyecto: `docs/AnalisisPIPE.md`.

4. Grupo Programación Con Currente. *Corridas con tiempos activados y análisis temporal*.
   Documento del proyecto: `resultados/analisis/corridas-temporales.md`.
