package sk.lubeno.riffy;

import java.util.Arrays;
import static sk.lubeno.riffy.Drums.RATE;

/** One bar per chord by default. Patterns are sixteenth-note positions in 4/4. */
final class BandPro {
    static final class Preset {
        final String name, progression;
        final int key, bpm, kit, scale, swing;
        final String bass, piano, guitar;

        Preset(String name, int bpm, int key, int kit, int scale, int swing,
               String progression, String bass, String piano, String guitar) {
            this.name = name;
            this.bpm = bpm;
            this.key = key;
            this.kit = kit;
            this.scale = scale;
            this.swing = swing;
            this.progression = progression;
            this.bass = bass;
            this.piano = piano;
            this.guitar = guitar;
        }
    }

    // R root, F fifth, O octave, T third, A approach to the next bass.
    // Piano: L lower pair, H upper pair, X chord. Guitar: digits select strings, X strum.
    static final Preset[] ALL = {
        new Preset("Latin Sunset",95,9,5,5,8,"0j,59", "R.....F...R.O..A","..H.L..H..L..H..","...X..1...X...2."),
        new Preset("Samba Night",110,7,0,5,0,"0j,59", "R..F..O.R..F..OA","X..H..L..H..L.H.","..X..X.X..X..X.."),
        new Preset("Emotional Latin",72,9,3,7,12,"0m,5j,107,3J,8J,2h,77", "R.....F.R...T..A","X.....H...L...H.","0...2..1..2..1.."),
        new Preset("Smooth Groove",116,9,5,0,14,"0j,8J,77", "R..O..F...T.R..A","...H..L...X..H..","..X..1.X..X....1"),
        new Preset("Latin Fire",125,2,0,5,0,"0j,59,10J,77", "R..F..O..TR...FA","..H.L..H.L..H..L","X..2..X...1.X..2"),
        new Preset("Midnight Soul",68,4,3,0,22,"0j,5j,77,0j", "R.....T.F...O..A","X..H.....L...H..","0..1..2.3..2..1."),
        new Preset("Fingerstyle Shuffle",148,2,4,0,90,"0m,10M,8M,77", "R...F...O...F.A.","X.........H.....","0.2.1.2.0.2.1.2."),
        new Preset("Riverside Walk",105,9,0,3,30,"0m,10M,8M,77", "R...T.F.O...F.A.","X.....H.....L...","0..2.1..0.2..1.2"),
        new Preset("Telegraph Roadhouse",118,2,0,1,6,"0M,5M,7M,9m", "R.R.F...R.O.F..A","....X.......H...","X...2.X.0..1X.2."),
        new Preset("Brothers Ballad",70,4,3,0,0,"0m,8M,5m,77", "R.......F.....A.","X.....H...L...H.","0.1.2...2..1..2."),
        new Preset("Clean Country Rock",130,9,0,1,42,"0M,5M,7M,0M", "R...F...R...F.A.","....H.......X...","0..2X.1.0..2X..1"),
        new Preset("Night Drive",92,7,3,1,10,"0M,7/,9m,5M", "R.....O.F...T.A.","X.....H...L.....","0..1..2.1..2.1..")
    };

    private static final int BASS = Drums.Sequencer.BASS_TAG, PIANO = Drums.Sequencer.KEYS_TAG,
            GUITAR = Drums.Sequencer.GUITAR_TAG, PERCUSSION = 103, ORGAN = 104;
    final Preset preset;
    final int id;
    final int[][] notes;
    final int[] bass;

    BandPro(int index, Backing band) {
        id = index;
        preset = ALL[index];
        notes = new int[band.roots.length][];
        bass = new int[notes.length];
        for (int i = 0; i < notes.length; i++) {
            int root = band.roots[i], kind = band.kinds[i];
            bass[i] = Backing.bassMidi(root + (kind == Backing.THIRD_BASS ? 4 : 0));
            int[] chord = Backing.voicing(root, kind);
            // Keep each voice near the middle register and invert large jumps.
            for (int n = 0; n < chord.length; n++) if (chord[n] > 72) chord[n] -= 12;
            Arrays.sort(chord);
            notes[i] = chord;
        }
    }

    static int bassNote(Backing b, int i, int next, char symbol) {
        int base = b.pro.bass[i];
        switch (symbol) {
            case 'F': return Backing.bassMidi(b.roots[i] + (b.kinds[i] == Backing.HALF_DIM ? 6 : 7));
            case 'T': return Backing.bassMidi(b.roots[i] + Backing.INTERVALS[b.kinds[i]][1]);
            case 'O': return base + 12;
            case 'A': return b.pro.bass[next] + (base < b.pro.bass[next] ? -1 : 1);
            default: return base;
        }
    }

    // Tonewheel harmonics, gentle rotary tremolo and slow vibrato. Cached outside playback.
    private static final short[][] organ = new short[128][];
    private static final short[][] percussion = new short[6][];
    static final int CONGA = 0, BONGO = 1, TIMBALE = 2, BELL = 3, SHAKER = 4, LOW = 5;

    static synchronized void prepare(Backing b) {
        if (percussion[0] == null) {
            for (int i = 0; i < percussion.length; i++) percussion[i] = drum(i);
        }
        for (int midi = 27; midi <= 51; midi++) Backing.bass(midi);
        for (int[] chord : b.pro.notes) for (int note : chord) {
            Backing.key(note);
            Backing.guitar(note - 12);
            if (organ[note] == null) organ[note] = tonewheel(note);
        }
    }

