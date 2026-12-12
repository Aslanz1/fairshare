package com.amirmahdi.fairshare;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Entry point.
 *
 * <pre>
 * java -jar target/fairshare.jar               interactive mode
 * java -jar target/fairshare.jar script.txt    run commands from a file
 * </pre>
 */
public final class Main {

    private Main() { }

    public static void main(String[] args) throws IOException {
        // Names like "Ayşe" or "Çağrı" should print correctly on any console, including Windows.
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        Shell shell = new Shell(out);
        if (args.length == 1) {
            try (BufferedReader reader = Files.newBufferedReader(Path.of(args[0]), StandardCharsets.UTF_8)) {
                shell.run(reader, false);
            }
        } else {
            shell.run(new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)), true);
        }
    }
}
