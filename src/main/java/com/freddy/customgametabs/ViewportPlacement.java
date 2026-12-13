package com.freddy.customgametabs;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

/** Logical-canvas placement only. Never changes dimensions, wraps or writes preferences. */
final class ViewportPlacement
{
    enum Anchor { START, CENTER, END }

    private ViewportPlacement() { }

    static Anchor inferAnchor(int origin, int extent, int viewport)
    {
        double center = origin + extent / 2.0;
        if (center > viewport * 0.55) return Anchor.END;
        if (center >= viewport * 0.45) return Anchor.CENTER;
        return Anchor.START;
    }

    static int resolveAxis(int original, int extent, int oldViewport, int newViewport, Anchor anchor)
    {
        int delta = newViewport - oldViewport;
        int desired = original + (anchor == Anchor.END ? delta : anchor == Anchor.CENTER ? newViewport / 2 - oldViewport / 2 : 0);
        return fitAxis(desired, extent, newViewport, anchor);
    }

    static int fitAxis(int desired, int extent, int viewport, Anchor anchor)
    {
        int available = viewport - extent;
        // When fitting is mathematically impossible, keep the selected edge and rigid shape.
        return available < 0
            ? (anchor == Anchor.END ? available : anchor == Anchor.CENTER ? available / 2 : 0)
            : Math.max(0, Math.min(desired, available));
    }

    /** Extend native per-overlay clamp only when an intentionally rigid component cannot fit.
     * Rendering is clipped to the actual viewport and input uses the same viewport. */
    static Rectangle rigidParent(Dimension canvas, Point location, int width, int height)
    {
        if (canvas == null || location == null || canvas.width <= 0 || canvas.height <= 0)
        {
            return null;
        }
        if (location.x >= 0 && location.y >= 0 && location.x + width <= canvas.width
            && location.y + height <= canvas.height)
        {
            return null;
        }
        return new Rectangle(0, 0, canvas.width, canvas.height).union(
            new Rectangle(location.x, location.y, width, height));
    }
}
