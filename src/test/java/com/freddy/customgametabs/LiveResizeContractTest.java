package com.freddy.customgametabs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class LiveResizeContractTest
{
    @Test
    public void postClientTickDetectsLiveCanvasResize() throws IOException
    {
        final String source = pluginSource();
        final int tick = source.indexOf("public void onPostClientTick(PostClientTick event)");
        final int resizeCall = source.indexOf("handleCanvasResize();", tick);

        assertTrue("PostClientTick handler missing", tick >= 0);
        assertTrue("live canvas resize must be handled before normal geometry refresh", resizeCall > tick);
    }

    @Test
    public void resizeRestoresFromCanonicalWorkingSnapshotInsteadOfClampedLiveBounds() throws IOException
    {
        final String source = pluginSource();
        final int method = source.indexOf("private void handleCanvasResize()");
        final int next = source.indexOf("private Map<Integer, Point> resolveLocations", method);
        final String body = source.substring(method, next);

        assertTrue("handleCanvasResize missing", method >= 0);
        assertTrue(body.contains("activityLayoutStore.loadWorking()"));
        assertTrue(body.contains("working.resolveLocations("));
        assertTrue(body.contains("applyLocations(resolved);"));
        assertTrue(
            "resize path must not rebuild from independently clamped rendered bounds",
            !body.contains("currentFreeformLocations()")
        );
    }

    @Test
    public void applyingResolvedLocationsDoesNotClampTabsIndividually() throws IOException
    {
        final String source = pluginSource();
        final int method = source.indexOf("private void applyLocations(Map<Integer, Point> locations)");
        final int next = source.indexOf("private void placeOverlay", method);
        final String body = source.substring(method, next);

        assertTrue("applyLocations missing", method >= 0);
        assertTrue(body.contains("placeResolvedOverlay(overlay, location);"));
        assertTrue(
            "resolved rigid components must not be individually clamped",
            !body.contains("clampTabLocation(location)")
        );
    }

    @Test
    public void temporaryPlacementDoesNotWriteOverlayConfiguration() throws IOException
    {
        final String source = pluginSource();
        final int start = source.indexOf("private void placeResolvedOverlay(");
        final int end = source.indexOf("private void placeOverlay(", start);
        final String body = source.substring(start, end);
        assertTrue(body.contains("setPreferredLocation"));
        assertTrue(!body.contains("saveOverlay("));
        assertTrue(!body.contains("resetOverlay("));
        final int resize = source.indexOf("private void handleCanvasResize()");
        final int next = source.indexOf("private Map<Integer, Point> resolveLocations", resize);
        assertTrue(!source.substring(resize, next).contains("saveWorkingSnapshot("));
    }

    @Test
    public void savedDrawerHandleIsNotReinterpretedAsADefault() throws IOException
    {
        final String source = pluginSource();
        final int start = source.indexOf("private Point resolveDrawerHandle(ActivityLayoutSnapshot snapshot)");
        final int end = source.indexOf("private void applyLocations", start);
        final String body = source.substring(start, end);
        assertTrue(body.contains("return snapshot.resolveDrawerHandle("));
        assertTrue(!body.contains("defaultFreeformDrawerHandle("));
    }

    private static String pluginSource() throws IOException
    {
        return Files.readString(Path.of(
            "src", "main", "java", "com", "freddy", "customgametabs", "CustomGameTabsPlugin.java"
        ));
    }
}
