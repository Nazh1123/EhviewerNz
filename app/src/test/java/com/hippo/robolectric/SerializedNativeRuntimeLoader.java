package com.hippo.robolectric;

import com.google.common.io.Resources;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import javax.annotation.Priority;
import org.robolectric.nativeruntime.DefaultNativeRuntimeLoader;

/**
 * Loads Robolectric's native runtime one sandbox at a time.
 *
 * <p>Every sandbox has its own copy of {@link DefaultNativeRuntimeLoader}, so its lock only covers
 * one sandbox. While copying fonts it opens a zip FileSystem on the shared runtime jar, and the JDK
 * allows only one per jar. A native SQLite open on a background thread that outlives a test (for
 * example a coroutine in a LEGACY graphics sandbox) can still be copying when a NATIVE graphics
 * sandbox initializes Typeface on its main thread, and that load then fails with
 * FileSystemAlreadyExistsException. Interned strings are shared by all class loaders, so this lock
 * serializes the loads across sandboxes.
 */
@Priority(0)
public final class SerializedNativeRuntimeLoader extends DefaultNativeRuntimeLoader {
    private static final Object JVM_WIDE_LOCK =
            "com.hippo.robolectric.SerializedNativeRuntimeLoader".intern();

    /** Per sandbox, like this class. Set only after the load finished, unlike {@code loaded}. */
    private static volatile boolean ready;

    @Override
    public void ensureLoaded() {
        if (ready) {
            return;
        }
        synchronized (JVM_WIDE_LOCK) {
            if (!loaded.get()) {
                closeLeakedRuntimeJarFileSystem();
            }
            super.ensureLoaded();
            ready = true;
        }
    }

    /**
     * A load that failed part way (an interrupted copy, say) never closes the FileSystem it
     * opened, and every later sandbox would then fail. Nobody else can be using it under the lock.
     */
    private static void closeLeakedRuntimeJarFileSystem() {
        URI fonts;
        try {
            fonts = Resources.getResource("fonts/").toURI();
        } catch (Exception e) {
            return;
        }
        if (!"jar".equals(fonts.getScheme())) {
            return;
        }
        try {
            FileSystem leaked = FileSystems.getFileSystem(fonts);
            leaked.close();
        } catch (FileSystemNotFoundException ignored) {
        } catch (Exception e) {
            throw new AssertionError("Could not close the leaked native runtime FileSystem", e);
        }
    }
}
