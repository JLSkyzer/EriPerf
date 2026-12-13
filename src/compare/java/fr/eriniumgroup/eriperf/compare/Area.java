package fr.eriniumgroup.eriperf.compare;

/** Rectangle de chunks comparé, bornes incluses. */
public record Area(int x0, int z0, int x1, int z1) {
    /** Garde-fou contre une faute de frappe (des coordonnées de blocs au lieu de chunks, par exemple). */
    private static final long MAX_CHUNKS = 1_000_000;

    public Area {
        if (x0 > x1 || z0 > z1) {
            throw new IllegalArgumentException("zone vide : il faut x0 <= x1 et z0 <= z1");
        }
        if (((long) x1 - x0 + 1) * ((long) z1 - z0 + 1) > MAX_CHUNKS) {
            throw new IllegalArgumentException("zone de plus de " + MAX_CHUNKS + " chunks (coordonnées de chunks, pas de blocs)");
        }
    }

    public static Area parse(String text) {
        String[] parts = text.split(",");
        if (parts.length != 4) {
            throw new IllegalArgumentException("zone attendue sous la forme x0,z0,x1,z1 : " + text);
        }
        try {
            return new Area(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("zone avec une coordonnée non entière : " + text);
        }
    }
}
