package io.github.stephenjoy98.pulse.touch;

import android.os.Bundle;

/** What the app asks of TouchService, which runs with ADB's rights in a process Shevery or Shizuku starts. */
interface ITouchReader {
    /** Called by Shizuku when the service is removed; the number is fixed by its API. */
    void destroy() = 16777114;

    /** Clears the counts and starts reading. Sizes are of the screen held upright. Returns an error, or null. */
    String start(int widthPx, int heightPx, float density, float dpi) = 1;

    void stop() = 2;

    /** The counts so far; keys are in TouchReader. */
    Bundle snapshot() = 3;
}
