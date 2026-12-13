package com.freddy.customgametabs;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class LayoutTransferTest
{
    private static final String V1 = "1|800|600|0,100,200;1,144,200";
    private static final String V2 = "2|1000|800|FREEFORM|4|0,1,2,3,4,5,6,7,8,9,10,11,12,13|MMMMMMMMMMMMMM|true|UP|false|true|777,222|true|0,1|0,100,200;1,144,200";
    private static final String V3 = "3" + V2.substring(1) + "|100,2,45,100,100,75,false,-1,-2,-3,-4";
    private static final String V4 = "4" + V3.substring(1) + ",LEFT_UP";

    @Test public void allHistoricalVersionsRoundTripWithoutChangingPlacementSemantics()
    {
        for (String snapshot : List.of(V1, V2, V3, V4))
        {
            LayoutTransfer original = new LayoutTransfer(false, List.of(new LayoutTransfer.Entry(8, "Bossing | π", snapshot)));
            LayoutTransfer decoded = LayoutTransfer.decode("  " + original.encode() + "\n");
            assertFalse(decoded.all);
            assertEquals(8, decoded.entries.get(0).slot);
            assertEquals("Bossing | π", decoded.entries.get(0).name);
            assertEquals(snapshot, decoded.entries.get(0).snapshot);
            assertEquals(original.encode(), decoded.encode());
        }
    }

    @Test public void eightSlotsAndEmptyEntriesRoundTrip()
    {
        List<LayoutTransfer.Entry> entries = new ArrayList<>();
        for (int i = 1; i <= 8; i++) entries.add(new LayoutTransfer.Entry(i, "Layout " + i, i % 2 == 0 ? V4 : null));
        LayoutTransfer transfer = LayoutTransfer.decode(new LayoutTransfer(true, entries).encode());
        assertTrue(transfer.all);
        assertEquals(8, transfer.entries.size());
        for (int i = 1; i <= 8; i++)
        {
            assertEquals(i, transfer.entries.get(i - 1).slot);
            assertEquals(i % 2 == 0 ? V4 : null, transfer.entries.get(i - 1).snapshot);
        }
    }

    @Test public void invalidTransfersFailBeforeAnyPersistence()
    {
        reject(() -> LayoutTransfer.decode("CGT-CLASSIC-2:abc"));
        reject(() -> LayoutTransfer.decode("CGT-CLASSIC-1:!!!"));
        reject(() -> LayoutTransfer.decode("x".repeat(65537)));
        reject(() -> new LayoutTransfer.Entry(0, "Bad", V1));
        reject(() -> new LayoutTransfer.Entry(1, "Bad", "1|800|600|0,100,100;0,200,200"));
        reject(() -> new LayoutTransfer.Entry(1, "Bad", "1|800|600|0,2147483647,100"));
        reject(() -> new LayoutTransfer.Entry(1, "Bad", "1|0|600|0,100,100"));
        reject(() -> new LayoutTransfer.Entry(1, "Bad", V2.replace("MMMMMMMMMMMMMM", "XYZ")));
        reject(() -> new LayoutTransfer.Entry(1, "Bad", V3.replace("100,2,45", "999,2,45")));
        reject(() -> new LayoutTransfer(false, List.of(new LayoutTransfer.Entry(1, "Empty", null))));
        reject(() -> new LayoutTransfer(true, List.of(new LayoutTransfer.Entry(1, "Partial", V1))));
        List<LayoutTransfer.Entry> duplicate = new ArrayList<>();
        for (int i = 1; i <= 8; i++) duplicate.add(new LayoutTransfer.Entry(1, "Duplicate", V1));
        reject(() -> new LayoutTransfer(true, duplicate));
    }

    private static void reject(Runnable action)
    {
        try { action.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid transfer was accepted");
    }
}
