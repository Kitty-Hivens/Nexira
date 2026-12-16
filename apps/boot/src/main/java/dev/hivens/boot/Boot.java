package dev.hivens.boot;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Starts a launcher it knows nothing of: reads which module is the application and hands control to it. It draws
 * nothing, answers nothing and owns no setting.
 *
 * The modules are on the class path already, named in order by the manifest of the jar this class lies in. One loader
 * takes them all, contracts and providers alike, so a contract looking for its provider finds one wherever it lies. It
 * is the JVM's own loader and not one made here: the JVM keeps ready only the classes of its own loaders in an archive,
 * and without one the first visit to a page takes half as long again. In Java and on the JDK alone, since there is no
 * library to bring in beside the modules'.
 */
public final class Boot {
    private Boot() {}

    /** The assembly's folder comes first, with {@code boot.conf} in it, and the rest is the application's. */
    public static void main(String[] args) throws Throwable {
        if (args.length == 0) throw fault("the folder of an assembly has to be named");
        Properties conf = new Properties();
        try (var in = Files.newBufferedReader(Path.of(args[0]).resolve("boot.conf"))) {
            conf.load(in);
        }
        String application = conf.getProperty("application");
        if (application == null) throw fault("boot.conf names no application");

        Class<?> main;
        try {
            main = Class.forName(application);
        } catch (ClassNotFoundException e) {
            throw fault("no module brought the application " + application);
        }
        try {
            main.getMethod("main", String[].class).invoke(null, (Object) List.of(args).subList(1, args.length).toArray(String[]::new));
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static IllegalStateException fault(String why) {
        return new IllegalStateException("The launcher cannot start: " + why);
    }
}
