package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;

/**
 * Señal SOLO PARA PRUEBAS (SUG-37): deja que la herramienta de verificación (por adb) sepa qué tecla
 * flotante se está presionando, en qué dirección y qué decidió la app al soltarla, sin depender de
 * ningún aviso en pantalla.
 *
 * ZONA SENSIBLE: el teclado ve todo lo que se escribe. Por eso esta clase:
 *  - guarda SOLO números y nombres de gesto (tecla, dirección, gesto, modo) y dos cuentas (seq, escritos);
 *    nunca el texto de una tecla ni nada de lo escrito;
 *  - guarda SOLO el último gesto (se pisa con cada gesto nuevo), sin historial;
 *  - guarda SOLO en memoria: nada de Log, disco, red ni broadcast;
 *  - solo se puede leer con adb (dumpsys pide un permiso que las apps normales no tienen);
 *  - está APAGADA salvo que la app sea de pruebas (debuggable) Y el ajuste global
 *    "sugartype_verificacion" valga "1". Ese ajuste lo enciende y lo apaga la herramienta durante
 *    una corrida; en el uso diario no se anota nada.
 */
final class EstadoPrueba {

    /** Ajuste global del teléfono que hace de interruptor ("1" = encendido). */
    static final String AJUSTE = "sugartype_verificacion";

    private static final Object CERROJO = new Object();

    private static boolean activo = false;
    private static boolean presionada = false;
    private static String tecla = "-";
    private static String direccion = "-";
    private static String modo = "-";
    private static String ultimo = "-";
    private static int seq = 0;
    private static int escritos = 0;
    private static boolean sugerir = false;
    private static int palabraLen = 0;
    private static int palabraSeq = 0;
    private static int sugLen = 0;
    private static long sugUs = 0L;
    private static int sugSeq = 0;

    // Sonda temporal de exploración de trazo (SUG-87): solo coordenadas, tiempos y cuentas en memoria.
    private static final int MAX_PUNTOS_TRAZO = 80;
    private static boolean trazoEnCurso = false;
    private static int trazoSeq = 0;
    private static String trazoOrigen = "-";
    private static String trazoTermino = "-";
    private static int trazoPuntos = 0;
    private static int trazoHistoricos = 0;
    private static int trazoEventosOtros = 0;
    private static String trazoOtrosIds = "-";
    private static long trazoStartEventMs = 0L;
    private static long trazoLastEventMs = 0L;
    private static long trazoDuracionMs = 0L;
    private static int trazoStartX = 0;
    private static int trazoStartY = 0;
    private static int trazoEndX = 0;
    private static int trazoEndY = 0;
    private static long trazoMinDtMs = Long.MAX_VALUE;
    private static long trazoMaxDtMs = 0L;
    private static long trazoSumDtMs = 0L;
    private static int trazoDtCount = 0;
    private static long trazoMaxLagMs = 0L;
    private static long trazoSumLagMs = 0L;
    private static int trazoLagCount = 0;
    private static final StringBuilder trazoMuestra = new StringBuilder();
    private static int trazoMuestraCount = 0;

    private EstadoPrueba() {
    }

