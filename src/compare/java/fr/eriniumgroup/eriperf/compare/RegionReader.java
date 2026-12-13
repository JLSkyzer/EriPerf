package fr.eriniumgroup.eriperf.compare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Lecture seule d'un dossier de fichiers région. La classe {@code RegionFile} du jeu n'est pas utilisée ici : elle
 * ouvre le fichier en écriture et le complète à la fermeture, et une comparaison ne doit rien changer aux mondes.
 */
final class RegionReader {
    private static final int SECTOR = 4096;
    private static final int EXTERNAL = 128;

    private final Path folder;

    RegionReader(Path folder) {
        this.folder = folder;
    }

    /** Le contenu du chunk, ou {@code null} s'il n'existe pas. */
    CompoundTag read(int x, int z) throws IOException {
        Path file = folder.resolve("r." + (x >> 5) + "." + (z >> 5) + ".mca");
        if (!Files.exists(file)) {
            return null;
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            if (channel.size() == 0) {
                return null;
            }
            int location = readFully(channel, 4L * ((x & 31) + (z & 31) * 32), 4).getInt();
            if (location == 0) {
                return null;
            }
            long start = (long) (location >>> 8) * SECTOR;
            ByteBuffer head = readFully(channel, start, 5);
            int length = head.getInt();
            int version = head.get() & 0xFF;
            byte[] data;
            if ((version & EXTERNAL) != 0) {
                version &= ~EXTERNAL;
                data = Files.readAllBytes(folder.resolve("c." + x + "." + z + ".mcc"));
            } else {
                if (length < 1 || length - 1 > (location & 0xFF) * SECTOR) {
                    throw new IOException("longueur de chunk invalide : " + length);
                }
                data = readFully(channel, start + 5, length - 1).array();
            }
            try (DataInputStream in = new DataInputStream(decompress(version, new ByteArrayInputStream(data)))) {
                return NbtIo.read(in);
            }
        }
    }

    private static InputStream decompress(int version, InputStream raw) throws IOException {
        return switch (version) {
            case 1 -> new GZIPInputStream(raw);
            case 2 -> new InflaterInputStream(raw);
            case 3 -> raw;
            default -> throw new IOException("compression inconnue : " + version);
        };
    }

    private static ByteBuffer readFully(FileChannel channel, long position, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, position + buffer.position()) < 0) {
                throw new IOException("fichier région tronqué");
            }
        }
        return buffer.flip();
    }
}
