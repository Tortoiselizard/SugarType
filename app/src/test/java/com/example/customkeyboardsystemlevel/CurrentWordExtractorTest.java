package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CurrentWordExtractorTest {

    @Test
    public void extractsPartialWordBeforeCursor() {
        assertEquals("est", CurrentWordExtractor.extract("Hola, cómo est"));
        assertEquals("est", CurrentWordExtractor.extract(new StringBuilder("Hola, cómo est")));
        assertEquals("palabra", CurrentWordExtractor.extract("palabra"));
    }

    @Test
    public void returnsEmptyWhenTextIsNullEmptyOrEndsWithSeparator() {
        assertEquals("", CurrentWordExtractor.extract(null));
        assertEquals("", CurrentWordExtractor.extract(""));
        assertEquals("", CurrentWordExtractor.extract("Hola "));
        assertEquals("", CurrentWordExtractor.extract("Hola,"));
        assertEquals("", CurrentWordExtractor.extract("Hola."));
        assertEquals("", CurrentWordExtractor.extract("Hola\n"));
        assertEquals("", CurrentWordExtractor.extract("Hola\t"));
        assertEquals("", CurrentWordExtractor.extract("Hola!"));
    }

    @Test
    public void preservesAccentsEnyeApostropheAndHyphenInsideWord() {
        assertEquals("niñ", CurrentWordExtractor.extract("el niñ"));
        assertEquals("está", CurrentWordExtractor.extract("ya está"));
        assertEquals("l'am", CurrentWordExtractor.extract("c'est l'am"));
        assertEquals("l\u2019am", CurrentWordExtractor.extract("c\u2019est l\u2019am"));
        assertEquals("co-op", CurrentWordExtractor.extract("en la co-op"));
        assertEquals("día", CurrentWordExtractor.extract("¿Qué día"));
    }

    @Test
    public void trimsLeadingApostrophesAndHyphens() {
        assertEquals("hola", CurrentWordExtractor.extract("'hola"));
        assertEquals("hola", CurrentWordExtractor.extract("--hola"));
        assertEquals("", CurrentWordExtractor.extract("hola -"));
        assertEquals("", CurrentWordExtractor.extract("hola '"));
    }
}
