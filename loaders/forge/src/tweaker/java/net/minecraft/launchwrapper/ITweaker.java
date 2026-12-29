package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/** What launchwrapper asks of a tweaker, declared to compile against. The game brings the real one. */
public interface ITweaker {
    void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile);

    void injectIntoClassLoader(LaunchClassLoader classLoader);

    String getLaunchTarget();

    String[] getLaunchArguments();
}
