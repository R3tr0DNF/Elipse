package io.github.r3tr0.elipse;

import javafx.application.Application;
import io.github.r3tr0.elipse.app.ElipseApplication;
import io.github.r3tr0.elipse.ui.ElipseFxApplication;

import java.util.Arrays;


public class Main {
    public static void main(String[] args){
        if (Arrays.asList(args).contains("--cli")) {
            new ElipseApplication().start();
            return;
        }

        Application.launch(ElipseFxApplication.class, args);
    }
}
