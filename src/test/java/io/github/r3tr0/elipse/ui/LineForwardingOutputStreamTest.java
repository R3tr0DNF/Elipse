package io.github.r3tr0.elipse.ui;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LineForwardingOutputStreamTest {

    @Test
    void mirrorsBytesAndForwardsCompleteLines() throws Exception {
        ByteArrayOutputStream mirror = new ByteArrayOutputStream();
        List<String> lines = new ArrayList<>();
        LineForwardingOutputStream stream = new LineForwardingOutputStream(mirror, lines::add);

        byte[] payload = "hola\r\nmundo\n\nadiós".getBytes(StandardCharsets.UTF_8);
        stream.write(payload, 0, payload.length);
        stream.flushRemaining();

        assertEquals("hola\r\nmundo\n\nadiós", mirror.toString(StandardCharsets.UTF_8));
        assertEquals(List.of("hola", "mundo", "adiós"), lines);
    }

    @Test
    void keepsMultiByteUtf8IntactAcrossWrites() throws Exception {
        ByteArrayOutputStream mirror = new ByteArrayOutputStream();
        List<String> lines = new ArrayList<>();
        LineForwardingOutputStream stream = new LineForwardingOutputStream(mirror, lines::add);

        byte[] payload = "ñandú rüge\n".getBytes(StandardCharsets.UTF_8);
        for (byte value : payload) {
            stream.write(value);
        }

        assertEquals(List.of("ñandú rüge"), lines);
        assertEquals("ñandú rüge\n", mirror.toString(StandardCharsets.UTF_8));
    }
}
