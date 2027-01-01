package io.github.r3tr0.elipse.ui;

import org.junit.jupiter.api.Test;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ConsoleStreamCaptureTest {

    @Test
    void capturesOutAndErrWhileRestoringOriginalStreams() {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        List<String> lines = new ArrayList<>();
        ConsoleStreamCapture capture = new ConsoleStreamCapture(lines::add);
        try {
            capture.install();
            System.out.println("desde salida estándar");
            System.err.println("desde error estándar");
            System.out.print("sin salto");
        } finally {
            capture.close();
        }

        assertSame(originalOut, System.out);
        assertSame(originalErr, System.err);
        assertEquals(
                List.of("desde salida estándar", "desde error estándar", "sin salto"),
                lines
        );
    }

    @Test
    void forwardsUnicodeLines() {
        List<String> lines = new ArrayList<>();
        LineForwardingOutputStream forwarder = new LineForwardingOutputStream(
                new java.io.ByteArrayOutputStream(), lines::add);
        PrintStream stream = new PrintStream(forwarder, true, StandardCharsets.UTF_8);

        stream.println("Descargando librerías de Minecraft 26.4.1…");
        forwarder.flushRemaining();

        assertEquals(List.of("Descargando librerías de Minecraft 26.4.1…"), lines);
    }
}
