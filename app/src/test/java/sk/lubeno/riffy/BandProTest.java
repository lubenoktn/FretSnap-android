package sk.lubeno.riffy;

import org.junit.Test;
import static org.junit.Assert.*;

public class BandProTest {
    private Drums.Sequencer player(int index) {
        BandPro.Preset p = BandPro.ALL[index];
        Backing b = new Backing(p.key, Backing.decode(p.progression), 1, true, true);
        b.pro = new BandPro(index, b);
        b.levels = new float[]{.85f,.85f,.75f,.65f,.75f,.55f};
        b.feel[3] = p.swing / 100f;
        BandPro.prepare(b);
        Drums.Sequencer s = new Drums.Sequencer(DrumsTest.kit());
        s.backing = b;
        s.style = p.kit;
        s.bpm = p.bpm;
        s.seek(0);
        return s;
    }

    @Test public void harmonyAndLegacyFormat() {
        for (String encoded : new String[]{"0M,7M,9m,5M","0j,59,3J,2h,7/,77"})
            assertEquals(encoded, Backing.encode(Backing.decode(encoded)));
        assertEquals("D/F#", Backing.name(2, Backing.THIRD_BASS));
        assertEquals(6, player(11).backing.pro.bass[1] % 12);
        assertTrue(Backing.tones(2, Backing.NINE)[4]);
        assertTrue(Backing.tones(11, Backing.HALF_DIM)[5]);
        assertFalse(Backing.tones(11, Backing.HALF_DIM)[6]);
        for (int kind = 0; kind < Backing.SUFFIX.length; kind++)
            for (int note : Backing.voicing(9, kind)) assertTrue(Backing.tones(9, kind)[note % 12]);
    }

    @Test public void everyArrangementCompletesAndRepeats() {
        assertEquals(12, BandPro.ALL.length);
        for (int i = 0; i < BandPro.ALL.length; i++) {
            Drums.Sequencer s = player(i);
            BandPro.Preset p = s.backing.pro.preset;
            assertEquals(16, p.guitar.length());
            assertEquals(16, p.bass.length());
            assertEquals(16, p.piano.length());
            float[] data = new float[480];
            double power = 0;
            int blocks = (int) (24000.0 * (s.backing.roots.length + 1) / p.bpm);
            for (int k = 0; k < blocks; k++) {
                java.util.Arrays.fill(data, 0);
                s.mix(data, data.length, 1);
                for (float sample : data) power += sample * sample;
            }
            assertTrue(p.name, Double.isFinite(power) && power > 1);
            assertEquals(blocks * p.bpm / 6000.0, s.beat, 0.0001);
        }
    }

    @Test public void isolatedTracksMuteDuringPlayback() {
        for (int channel = 0; channel < 6; channel++) {
            Drums.Sequencer s = player(0);
            s.backing.levels = new float[6];
            s.backing.levels[channel] = 1;
            float[] data = new float[48000];
            s.mix(data, data.length, 1);
            double power = 0;
            for (float sample : data) power += sample * sample;
            assertTrue("Silent channel " + channel, power > 0);
            s.backing.levels = new float[6];
            data = new float[512];
            s.mix(data, data.length, 1);
            for (float sample : data) assertEquals(0, sample, 0f);
        }
    }

    @Test public void swingPreservesDownbeatsAndGridWhenDrumsStop() {
        Drums.Sequencer s = player(6);
        assertTrue(s.time(2) > 0.5);
        assertEquals(1, s.time(4), 0);
        s.mode = Drums.OFF;
        s.mix(new float[480], 480, 1);
        assertEquals(4, s.perBeat());
        s.backing = null;
        s.mix(new float[480], 480, 1);
        assertEquals(1, s.perBeat());
        assertEquals(148 * .02 / 60, s.beat, 1e-6);
    }
}
