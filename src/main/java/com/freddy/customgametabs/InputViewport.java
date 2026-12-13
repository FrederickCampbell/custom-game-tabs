package com.freddy.customgametabs;

import java.awt.Dimension;

/** Immutable signature of the transform already performed by RuneLite.
 * Never translates input or retains mutable AWT dimensions. */
final class InputViewport
{
    private final int logicalWidth, logicalHeight, displayWidth, displayHeight;
    private final boolean stretched;

    InputViewport(Dimension logical, Dimension display, boolean stretched)
    {
        logicalWidth = logical == null ? 0 : logical.width;
        logicalHeight = logical == null ? 0 : logical.height;
        displayWidth = display == null ? 0 : display.width;
        displayHeight = display == null ? 0 : display.height;
        this.stretched = stretched;
    }

    boolean sameAs(InputViewport other)
    {
        return other != null && logicalWidth > 0 && logicalHeight > 0
            && displayWidth > 0 && displayHeight > 0
            && logicalWidth == other.logicalWidth && logicalHeight == other.logicalHeight
            && displayWidth == other.displayWidth && displayHeight == other.displayHeight
            && stretched == other.stretched;
    }
}
