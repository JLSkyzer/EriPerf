package fr.eriniumgroup.eriperf.compare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {
    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(String... args) {
        return Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String world(String name, String block) throws IOException {
        return TestWorld.standard(dir.resolve(name),
                chunks -> chunks.forEach(c -> c.status("minecraft:carvers").block(0, block))).root.toString();
    }

    private String[] carvers(String reference, String candidate) {
        return new String[]{"--snapshot", "CARVERS", "--dimension", "minecraft:overworld", "--area", "-1,0,0,0",
                "--ref", reference, "--candidate", candidate};
    }

    @Test
    void conformCandidateExitsZero() throws IOException {
        int code = run(carvers(world("r", "minecraft:stone"), world("c", "minecraft:stone")));

        assertEquals(0, code, err.toString(StandardCharsets.UTF_8));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("CONFORME"));
    }

    @Test
    void differentCandidateExitsOneAndSaysWhere() throws IOException {
        int code = run(carvers(world("r", "minecraft:stone"), world("c", "minecraft:dirt")));

        String text = out.toString(StandardCharsets.UTF_8);
        assertEquals(1, code);
        assertTrue(text.contains("ÉCHEC"), text);
        assertTrue(text.contains("2 chunk(s), 2 bloc(s)"), text);
        assertTrue(text.contains("(-1,0)"), text);
    }

    @Test
    void misuseExitsTwo() throws IOException {
        String reference = world("r", "minecraft:stone");
        String candidate = world("c", "minecraft:stone");

        assertEquals(2, run());
        assertEquals(2, run("--inconnu", "x"));
        assertEquals(2, run("--snapshot"));
        assertEquals(2, run("--snapshot", "FULL", "--dimension", "minecraft:overworld", "--area", "-1,0,0,0",
                "--ref", reference, "--candidate", candidate));
        assertEquals(2, run("--snapshot", "CARVERS", "--dimension", "minecraft:overworld", "--area", "0,0,-1,0",
                "--ref", reference, "--candidate", candidate));
        assertEquals(2, run("--snapshot", "AUTRE", "--dimension", "minecraft:overworld", "--area", "-1,0,0,0",
                "--ref", reference, "--candidate", candidate));
        assertEquals(2, run("--snapshot", "CARVERS", "--area", "-1,0,0,0", "--ref", reference,
                "--candidate", candidate));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("--snapshot"));
    }
}
