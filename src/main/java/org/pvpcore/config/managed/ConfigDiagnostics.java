package org.pvpcore.config.managed;

import java.util.ArrayList;
import java.util.List;

/** Collects non-fatal problems found while decoding one file. Never throws. */
public final class ConfigDiagnostics {

    private final List<String> warnings = new ArrayList<>();

    public void warn(String path, String message) {
        warnings.add(path + " " + message);
    }

    /** Records a message that already carries its own path prefix. */
    public void warn(String message) {
        warnings.add(message);
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }
}
