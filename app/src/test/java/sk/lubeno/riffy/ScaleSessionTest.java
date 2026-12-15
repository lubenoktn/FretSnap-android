package sk.lubeno.riffy;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScaleSessionTest {
    private ScaleSession diagonal(int mode) {
        return new ScaleSession(Tunings.strings(0), 9, Scales.MINOR_PENTA, 5, 12, mode);
    }

    @Test public void amFromLowE5ToHighE12() {
        ScaleSession run = diagonal(0);
        int[] expected = {45,48,50,52,55,57,60,62,64,67,69,72,74,76};
        assertEquals(expected.length, run.notes.size());
        int prev = 0;
        for (int i = 0; i < expected.length; i++) {
            ScaleSession.Note note = run.notes.get(i);
            assertEquals(expected[i], note.midi);
            assertEquals(note.midi, Tunings.strings(0)[note.string] + note.fret);
            assertTrue(note.string >= prev && note.string <= prev + 1);
            assertTrue(note.fret >= 5 && note.fret <= 12);
            prev = note.string;
        }
        assertEquals(0, run.notes.get(0).string);
        assertEquals(5, run.notes.get(13).string);
    }

    @Test public void reverseAndReturnWithoutRepeatingTop() {
        ScaleSession down = diagonal(1), both = diagonal(2);
        assertEquals(27, both.notes.size());
        for (int i = 0; i < 14; i++)
            assertEquals(down.notes.get(i).midi, both.notes.get(i + 13).midi);
    }

    @Test public void sustainedNoteAndOctaveError() {
        ScaleSession run = diagonal(0);
        assertEquals(0, run.feed(57, 0));
        assertEquals(-1, run.feed(57, 45));
        assertEquals(0, run.feed(57, 90));
        run.feed(-1, 120);
        run.feed(57, 135);
        assertEquals(0, run.feed(57, 180));
        assertEquals(1, run.attempts);
        long now = 300;
        for (ScaleSession.Note n : run.notes) {
            assertEquals(0, run.feed(n.midi, now));
            assertEquals(1, run.feed(n.midi, now + 45));
            now += 300;
        }
        assertTrue(run.done());
        assertEquals(14, run.best);
        assertEquals(93, run.percent());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectNonScaleEndpoint() {
        new ScaleSession(Tunings.strings(0), 9, 0, 6, 12, 0);
    }

    @Test public void everyTuningHasRoutes() {
        for (int[] strings : Tunings.STRINGS) for (int root = 0; root < 12; root++) {
            for (int type = 0; type < Scales.STEPS.length; type++) {
                boolean[] scale = Scales.notes(root, type);
                int start = 0, end = 15;
                while (!scale[(strings[0] + start) % 12]) start++;
                while (!scale[(strings[5] + end) % 12]) end--;
                ScaleSession session = new ScaleSession(strings, root, type, start, end, 0);
                assertTrue(session.notes.size() > 5);
            }
        }
    }

    @Test public void mixerChannelsAndMuteDuringSustain() {
        for (int channel = 0; channel < 4; channel++) {
            Drums.Sequencer s = new Drums.Sequencer(DrumsTest.kit());
            s.mode = Drums.DRUMS;
            s.backing = new Backing(9, Backing.PRESET_CHORDS[4], 1, true, true);
            s.backing.levels = new float[4];
            s.backing.levels[channel] = 1;
            s.seek(0);
            float[] samples = new float[4096];
            s.mix(samples, samples.length, 1);
            double energy = 0;
            for (float sample : samples) energy += sample * sample;
            assertTrue("channel " + channel, energy > 0);
            s.backing.levels = new float[4];
            samples = new float[4096];
            s.mix(samples, samples.length, 1);
            for (float sample : samples) assertEquals(0f, sample, 0f);
        }
    }
}
