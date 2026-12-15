package sk.lubeno.riffy;

import java.util.Random;

/** A repeatable lead part. All phrase generation and synthesis happen before playback. */
final class Lead {
    static final int OFF = 0, LOOP = 1, TRADE = 2, TAG = 105;
    private static final int LOW = 59, HIGH = 76;
    private static final short[][] sounds = new short[HIGH + 1][];
    // Eighth-note slots in 4/4. The last event is a release, not another attack.
    private static final int[][] RHYTHMS = {
        {0, 2, 3, 5, 7}, {1, 2, 4, 7}, {0, 3, 4, 6, 8},
        {0, 1, 3, 5, 8}, {1, 3, 4, 6, 7}, {0, 2, 4, 7}
    };
    private static final int[][] SHAPES = {
        {0, 2, 4, 2}, {0, -3, -5, -2}, {0, 5, 3, 0},
        {0, -2, 2, 5}, {0, 3, 5, 7}, {0, -4, -2, -5}
    };

    static final class Phrase {
        final int[] notes, rhythm;

        Phrase(int[] notes, int[] rhythm) {
            this.notes = notes;
            this.rhythm = rhythm;
        }

        int step(int event, int steps) {
            return Math.round(rhythm[event] * steps / 8f);
        }
    }

    final int mode;
    final Phrase[] bars;

    Lead(Backing band, int scale, int seed, int mode) {
        this.mode = mode;
        int length = band.roots.length * band.barsPerChord;
        // Repeat the harmony until both the phrase and the chord cycle resolve together.
        bars = new Phrase[length * (length % 4 == 0 ? 1 : length % 2 == 0 ? 2 : 4)];
        Random random = new Random(seed * 1000003L + band.key * 37L);
        boolean[] allowed = Scales.notes(band.key, scale);
        int start = 64 + random.nextInt(7);
        int shape = random.nextInt(SHAPES.length);
        int rhythm = random.nextInt(RHYTHMS.length);
        for (int bar = 0; bar < bars.length; bar++) {
            int ci = band.chordAt(bar);
            boolean[] tones = Backing.tones(band.roots[ci], band.kinds[ci]);
            boolean answer = (bar & 1) != 0;
            int[] slots = RHYTHMS[(rhythm + (answer ? 1 : 0)) % RHYTHMS.length];
            int[] contour = SHAPES[shape];
            int[] line = new int[slots.length - 1];
            line[0] = nearest(start, tones, allowed, -1);
            for (int i = 1; i < line.length; i++) {
                int wanted = line[0] + (answer ? -1 : 1) * contour[i];
                boolean land = i == line.length - 1 || slots[i] == 4;
                line[i] = nearest(wanted, land ? tones : allowed, land ? allowed : tones, line[i - 1]);
            }
            bars[bar] = new Phrase(line, slots);
            start = Math.max(63, Math.min(71, line[line.length - 1] + random.nextInt(5) - 2));
            if (bar % 4 == 3) {
                shape = random.nextInt(SHAPES.length);
                rhythm = random.nextInt(RHYTHMS.length);
            }
        }
    }

    private static int nearest(int wanted, boolean[] required, boolean[] preferred, int avoid) {
        int best = LOW, cost = Integer.MAX_VALUE;
        for (int n = LOW; n <= HIGH; n++) {
            if (!required[n % 12] || n == avoid) continue;
            int distance = 2 * Math.abs(n - wanted) + (preferred[n % 12] ? 0 : 3);
            if (distance < cost) {
                best = n;
                cost = distance;
            }
        }
        return best;
    }

    static int stringFor(int[] tuning, int midi) {
        int best = 0;
        for (int s = 1; s < tuning.length; s++) {
            int fret = midi - tuning[s];
            if (fret >= 0 && Math.abs(fret - 8) < Math.abs(midi - tuning[best] - 8)) best = s;
        }
        return best;
    }

    Phrase at(long bar) {
        if (bar < 0 || mode == OFF || (mode == TRADE && bar % 4 >= 2)) return null;
        return bars[(int) (bar % bars.length)];
    }

    void play(Drums.Sequencer seq, long bar, int step, int steps) {
        Phrase phrase = at(bar);
        if (step == 0) seq.release(TAG);
        if (phrase == null) return;
        for (int i = 0; i < phrase.notes.length; i++) {
            if (step != phrase.step(i, steps)) continue;
            seq.release(TAG);
            float gain = i == 0 ? 0.41f : i == phrase.notes.length - 1 ? 0.44f : 0.34f;
            seq.play(sounds[phrase.notes[i]], gain, TAG, false, 0);
            return;
        }
        if (step == phrase.step(phrase.notes.length, steps)) seq.release(TAG);
    }

    void prepare() {
        for (Phrase phrase : bars) for (int n : phrase.notes) prepareNote(n);
    }

    private static synchronized void prepareNote(int midi) {
        if (sounds[midi] != null) return;
        // Pluck transient, warm sustained harmonics and delayed vibrato on longer notes.
        short[] pick = Backing.guitar(midi);
        short[] pcm = new short[Drums.RATE * 2];
        double phase = 0, delta = 2 * Math.PI * 440 * Math.pow(2, (midi - 69) / 12.0) / Drums.RATE;
        for (int i = 0; i < pcm.length; i++) {
            double t = i / (double) Drums.RATE;
            double vibrato = Math.min(1, Math.max(0, (t - 0.22) * 5));
            phase += delta * (1 + vibrato * 0.008 * Math.sin(2 * Math.PI * 5.3 * t));
            double fundamental = Math.sin(phase);
            double body = fundamental + 0.32 * Math.sin(phase * 2) + 0.14 * Math.sin(phase * 3);
            double attack = i < pick.length ? pick[i] * 0.48 * Math.exp(-7 * t) : 0;
            double envelope = Math.min(1, t * 280) * Math.min(1, (2 - t) * 10);
            pcm[i] = (short) (envelope * (attack + 15500 * Math.tanh(body * 1.35) * Math.exp(-1.25 * t)));
        }
        sounds[midi] = pcm;
    }
}
