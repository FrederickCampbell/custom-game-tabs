package com.freddy.customgametabs;

/** Global rendering preference; never part of layout geometry or preset encoding. */
public enum SkinAppearance
{
    AUTO("Auto"), NATIVE("Native skin"), CUSTOM("Custom colors");

    private final String label;
    SkinAppearance(String label) { this.label = label; }
    @Override public String toString() { return label; }
}
