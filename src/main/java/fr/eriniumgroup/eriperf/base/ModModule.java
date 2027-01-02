package fr.eriniumgroup.eriperf.base;

/** The parts of the mod that can be turned on or off; those ported from C2ME keep the name they have there. */
public enum ModModule {
    BASE("base", "base"), SERVER_UTILS("server-utils", "serverutils"), OPTS_MATH("opts-math", "optsmath"),
    OPTS_WORLDGEN_GENERAL("opts-worldgen-general", "optsworldgengeneral"),
    OPTS_WORLDGEN_VANILLA("opts-worldgen-vanilla", "optsworldgenvanilla"), OPTS_ALLOCS("opts-allocs", "optsallocs"),
    FIXES_CHUNKIO_THREADING_ISSUES("fixes-chunkio-threading-issues", "fixeschunkiothreadingissues"),
    FIXES_GENERAL_THREADING_ISSUES("fixes-general-threading-issues", "fixesgeneralthreadingissues"),
    FIXES_WORLDGEN_THREADING_ISSUES("fixes-worldgen-threading-issues", "fixesworldgenthreadingissues"),
    FIXES_WORLDGEN_VANILLA_BUGS("fixes-worldgen-vanilla-bugs", "fixesworldgenvanillabugs"),
    REWRITES_CHUNKIO("rewrites-chunkio", "rewriteschunkio"), OPTS_CHUNKIO("opts-chunkio", "optschunkio"),
    THREADING_CHUNKIO("threading-chunkio", "threadingchunkio"),
    THREADING_WORLDGEN("threading-worldgen", "threadingworldgen"),
    THREADING_LIGHTING("threading-lighting", "threadinglighting"),
    OPTS_SCHEDULING("opts-scheduling", "optsscheduling"),
    OPTS_CHUNK_ACCESS("opts-chunk-access", "optschunkaccess"),
    NOTICKVD("notickvd", "notickvd"), CLIENT_UNCAPVD("client-uncapvd", "clientuncapvd"),
    REWRITES_CHUNK_SERIALIZER("rewrites-chunk-serializer", "rewriteschunkserializer"),
    OPTS_ENTITIES("opts-entities", "optsentities"), OPTS_TICKING("opts-ticking", "optsticking"),
    CLIENT_RENDERING("client-rendering", "clientrendering");

    public final String id;
    /** Config section and mixin sub-package. */
    public final String key;

    ModModule(String id, String key) {
        this.id = id;
        this.key = key;
    }

    public static ModModule ofMixin(String mixinClassName) {
        for (ModModule module : values()) {
            if (mixinClassName.contains(".mixin." + module.key + ".")) {
                return module;
            }
        }
        throw new IllegalStateException("Mixin outside every module: " + mixinClassName);
    }
}
