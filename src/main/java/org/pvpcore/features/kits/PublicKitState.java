package org.pvpcore.features.kits;

/** Lifecycle of one configured public kit's contents. */
public enum PublicKitState {
    /** No load has been queued yet; contents are unknown. */
    UNLOADED,
    /** A load is in flight; do not treat the kit as missing. */
    LOADING,
    /** Contents were loaded from storage. */
    LOADED,
    /** A completed read found no stored contents. */
    MISSING,
    /** The read or decode failed; never behaves like MISSING. */
    FAILED
}
