package dev.dsmnh.horizon.fix.randomthings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.minecraft.tileentity.TileEntity;

import org.junit.Test;

public class RandomThingsRenderGuardTest {

    public static class TileWithFacing extends TileEntity {
        public Object facing;
    }

    public static class TileWithoutFacing extends TileEntity {
    }

    @Test
    public void missingTileEntityIsRejected() {
        assertFalse(RandomThingsRenderGuard.hasUsableFacing(null));
    }

    @Test
    public void nullFacingIsRejected() {
        TileWithFacing tile = new TileWithFacing();
        assertFalse(RandomThingsRenderGuard.hasUsableFacing(tile));
        tile.facing = new Object();
        assertTrue(RandomThingsRenderGuard.hasUsableFacing(tile));
    }

    @Test
    public void tileWithoutFacingFieldIsRejected() {
        assertFalse(RandomThingsRenderGuard.hasUsableFacing(new TileWithoutFacing()));
    }

    @Test
    public void resultIsCachedAcrossDifferentTileClasses() {
        TileWithFacing first = new TileWithFacing();
        first.facing = new Object();
        assertTrue(RandomThingsRenderGuard.hasUsableFacing(first));
        assertFalse(RandomThingsRenderGuard.hasUsableFacing(new TileWithoutFacing()));
        assertTrue(RandomThingsRenderGuard.hasUsableFacing(first));
    }
}
