package com.freddy.customgametabs;

import java.awt.Dimension;
import java.awt.geom.Rectangle2D;

/** Immutable local geometry: user layout and the viewport are deliberately independent. */
final class DockGeometry
{
    final int count, columns, rows, gap;
    final double buttonSize, padding, width, height;
    final DockGrowth growth;

    DockGeometry(int count, int columns, double buttonSize, int gap, double padding, DockGrowth growth)
    {
        this.count = Math.max(0, count);
        this.columns = Math.max(1, Math.min(columns, Math.max(1, count)));
        this.rows = (this.count + this.columns - 1) / this.columns;
        this.buttonSize = buttonSize;
        this.gap = gap;
        this.padding = padding;
        this.growth = DockGrowth.orDefault(growth);
        width = this.columns * buttonSize + Math.max(0, this.columns - 1) * gap + padding * 2;
        height = rows * buttonSize + Math.max(0, rows - 1) * gap + padding * 2;
    }

    Rectangle2D.Double cell(int i)
    {
        return new Rectangle2D.Double(padding + growth.column(i, columns) * (buttonSize + gap),
            padding + growth.row(i, columns, rows) * (buttonSize + gap), buttonSize, buttonSize);
    }

    Dimension size()
    {
        return new Dimension(Math.max(1, (int) Math.ceil(width)), Math.max(1, (int) Math.ceil(height)));
    }

    boolean matches(int count, int columns, double buttonSize, int gap, double padding, DockGrowth growth)
    {
        return this.count == count && this.columns == columns && this.buttonSize == buttonSize
            && this.gap == gap && this.padding == padding && this.growth == DockGrowth.orDefault(growth);
    }
}
