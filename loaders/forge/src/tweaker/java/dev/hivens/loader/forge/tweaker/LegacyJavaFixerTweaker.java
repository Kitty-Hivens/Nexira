package dev.hivens.loader.forge.tweaker;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

import java.io.File;
import java.util.List;

/**
 * Brings LegacyJavaFixer into a start of the game, which stands in for the tweaker of FML that Java 8 stops on.
 *
 * It has to be made after that tweaker, and launchwrapper makes every tweaker of the command line before it runs the
 * first. So the command line names this one, and it adds LegacyJavaFixer behind what FML has just added.
 */
public final class LegacyJavaFixerTweaker implements ITweaker {
    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
    }

    @Override
    @SuppressWarnings("unchecked")
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        ((List<String>) Launch.blackboard.get("TweakClasses")).add("net.minecraftforge.lex.legacyjavafixer.LegacyJavaFixer");
    }

    /** The first tweaker names the class to start, and this is never the first. */
    @Override
    public String getLaunchTarget() {
        return "";
    }

    @Override
    public String[] getLaunchArguments() {
        return new String[0];
    }
}
