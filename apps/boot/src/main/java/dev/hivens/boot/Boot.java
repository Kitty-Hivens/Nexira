package dev.hivens.boot;

import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Starts a launcher it knows nothing of: reads which modules there are, loads them, and hands control to the one that is
 * the application. It draws nothing, answers nothing and owns no setting.
 *
 * One loader takes every module, contracts and providers alike, so a contract looking for its provider in its own loader
 * finds one wherever it lies. The loader's parent is the platform's and not this class's own, so nothing here is seen by
 * a module. In Java and on the JDK alone for the same reason: there is no library to bring in beside the modules'.
 */
public final class Boot {
    private Boot() {}

    /** The assembly's folder comes first, with {@code boot.conf} in it, and the rest is the application's. */
    public static void main(String[] args) throws Throwable {
        if (args.length == 0) throw fault("the folder of an assembly has to be named");
        Path home = Path.of(args[0]);
        Properties conf = new Properties();
        try (var in = Files.newBufferedReader(home.resolve("boot.conf"))) {
            conf.load(in);
        }
        String application = conf.getProperty("application");
        if (application == null) throw fault("boot.conf names no application");

        var loader = new URLClassLoader("modules", modules(home, conf.getProperty("modules", "modules")), ClassLoader.getPlatformClassLoader());
        Thread.currentThread().setContextClassLoader(loader);
        Class<?> main;
        try {
            main = loader.loadClass(application);
        } catch (ClassNotFoundException e) {
            throw fault("no module brought the application " + application);
        }
        try {
            main.getMethod("main", String[].class).invoke(null, (Object) List.of(args).subList(1, args.length).toArray(String[]::new));
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** The jars of every folder in {@code folders}, named with commas between and relative to {@code home}, in the order of their names. */
    private static URL[] modules(Path home, String folders) throws Exception {
        List<URL> found = new ArrayList<>();
        for (String folder : folders.split(",")) {
            Path path = home.resolve(folder.strip());
            if (!Files.isDirectory(path)) continue;
            try (var jars = Files.list(path)) {
                for (Path jar : jars.filter(p -> p.toString().endsWith(".jar")).sorted().toList()) found.add(address(jar));
            }
        }
        return found.toArray(URL[]::new);
    }

    private static URL address(Path jar) throws MalformedURLException {
        return jar.toUri().toURL();
    }

    private static IllegalStateException fault(String why) {
        return new IllegalStateException("The launcher cannot start: " + why);
    }
}
