package com.freddy.customgametabs;

import java.awt.Dimension;
import org.junit.Test;
import static org.junit.Assert.*;

public class InputViewportTest
{
    @Test public void sameLogicalAndDisplayDimensionsAreCompatible()
    {
        assertTrue(view(800,600,1200,720,true).sameAs(view(800,600,1200,720,true)));
    }

    @Test public void changedTransformIsNeverCompatible()
    {
        InputViewport first = view(800,600,1200,720,true);
        assertFalse(first.sameAs(view(800,600,1600,720,true)));
        assertFalse(first.sameAs(view(800,600,1200,900,true)));
        assertFalse(first.sameAs(view(801,600,1200,720,true)));
        assertFalse(first.sameAs(view(800,601,1200,720,true)));
        assertFalse(first.sameAs(view(800,600,1200,720,false)));
        assertFalse(first.sameAs(null));
    }

    @Test public void dimensionsAreCopiedAndInvalidSizesRejected()
    {
        Dimension mutable = new Dimension(800,600);
        InputViewport first = new InputViewport(mutable,mutable,false);
        mutable.width = 700;
        assertTrue(first.sameAs(view(800,600,800,600,false)));
        assertFalse(first.sameAs(new InputViewport(mutable,mutable,false)));
        assertFalse(view(0,600,0,600,false).sameAs(view(0,600,0,600,false)));
        assertFalse(new InputViewport(null,null,false).sameAs(new InputViewport(null,null,false)));
    }

    private static InputViewport view(int w,int h,int dw,int dh,boolean s)
    {
        return new InputViewport(new Dimension(w,h),new Dimension(dw,dh),s);
    }
}
