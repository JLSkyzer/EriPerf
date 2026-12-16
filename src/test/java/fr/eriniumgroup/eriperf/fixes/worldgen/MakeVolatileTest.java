package fr.eriniumgroup.eriperf.fixes.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

class MakeVolatileTest {
    private static final String CORRIDOR =
            "net/minecraft/world/level/levelgen/structure/structures/MineshaftPieces$MineShaftCorridor";

    private static ClassNode corridor(String flagName) {
        ClassNode node = new ClassNode();
        node.name = CORRIDOR;
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, flagName, "Z", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "hasRails", "Z", null, null));
        return node;
    }

    private static boolean isVolatile(ClassNode node, String field) {
        return node.fields.stream().filter(f -> f.name.equals(field)).findFirst().orElseThrow().access
                != (node.fields.stream().filter(f -> f.name.equals(field)).findFirst().orElseThrow().access
                & ~Opcodes.ACC_VOLATILE);
    }

    @Test
    void makesTheListedFieldVolatileAndNothingElse() {
        ClassNode node = corridor("hasPlacedSpider");
        assertTrue(MakeVolatile.transform(node));
        assertTrue(isVolatile(node, "hasPlacedSpider"));
        assertFalse(isVolatile(node, "hasRails"));
    }

    @Test
    void findsTheFieldUnderTheNameItHasInTheShippedGame() {
        ClassNode node = corridor("f_227728_");
        assertTrue(MakeVolatile.transform(node));
        assertTrue(isVolatile(node, "f_227728_"));
        assertFalse(isVolatile(node, "hasRails"));
    }

    @Test
    void doesNotMatchAFieldWithAnotherDescriptor() {
        ClassNode node = new ClassNode();
        node.name = CORRIDOR;
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "hasPlacedSpider", "I", null, null));
        assertFalse(MakeVolatile.transform(node));
        assertFalse(isVolatile(node, "hasPlacedSpider"));
    }

    @Test
    void leavesAnUnlistedClassAlone() {
        ClassNode node = new ClassNode();
        node.name = "net/minecraft/world/level/Level";
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "hasPlacedSpider", "Z", null, null));
        assertFalse(MakeVolatile.transform(node));
        assertFalse(isVolatile(node, "hasPlacedSpider"));
    }

    @Test
    void isIdempotent() {
        ClassNode node = corridor("hasPlacedSpider");
        MakeVolatile.transform(node);
        int once = node.fields.get(0).access;
        MakeVolatile.transform(node);
        assertEquals(once, node.fields.get(0).access);
    }

    @Test
    void everyTargetNamesAClassOfTheGame() {
        // A wrong class name would silently do nothing in the game: the names are checked against the game's own jar.
        for (String name : MakeVolatile.targetClasses()) {
            try {
                Class.forName(name.replace('/', '.'), false, MakeVolatileTest.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new AssertionError("Unknown class " + name, e);
            }
        }
    }

    @Test
    void everyListedFieldExistsInTheGame() throws Exception {
        for (String name : MakeVolatile.targetClasses()) {
            Class<?> type = Class.forName(name.replace('/', '.'), false, MakeVolatileTest.class.getClassLoader());
            for (String entry : MakeVolatile.fieldsOf(name)) {
                String field = entry.substring(0, entry.indexOf('='));
                type.getDeclaredField(field);
            }
        }
    }

    @Test
    void namesTheFieldItChanged() {
        assertEquals(java.util.List.of("MineshaftPieces$MineShaftCorridor.f_227728_"), MakeVolatile.makeVolatile(corridor("f_227728_")));
        assertEquals(java.util.List.of(), MakeVolatile.makeVolatile(corridor("hasRails")));
    }
}
