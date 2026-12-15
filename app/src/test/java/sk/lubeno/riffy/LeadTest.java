package sk.lubeno.riffy;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class LeadTest {
    @Test public void endsOnChordTonesInEveryKeyAndTuning() {
        for (BandPro.Preset p : BandPro.ALL) for (int root = 0; root < 12; root++) {
            Backing b = new Backing(root, Backing.decode(p.progression), 2, true, true);
            Lead solo = new Lead(b, p.scale, 12, Lead.LOOP);
            assertEquals(0, solo.bars.length % (2 * b.roots.length));
            for (int bar = 0; bar < solo.bars.length; bar++) {
                Lead.Phrase line = solo.at(bar);
                int i = b.chordAt(bar);
                boolean[] tones = Backing.tones(b.roots[i], b.kinds[i]);
                assertTrue(tones[line.notes[0] % 12]);
                assertTrue(tones[line.notes[line.notes.length - 1] % 12]);
                for (int midi : line.notes) for (int[] tuning : Tunings.STRINGS) {
                    int fret = midi - tuning[Lead.stringFor(tuning, midi)];
                    assertTrue(fret >= 0 && fret <= Scales.FRETS);
                }
            }
        }
    }

    @Test public void sameSeedReplaysPhraseAndNewSeedChangesIt() {
        Backing b = new Backing(9, Backing.PRESET_CHORDS[4], 1, true, true);
        Lead one = new Lead(b, 0, 1, Lead.LOOP);
        Lead copy = new Lead(b, 0, 1, Lead.LOOP);
        Lead two = new Lead(b, 0, 2, Lead.LOOP);
        boolean different = false;
        for (int i = 0; i < one.bars.length; i++) {
            assertArrayEquals(one.at(i).notes, copy.at(i).notes);
            assertArrayEquals(one.at(i).rhythm, copy.at(i).rhythm);
            different |= !Arrays.equals(one.at(i).notes, two.at(i).notes);
            assertSame(one.at(i), one.at(i + one.bars.length));
        }
        assertTrue(different);
    }

    @Test public void tradingLeavesSpaceForPlayer() {
        for (int style : new int[]{0, 7, 8}) {
            Drums.Sequencer s = new Drums.Sequencer(DrumsTest.kit());
            Backing band = new Backing(9, Backing.PRESET_CHORDS[4], 1, true, true);
            band.lead = new Lead(band, 0, 3, Lead.TRADE);
            band.lead.prepare();
            band.levels = new float[]{0,0,0,0,0,0,1};
            s.backing = band;
            s.style = style;
            s.bpm = 120;
            s.seek(0);
            assertNull(band.lead.at(-1));
            int bar = Drums.RATE / 2 * s.beatsPerBar();
            float[] data = new float[bar * 5];
            s.mix(data, data.length, 1);
            for (int n = 0; n < 5; n++) {
                double sum = 0;
                for (int k = n * bar + Drums.RATE / 20; k < (n + 1) * bar; k++) sum += Math.abs(data[k]);
                if (n == 2 || n == 3) assertEquals(0, sum, 0);
                else assertTrue(sum > 1);
            }
        }
    }
}
