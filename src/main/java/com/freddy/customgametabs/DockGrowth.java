package com.freddy.customgametabs;

/** Direction of the dock's row-major layout. Only tab navigation is affected. */
public enum DockGrowth
{
    RIGHT_DOWN("Right / down", false, false),
    LEFT_DOWN("Left / down", true, false),
    RIGHT_UP("Right / up", false, true),
    LEFT_UP("Left / up", true, true);

    private final String label;
    private final boolean reverseX;
    private final boolean reverseY;

    DockGrowth(String label, boolean reverseX, boolean reverseY)
    {
        this.label = label;
        this.reverseX = reverseX;
        this.reverseY = reverseY;
    }

    static DockGrowth orDefault(DockGrowth growth)
    {
        return growth == null ? RIGHT_DOWN : growth;
    }

    int column(int position, int columns)
    {
        final int column = position % columns;
        return reverseX ? columns - 1 - column : column;
    }

    int row(int position, int columns, int rows)
    {
        final int row = position / columns;
        return reverseY ? rows - 1 - row : row;
    }

    @Override public String toString() { return label; }
}