    private static short[] tonewheel(int midi) {
        short[] out = new short[RATE * 4];
        double w = 2 * Math.PI * 440 * Math.pow(2, (midi - 69) / 12.0);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) RATE;
            double rotor = Math.sin(2 * Math.PI * 4.8 * t);
            double p = w * t + 0.09 * rotor;
            double env = Math.min(1, t * 32) * Math.min(1, (4 - t) * 5) * (1 + 0.105 * rotor);
            out[i] = (short) (12000 * env * (Math.sin(p) + 0.47 * Math.sin(2*p)
                    + 0.23 * Math.sin(3*p) + 0.13 * Math.sin(4*p)));
        }
        return out;
    }

    private static short[] drum(int kind) {
        double hz = new double[]{212, 330, 408, 560, 0, 158}[kind];
        short[] out = new short[RATE / 2];
        java.util.Random random = new java.util.Random(43 + kind);
        double prev = 0;
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) RATE;
            double noise = random.nextDouble() * 2 - 1;
            double p = 2 * Math.PI * hz * t + 1.8 * (1 - Math.exp(-90*t));
            double v = (Math.sin(p) + 0.38 * Math.sin(1.63*p) * Math.exp(-22*t))
                    * Math.exp(-(kind == BONGO ? 22 : 14)*t) + noise * 0.32 * Math.exp(-130*t);
            if (kind == BELL) v = (Math.sin(p) + 0.76*Math.sin(1.484*p)) * Math.exp(-20*t);
            if (kind == TIMBALE) v += noise * 0.55 * Math.exp(-34*t);
            if (kind == SHAKER) v = (noise - prev) * Math.min(1, t*240) * Math.exp(-44*t);
            prev = noise;
            out[i] = (short) (16000 * v);
        }
        return out;
    }

    static float random(long bar, int step, int salt) {
        int x = (int) bar * 7919 + step * 181 + salt * 997;
        x = (x ^ (x >>> 16)) * 0x7feb352d;
        x = (x ^ (x >>> 15)) * 0x846ca68b;
        return (x & 65535) / 65536f;
    }

    void play(Drums.Sequencer seq, Backing b, long bar, int i, int step) {
        int next = b.chordAt(Math.floorMod(bar + 1, (long) notes.length * b.barsPerChord));
        int[] chord = notes[i];
        float[] feel = b.feel;
        boolean varied = random(bar, 0, id + 3) < feel[2];
        boolean fill = varied && Math.floorMod(bar, 4) == 3;
        float gain = 1 + feel[0] * ((step % 4 == 0 ? 0.13f : -0.15f) + (bar % 8 >= 4 ? 0.09f : -0.07f));
        gain *= 1 + feel[1] * (random(bar, step, 17) - 0.5f) * 0.24f;
        int delay = (int) (feel[1] * random(bar, step, 19) * RATE * 0.012);
        char low = preset.bass.charAt(step);
        if (varied && step == 14 && low == '.' && preset.bass.charAt(15) != 'A' && next != i) low = 'A';
        if (low != '.') {
            int midi = bassNote(b, i, next, low);
            seq.play(Backing.bass(midi), 0.49f * gain, BASS, true, delay / 2);
        }
        if (step == 0) {
            seq.release(ORGAN);
            for (int note : chord) seq.play(organ[note], (id < 6 ? 0.065f : 0.047f) * gain, ORGAN, false, delay);
        }
        char piano = preset.piano.charAt(step);
        if (piano != '.') {
            seq.release(PIANO);
            for (int n = 0; n < chord.length; n++) {
                if (piano == 'L' && n >= 2 || piano == 'H' && n < chord.length - 2) continue;
                seq.play(Backing.key(chord[n]), gain * (piano == 'X' ? 0.115f : 0.16f), PIANO, false, delay + n*70);
            }
        }
        char pick = preset.guitar.charAt(step);
        if (varied && step == 15 && pick == '.' && id >= 6) pick = '1';
        if (pick == 'X') {
            seq.release(GUITAR);
            for (int n = 0; n < chord.length; n++)
                seq.play(Backing.guitar(chord[n]-12), 0.19f*gain, GUITAR, false, delay + n*310);
        } else if (pick != '.') {
            int n = (pick - '0') % chord.length;
            seq.play(Backing.guitar(chord[n]-12), 0.36f*gain, GUITAR, false, delay);
        }
        if (step % 2 == 0 || id < 6 && varied)
            seq.play(percussion[SHAKER], (step % 4 == 2 ? 0.19f : 0.095f)*gain, PERCUSSION, false, delay);
        if (id >= 6) return;
        if (step == 4 || step == 12) seq.play(percussion[LOW], 0.44f*gain, PERCUSSION, false, delay);
        if (step == 6 || step == 14 || varied && step == 15)
            seq.play(percussion[CONGA], 0.38f*gain, PERCUSSION, false, delay);
        if (step == 3 || step == 10 || varied && step == 7)
            seq.play(percussion[BONGO], 0.25f*gain, PERCUSSION, false, delay);
        if ((id == 1 || id == 4 || id == 0) && step % 4 == 0)
            seq.play(percussion[BELL], 0.135f*gain, PERCUSSION, false, delay);
        if (fill && step >= 13) seq.play(percussion[TIMBALE], 0.35f*gain, PERCUSSION, false, delay);
    }
}
