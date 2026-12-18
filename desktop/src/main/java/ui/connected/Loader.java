package ui.connected;

import com.google.gson.*;

/** Paged record-loading callback. */
@FunctionalInterface
interface Loader {
    JsonArray load(int offset) throws Exception;
}