    /** ¿Está encendido el interruptor? (app de pruebas + ajuste en "1"). */
    private static boolean interruptorEncendido(Context contexto) {
        try {
            boolean deDepuracion = (contexto.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            return deDepuracion && "1".equals(Settings.Global.getString(contexto.getContentResolver(), AJUSTE));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** ¿Está activo el modo experimental Camino B (solo en app debuggable con interruptor encendido)? */
    static boolean caminoBActivo(Context contexto) {
        if (!interruptorEncendido(contexto)) {
            return false;
        }
        try {
            return "1".equals(Settings.Global.getString(
                    contexto.getContentResolver(),
                    "sugartype_verificacion_camino_b"
            ));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Un dedo se puso sobre la tecla (ACTION_DOWN). Aquí se lee el interruptor, una vez por toque. */
    static void abajo(Context contexto, int numeroTecla, String modoActual) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return;
            }
            activo = true;
            presionada = true;
            tecla = String.valueOf(numeroTecla);
            direccion = "NONE";
            modo = modoActual;
        }
    }

    /** El dedo se movió y la dirección que la app calcula cambió. */
    static void mueve(String nuevaDireccion) {
        synchronized (CERROJO) {
            if (activo && presionada) {
                direccion = nuevaDireccion;
            }
        }
    }

    /** El dedo se soltó (o el sistema canceló el toque). `gesto`: toque | sostener | deslizamiento:DIR | arrastre | ninguno. */
    static void suelta(String gesto) {
        synchronized (CERROJO) {
            if (!activo) {
                return;
            }
            presionada = false;
            ultimo = tecla + ":" + gesto;
            seq++;
            tecla = "-";
            direccion = "-";
        }
    }

    /** El sistema canceló el toque: solo se deja de estar presionada; no cuenta como gesto. */
    static void cancela() {
        synchronized (CERROJO) {
            if (activo) {
                presionada = false;
                tecla = "-";
                direccion = "-";
            }
        }
    }

    /** El teclado recibió la orden de escribir (después de soltar). Solo suma una cuenta. */
    static void escrito() {
        synchronized (CERROJO) {
            if (activo) {
                escritos++;
            }
        }
    }

    /** La palabra en curso cambió (solo si se permite sugerir y su largo; nunca el texto). */
    static void palabra(Context contexto, boolean permitirSugerir, int largoPalabra) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return;
            }
            activo = true;
            sugerir = permitirSugerir;
            palabraLen = Math.max(0, largoPalabra);
            palabraSeq++;
        }
    }

    /** Resultado de búsqueda de sugerencia (solo largo y microsegundos; nunca el texto). */
    static void sugerencia(Context contexto, int largoSugerencia, long duracionMicros) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return;
            }
            activo = true;
            sugLen = Math.max(0, largoSugerencia);
            sugUs = Math.max(0L, duracionMicros);
            sugSeq++;
        }
    }

    /** Inicio de un gesto de trazo (ACTION_DOWN). Solo guarda origen, coordenadas y tiempos. */
    static void trazoInicio(
            Context contexto,
            String origen,
            float rawX,
            float rawY,
            long eventTimeMs,
            long uptimeMs
    ) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return;
            }
            activo = true;
            if (trazoEnCurso && !origen.equals(trazoOrigen)) {
                registrarOtroOrigen(origen);
                return;
            }
            trazoEnCurso = true;
            trazoSeq++;
            trazoOrigen = origen;
            trazoTermino = "EN_CURSO";
            trazoPuntos = 1;
            trazoHistoricos = 0;
            trazoEventosOtros = 0;
            trazoOtrosIds = "-";
            trazoStartEventMs = eventTimeMs;
            trazoLastEventMs = eventTimeMs;
            trazoDuracionMs = 0L;
            trazoStartX = Math.round(rawX);
            trazoStartY = Math.round(rawY);
            trazoEndX = trazoStartX;
            trazoEndY = trazoStartY;
            trazoMinDtMs = Long.MAX_VALUE;
            trazoMaxDtMs = 0L;
            trazoSumDtMs = 0L;
            trazoDtCount = 0;
            long lagMs = Math.max(0L, uptimeMs - eventTimeMs);
            trazoMaxLagMs = lagMs;
            trazoSumLagMs = lagMs;
            trazoLagCount = 1;
            trazoMuestra.setLength(0);
            trazoMuestraCount = 0;
            agregarPuntoMuestra(trazoStartX, trazoStartY, 0L);
        }
    }

    /** Movimiento durante un trazo (ACTION_MOVE). */
    static void trazoMueve(
            String origen,
            float rawX,
            float rawY,
            long eventTimeMs,
            long uptimeMs,
            int historySize
    ) {
        synchronized (CERROJO) {
            if (!activo) {
                return;
            }
            if (!trazoEnCurso || !origen.equals(trazoOrigen)) {
                registrarOtroOrigen(origen);
                return;
            }
            int x = Math.round(rawX);
            int y = Math.round(rawY);
            long dtMs = Math.max(0L, eventTimeMs - trazoLastEventMs);
            trazoLastEventMs = eventTimeMs;
            if (dtMs < trazoMinDtMs) {
                trazoMinDtMs = dtMs;
            }
            if (dtMs > trazoMaxDtMs) {
                trazoMaxDtMs = dtMs;
            }
            trazoSumDtMs += dtMs;
            trazoDtCount++;
            long lagMs = Math.max(0L, uptimeMs - eventTimeMs);
            if (lagMs > trazoMaxLagMs) {
                trazoMaxLagMs = lagMs;
            }
            trazoSumLagMs += lagMs;
            trazoLagCount++;
            trazoPuntos++;
            trazoHistoricos += Math.max(0, historySize);
            trazoEndX = x;
            trazoEndY = y;
            trazoDuracionMs = Math.max(0L, eventTimeMs - trazoStartEventMs);
            agregarPuntoMuestra(x, y, trazoDuracionMs);
        }
    }

    /** Fin de un trazo (ACTION_UP o ACTION_CANCEL). */
    static void trazoFin(
            String origen,
            boolean cancelado,
            float rawX,
            float rawY,
            long eventTimeMs,
            long uptimeMs
    ) {
        synchronized (CERROJO) {
            if (!activo) {
                return;
            }
            if (!trazoEnCurso || !origen.equals(trazoOrigen)) {
                registrarOtroOrigen(origen);
                return;
            }
            int x = Math.round(rawX);
            int y = Math.round(rawY);
            long lagMs = Math.max(0L, uptimeMs - eventTimeMs);
            if (lagMs > trazoMaxLagMs) {
                trazoMaxLagMs = lagMs;
            }
            trazoSumLagMs += lagMs;
            trazoLagCount++;
            trazoEndX = x;
            trazoEndY = y;
            trazoDuracionMs = Math.max(0L, eventTimeMs - trazoStartEventMs);
            trazoEnCurso = false;
            trazoTermino = cancelado ? "CANCEL" : "UP";
            agregarPuntoMuestra(x, y, trazoDuracionMs);
        }
    }

    private static void registrarOtroOrigen(String origen) {
        trazoEventosOtros++;
        if ("-".equals(trazoOtrosIds)) {
            trazoOtrosIds = origen;
        } else if (!trazoOtrosIds.contains(origen)) {
            trazoOtrosIds = trazoOtrosIds + "," + origen;
        }
    }

    private static void agregarPuntoMuestra(int x, int y, long relMs) {
        if (trazoMuestraCount >= MAX_PUNTOS_TRAZO) {
            return;
        }
        if (trazoMuestra.length() > 0) {
            trazoMuestra.append(';');
        }
        trazoMuestra.append(x).append(',').append(y).append('@').append(relMs);
        trazoMuestraCount++;
    }

    /** Olvida el estado de toques del servicio flotante sin pisar el estado de palabra del IME. */
    static void limpiar() {
        synchronized (CERROJO) {
            vaciarToques();
            vaciarTrazo();
        }
    }

    /** Olvida el estado de palabra del IME (al salir del campo o destruirse el servicio). */
    static void limpiarPalabra() {
        synchronized (CERROJO) {
            vaciarPalabra();
        }
    }

    private static void vaciarToques() {
        activo = false;
        presionada = false;
        tecla = "-";
        direccion = "-";
        modo = "-";
        ultimo = "-";
        seq = 0;
        escritos = 0;
    }

    private static void vaciarTrazo() {
        trazoEnCurso = false;
        trazoSeq = 0;
        trazoOrigen = "-";
        trazoTermino = "-";
        trazoPuntos = 0;
        trazoHistoricos = 0;
        trazoEventosOtros = 0;
        trazoOtrosIds = "-";
        trazoStartEventMs = 0L;
        trazoLastEventMs = 0L;
        trazoDuracionMs = 0L;
        trazoStartX = 0;
        trazoStartY = 0;
        trazoEndX = 0;
        trazoEndY = 0;
        trazoMinDtMs = Long.MAX_VALUE;
        trazoMaxDtMs = 0L;
        trazoSumDtMs = 0L;
        trazoDtCount = 0;
        trazoMaxLagMs = 0L;
        trazoSumLagMs = 0L;
        trazoLagCount = 0;
        trazoMuestra.setLength(0);
        trazoMuestraCount = 0;
    }

    private static void vaciarPalabra() {
        sugerir = false;
        palabraLen = 0;
        palabraSeq = 0;
        sugLen = 0;
        sugUs = 0L;
        sugSeq = 0;
    }

    private static void vaciarTodo() {
        vaciarToques();
        vaciarTrazo();
        vaciarPalabra();
    }

    /** Resumen del último trazo para dumpsys (solo si el interruptor está encendido). */
    static String lineaTrazo(Context contexto) {
        if (!interruptorEncendido(contexto)) {
            return null;
        }
        synchronized (CERROJO) {
            long minDt = trazoDtCount > 0 ? trazoMinDtMs : 0L;
            long avgDt = trazoDtCount > 0 ? (trazoSumDtMs / trazoDtCount) : 0L;
            long avgLag = trazoLagCount > 0 ? (trazoSumLagMs / trazoLagCount) : 0L;
            return "SugarType-trazo: seq=" + trazoSeq
                    + " origen=" + trazoOrigen
                    + " termino=" + trazoTermino
                    + " puntos=" + trazoPuntos
                    + " hist=" + trazoHistoricos
                    + " dur_ms=" + trazoDuracionMs
                    + " start=" + trazoStartX + "," + trazoStartY
                    + " end=" + trazoEndX + "," + trazoEndY
                    + " dt_ms=" + minDt + "/" + avgDt + "/" + trazoMaxDtMs
                    + " lag_ms=" + avgLag + "/" + trazoMaxLagMs
                    + " otros_ev=" + trazoEventosOtros
                    + " otros_ids=" + trazoOtrosIds;
        }
    }

    /** Muestra de puntos del último trazo (x,y@ms). */
    static String lineaTrazoPuntos(Context contexto) {
        if (!interruptorEncendido(contexto)) {
            return null;
        }
        synchronized (CERROJO) {
            return "SugarType-trazo-puntos: " + (trazoMuestra.length() > 0 ? trazoMuestra.toString() : "-");
        }
    }

    /** La línea que lee la herramienta. Si el interruptor está apagado, no dice nada de ninguna tecla. */
    static String linea(Context contexto) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return "SugarType-verificacion: activo=no";
            }
            return "SugarType-verificacion: activo=si"
                    + " presionada=" + (presionada ? "si" : "no")
                    + " tecla=" + tecla
                    + " direccion=" + direccion
                    + " modo=" + modo
                    + " ultimo=" + ultimo
                    + " seq=" + seq
                    + " escritos=" + escritos
                    + " sugerir=" + (sugerir ? "si" : "no")
                    + " palabra_len=" + palabraLen
                    + " palabra_seq=" + palabraSeq
                    + " sug_len=" + sugLen
                    + " sug_us=" + sugUs
                    + " sug_seq=" + sugSeq;
        }
    }
}
