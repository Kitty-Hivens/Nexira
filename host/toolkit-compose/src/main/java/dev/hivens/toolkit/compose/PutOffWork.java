package dev.hivens.toolkit.compose;

import androidx.compose.ui.node.LayoutNode;
import androidx.compose.ui.node.Owner;
import androidx.compose.ui.semantics.SemanticsOwner;
import androidx.compose.ui.spatial.ExecuteDelayed;
import androidx.compose.ui.spatial.RectManager;
import java.lang.reflect.Field;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/**
 * Makes a tree of Compose's run what it puts off where the toolkit says, rather than on the AWT event thread.
 *
 * <p>Compose keeps where every node is in one list and tidies it after a frame, and also sixteen milliseconds after a
 * node moved, in case no frame comes. On a desktop that second time is the AWT event thread, whatever thread the tree
 * is laid out on. A layout longer than that is then writing into the list while another thread closes the gaps in it,
 * a node just written is lost, and the next time it is placed the interface goes down with "LayoutNode N not found in
 * RectList". That is why it took an interface drawn for the first time, where a layout is at its longest.
 *
 * <p>In Java because these types are internal to Compose's own module, which is a rule of Kotlin's and not of the
 * class file. A Compose that moves one of them breaks the build here. The field alone is reached by name, since it is
 * private and nothing sets it from outside, and a Compose that renames it fails at the first window and in the test
 * that asks which thread the work came back on.
 */
final class PutOffWork {

    private PutOffWork() {}

    /** Runs a piece of work later, and hands back what calls it off. */
    interface Runner {
        Runnable putOff(long delayMillis, Runnable work);
    }

    static void runIn(SemanticsOwner tree, Runner runner) {
        LayoutNode root = (LayoutNode) tree.getUnmergedRootSemanticsNode().getLayoutInfo();
        Owner owner = root.getOwner$org_jetbrains_compose_ui_ui();
        if (owner == null) throw new IllegalStateException("a tree was handed over before its root was attached");
        RectManager rects = owner.getRectManager();
        // Attaching the root has already put something off, and it was put off the old way.
        rects.removeScheduledCallback();
        try {
            Field field = RectManager.class.getDeclaredField("executeDelayed");
            field.setAccessible(true);
            field.set(rects, new Through(runner));
        } catch (ReflectiveOperationException moved) {
            throw new IllegalStateException("this Compose keeps its put off work somewhere else, see PutOffWork", moved);
        }
    }

    private record Through(Runner runner) implements ExecuteDelayed {
        @Override
        public Object executeDelayed(long delayMillis, Function0<Unit> block) {
            return runner.putOff(delayMillis, block::invoke);
        }

        @Override
        public void removeDelayedExecution(Object token) {
            ((Runnable) token).run();
        }
    }
}
