package io.github.r3tr0.elipse.ui;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Captures everything written to System.out/System.err by the launcher, downloaders and
 * helper services, forwarding each line to the UI console while keeping terminal output.
 */
final class ConsoleStreamCapture {

    private final PrintStream originalOut;
    private final PrintStream originalErr;
    private final LineForwardingOutputStream outForwarder;
    private final LineForwardingOutputStream errForwarder;
    private final PrintStream captureOut;
    private final PrintStream captureErr;
    private boolean installed;

    ConsoleStreamCapture(Consumer<String> lineConsumer) {
        this.originalOut = System.out;
        this.originalErr = System.err;
        this.outForwarder = new LineForwardingOutputStream(originalOut, lineConsumer);
        this.errForwarder = new LineForwardingOutputStream(originalErr, lineConsumer);
        this.captureOut = new PrintStream(outForwarder, true, StandardCharsets.UTF_8);
        this.captureErr = new PrintStream(errForwarder, true, StandardCharsets.UTF_8);
    }

    void install() {
        if (installed) {
            return;
        }
        System.setOut(captureOut);
        System.setErr(captureErr);
        installed = true;
    }

    void close() {
        captureOut.flush();
        captureErr.flush();
        if (installed) {
            System.setOut(originalOut);
            System.setErr(originalErr);
            installed = false;
        }
        outForwarder.flushRemaining();
        errForwarder.flushRemaining();
    }
}
