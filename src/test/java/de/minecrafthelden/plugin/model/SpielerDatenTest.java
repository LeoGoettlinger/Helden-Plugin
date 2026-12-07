package de.minecrafthelden.plugin.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpielerDatenTest {

    @Test
    void heartsStayWithinTheConfiguredMaximum() {
        SpielerDaten data = new SpielerDaten("Test", 3, 2);

        data.setMaxHerzen(5);
        data.setHerzen(5);
        assertEquals(5, data.getHerzen());

        data.setMaxHerzen(2);
        assertEquals(2, data.getHerzen(), "Lowering the maximum must clamp current hearts too");
        data.setHerzen(Integer.MAX_VALUE);
        assertEquals(2, data.getHerzen());
        data.setHerzen(-1);
        assertEquals(0, data.getHerzen());
    }

    @Test
    void losingTheLastHeartEntersLinkedHeartOnlyOnce() {
        SpielerDaten data = new SpielerDaten("Test", 1, 2);

        assertTrue(data.verlierHerz());
        assertEquals(0, data.getHerzen());
        assertTrue(data.isAufLinkedHeart());

        assertFalse(data.verlierHerz());
        assertEquals(0, data.getHerzen());
    }

    @Test
    void constructorAndSetterClampDuelCountToZero() {
        SpielerDaten data = new SpielerDaten("Test", -3, -2);

        assertEquals(0, data.getHerzen());
        assertEquals(0, data.getMaxHerzen());
        assertEquals(0, data.getDuelAnzahl());

        data.setDuelAnzahl(-1);
        assertEquals(0, data.getDuelAnzahl());
    }
}
