package fun.aloyenz.stfr.ai.workspace;

import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.net.*;
import java.util.*;
import java.util.jar.*;

/** Starts the packaged simulator without exposing its private JSON library to Forge. */
public final class WorkspaceMain {

    private WorkspaceMain() {
    }

    public static void main(String[] args) throws Exception {
        URL self = WorkspaceMain.class.getProtectionDomain().getCodeSource().getLocation();
        try (InputStream json = WorkspaceMain.class.getResourceAsStream("/META-INF/stfr/json.bin")) {
            if (json == null)
                throw new IOException("Missing embedded JSON library. Run the release JAR.");
            try (Loader loader = new Loader(self, json)) {
                loader.loadClass("fun.aloyenz.stfr.ai.workspace.Workspace").getMethod("run", String[].class)
                        .invoke(null, (Object) args);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof Exception)
                    throw (Exception) e.getCause();
                throw e;
            }
        }
    }

    private static final class Loader extends URLClassLoader {

        private final Map<String, byte[]> library = new HashMap<>();

        Loader(URL self, InputStream json) throws IOException {
            super(new URL[]{self}, ClassLoader.getSystemClassLoader().getParent());
            try (JarInputStream jar = new JarInputStream(json)) {
                for (JarEntry entry; (entry = jar.getNextJarEntry()) != null;) {
                    String path = entry.getName();
                    if (path.startsWith("com/google/gson/") && path.endsWith(".class"))
                        library.put(path.substring(0, path.length() - 6).replace('/', '.'), jar.readAllBytes());
                }
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = library.remove(name);
            return bytes == null ? super.findClass(name) : defineClass(name, bytes, 0, bytes.length);
        }
    }
}
