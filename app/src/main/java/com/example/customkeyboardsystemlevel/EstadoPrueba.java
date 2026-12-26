package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;

import java.util.List;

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
    private static String trazo = "-";
    private static int trazoSeq = 0;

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

    /** IDs numéricos de los botones recorridos en el último trazo (nunca el texto de las teclas). */
    static void trazo(Context contexto, List<String> buttonIds) {
        boolean encendido = interruptorEncendido(contexto);
        synchronized (CERROJO) {
            if (!encendido) {
                vaciarTodo();
                return;
            }
            activo = true;
            trazo = formatearIdsNumericos(buttonIds);
            trazoSeq++;
        }
    }

    private static String formatearIdsNumericos(List<String> buttonIds) {
        if (buttonIds == null || buttonIds.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (String id : buttonIds) {
            if (id == null) {
                continue;
            }
            String trimmed = id.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                int parsed = Integer.parseInt(trimmed);
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(parsed);
            } catch (NumberFormatException ignored) {
                // Solo se anotan IDs numéricos; nunca texto de teclas.
            }
        }
        return sb.length() > 0 ? sb.toString() : "-";
    }

    /** Olvida el estado de toques del servicio flotante sin pisar el estado de palabra del IME. */
    static void limpiar() {
        synchronized (CERROJO) {
            vaciarToques();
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
        trazo = "-";
        trazoSeq = 0;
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
        vaciarPalabra();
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
                    + " sug_seq=" + sugSeq
                    + " trazo=" + trazo
                    + " trazo_seq=" + trazoSeq;
        }
    }
}
