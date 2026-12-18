package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Controlador en memoria de la lista ordenada de palabras sugeridas y el índice
 * actualmente visible en el botón «Sugerencia» (SUG-106).
 *
 * <p>Lógica pura sin dependencias de Android y sin registrar nunca texto en logs.
 * Al recibir una lista nueva, reinicia siempre el índice a {@code 0}. Al avanzar
 * ({@code +1}, deslizar arriba) o retroceder ({@code -1}, deslizar abajo), rota de
 * forma circular. Con 0 o 1 candidata no modifica nada ni lanza excepciones.
 */
public final class SuggestionCycleController {

    private final List<String> candidates = new ArrayList<>();
    private int currentIndex = 0;

    /**
     * Reemplaza la lista actual de candidatas (descartando nulos, vacíos y repetidos)
     * y reinicia siempre el índice visible a {@code 0}.
     *
     * @return la candidata en índice {@code 0}, o {@code ""} si no hay candidatas válidas.
     */
    public String setCandidates(List<String> newCandidates) {
        candidates.clear();
        currentIndex = 0;
        if (newCandidates == null || newCandidates.isEmpty()) {
            return "";
        }
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < newCandidates.size(); i++) {
            String raw = newCandidates.get(i);
            if (raw == null) {
                continue;
            }
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (seenLower.add(trimmed.toLowerCase(Locale.ROOT))) {
                candidates.add(trimmed);
            }
        }
        return getCurrentSuggestion();
    }

    /**
     * Avanza ({@code delta > 0}) o retrocede ({@code delta < 0}) de forma circular
     * sobre las candidatas actuales. Si hay 0 o 1 candidata, devuelve la actual sin cambios.
     */
    public String step(int delta) {
        int size = candidates.size();
        if (size <= 1 || delta == 0) {
            return getCurrentSuggestion();
        }
        currentIndex = ((currentIndex + delta) % size + size) % size;
        return candidates.get(currentIndex);
    }

    public String getCurrentSuggestion() {
        return candidates.isEmpty() ? "" : candidates.get(currentIndex);
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public int size() {
        return candidates.size();
    }

    public boolean hasMultipleCandidates() {
        return candidates.size() > 1;
    }

    public List<String> getCandidates() {
        return candidates.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(candidates));
    }

    public void clear() {
        candidates.clear();
        currentIndex = 0;
    }
}
