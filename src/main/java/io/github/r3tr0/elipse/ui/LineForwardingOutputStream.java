package io.github.r3tr0.elipse.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Mirrors bytes to the original stream (terminal) while forwarding complete lines to the
 * launcher console. UTF-8 multi-byte characters split across writes are kept intact because
 * decoding happens only after a full line has been buffered.
 */
final class LineForwardingOutputStream extends OutputStream {

    private final OutputStream mirror;
    private final Consumer<String> lineConsumer;
    private final ByteArrayOutputStream lineBuffer = new ByteArrayOutputStream();
    private boolean closed;

    LineForwardingOutputStream(OutputStream mirror, Consumer<String> lineConsumer) {
        this.mirror = mirror;
        this.lineConsumer = lineConsumer;
    }

    @Override
    public synchronized void write(int value) throws IOException {
        if (closed) {
            return;
        }
        mirror.write(value);
        if (value == '\n') {
            emitLine();
        } else {
            lineBuffer.write(value);
        }
    }

    @Override
    public synchronized void write(byte[] bytes, int offset, int length) throws IOException {
        if (closed || bytes == null || length <= 0) {
            return;
        }
        mirror.write(bytes, offset, length);
        for (int index = 0; index < length; index++) {
            byte value = bytes[offset + index];
            if (value == (byte) '\n') {
                emitLine();
            } else {
                lineBuffer.write(value);
            }
        }
    }

    @Override
    public synchronized void flush() throws IOException {
        if (!closed) {
            mirror.flush();
        }
    }

    @Override
    public synchronized void close() throws IOException {
        if (closed) {
            return;
        }
        flushRemaining();
        closed = true;
        mirror.flush();
    }

    /** Emits a trailing line that did not end with a newline. */
    synchronized void flushRemaining() {
        if (lineBuffer.size() > 0) {
            emitLine();
        }
        try {
            mirror.flush();
        } catch (IOException ignored) {
            // The mirrored terminal stream is best-effort only.
        }
    }

    private void emitLine() {
        byte[] raw = lineBuffer.toByteArray();
        lineBuffer.reset();
        int length = raw.length;
        if (length > 0 && raw[length - 1] == (byte) '\r') {
            length--;
        }
        if (length == 0) {
            return;
        }
        String line = new String(raw, 0, length, StandardCharsets.UTF_8);
        try {
            lineConsumer.accept(line);
        } catch (RuntimeException ignored) {
            // Logging must never break the code that writes to stdout/stderr.
        }
    }
}
