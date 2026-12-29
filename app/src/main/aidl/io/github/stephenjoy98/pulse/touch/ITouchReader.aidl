package io.github.stephenjoy98.pulse.touch;

import android.os.Bundle;

/** What the app asks of TouchService, which runs with ADB's rights in a process Shevery or Shizuku starts. */
interface ITouchReader {
    /** Called by Shizuku when the service is removed; the number is fixed by its API. */
    void destroy() = 16777114;

    /** Starts reading, or goes on if it is. Sizes are of the screen held upright. Returns an error, or null. */
    String start(int widthPx, int heightPx, float density, float dpi) = 1;

    void stop() = 2;

    /** How it's going; keys are in TouchReader. */
    Bundle status() = 3;

    /** The next totals to store (a Batch), or null. The same ones again until taken() confirms them. */
    byte[] take() = 4;

    void taken(long id) = 5;

    /** Gives the app Android's usage access, for screen time and unlocks. */
    void allowUsageAccess(String packageName) = 6;

    /** Whether to count letters (not until this is called), and the apps to leave out, as letters come without their app. */
    void letters(boolean count, in String[] leaveOut) = 7;

    /** Turns on an accessibility service (Basic mode), as Android's own settings page would. Others stay as they are. */
    void allowAccessibility(String component) = 8;
}
