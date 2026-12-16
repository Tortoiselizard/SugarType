package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void extractsPreviousWordAfterSpaceAndWhileTypingPrefix() {
        CurrentWordExtractor.WordContext afterSpace = CurrentWordExtractor.extractWordContext("buenos ");
        assertEquals("buenos", afterSpace.getPreviousWord());
        assertEquals("", afterSpace.getCurrentWord());
        assertTrue(afterSpace.endsWithSpace());

        CurrentWordExtractor.WordContext withPrefix = CurrentWordExtractor.extractWordContext("Hola, buenos d");
        assertEquals("buenos", withPrefix.getPreviousWord());
        assertEquals("d", withPrefix.getCurrentWord());
        assertFalse(withPrefix.endsWithSpace());

        CurrentWordExtractor.WordContext afterOpening = CurrentWordExtractor.extractWordContext("¿buenos ");
        assertEquals("buenos", afterOpening.getPreviousWord());
        assertEquals("", afterOpening.getCurrentWord());
        assertTrue(afterOpening.endsWithSpace());
    }

    @Test
    public void clearsPreviousWordAcrossSentenceBoundariesOrNonWordTokens() {
        CurrentWordExtractor.WordContext afterComma = CurrentWordExtractor.extractWordContext("Hola, ");
        assertEquals("", afterComma.getPreviousWord());
        assertEquals("", afterComma.getCurrentWord());
        assertTrue(afterComma.endsWithSpace());

        CurrentWordExtractor.WordContext afterPeriod = CurrentWordExtractor.extractWordContext("Hola. ");
        assertEquals("", afterPeriod.getPreviousWord());
        assertTrue(afterPeriod.endsWithSpace());

        CurrentWordExtractor.WordContext afterNewline = CurrentWordExtractor.extractWordContext("buenos\nd");
        assertEquals("", afterNewline.getPreviousWord());
        assertEquals("d", afterNewline.getCurrentWord());
        assertFalse(afterNewline.endsWithSpace());

        CurrentWordExtractor.WordContext afterEmail = CurrentWordExtractor.extractWordContext("user@mail.com ");
        assertEquals("", afterEmail.getPreviousWord());

        CurrentWordExtractor.WordContext afterDigits = CurrentWordExtractor.extractWordContext("hola123 ");
        assertEquals("", afterDigits.getPreviousWord());

        CurrentWordExtractor.WordContext afterLeadingDigits = CurrentWordExtractor.extractWordContext("123hola ");
        assertEquals("", afterLeadingDigits.getPreviousWord());
    }
}
