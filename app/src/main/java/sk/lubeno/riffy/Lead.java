package sk.lubeno.riffy;

import java.util.Random;

/** The same immutable score drives the band, tablature and practice clock. */
final class Lead {
    static final int OFF = 0, LOOP = 1, TRADE = 2, TAG = 105;
    static final String[] STYLES = {"Latin Passion", "Fingerstyle Rock", "Atmospheric", "Slow Blues",
            "Texas Blues", "Melodic Rock", "Jazz Fusion", "Acoustic Ballad"};
    static final String[] AMPS = {"Clean", "Crunch", "Overdrive", "Lead"};
    static final String[] ART = {"", "Bend", "Vibrato", "Slide", "Hammer-on", "Pull-off", "Double stop"};
    static final int[] DEFAULT_AMP = {3,0,3,1,2,2,0,0};
    static final class Options {
        int style, amp = 3, length = 16, difficulty = 3, density = 50, space = 40, variation = 45;
        int melody = 75, emotion = 75, low = 5, high = 15, techniques = 31, ending, delay = 22, room = 20;
        int[] tuning = Tunings.STRINGS[0];
        boolean has(int art) { return (techniques & (1 << (art-1))) != 0; }
    }

    // Eighth-note attacks followed by the release. Each style has a call and a response.
    private static final int[][] PATTERNS = {
        {0,2,3,5,8},{1,3,4,7}, {0,1,3,4,7},{1,2,4,5,7,8},
        {0,4,8},{1,5,8}, {0,3,5,8},{1,2,4,7},
        {0,1,3,5,6,8},{0,2,3,4,6,7}, {0,2,4,5,8},{0,1,2,4,6,8},
        {1,2,3,5,7,8},{0,1,3,4,6,7}, {0,2,5,8},{0,3,4,7}
    };
    private static final int[][] SHAPES = {
        {0,3,5,3,7,5},{0,4,-2,2,-3,0},{0,7,5,10,7,5},{0,3,5,6,3,0},
        {0,-3,2,3,5,0},{0,2,5,7,9,7},{0,4,7,6,5,2},{0,4,7,4,2,0}
    };

    static final class Phrase {
        final int[] notes, rhythm, strings, art, second, source;
        final float[] gain;
        final short[][] audio, harmony;

        Phrase(int[] slots) {
            rhythm = slots;
            int n = slots.length - 1;
            notes = new int[n];
            strings = new int[n];
            art = new int[n];
            second = new int[n];
            source = new int[n];
            gain = new float[n];
            audio = new short[n][];
            harmony = new short[n][];
        }

        int step(int event, int steps) {
            // Reserve a distinct step for each remaining attack even on the 6/8 grid.
            int prev = -1;
            for (int i = 0; i <= event; i++)
                prev = Math.min(steps - notes.length + i, Math.max(prev + 1, Math.round(rhythm[i] * steps / 8f)));
            return prev;
        }
    }

    final int mode;
    final Phrase[] bars;
    final Options opt;

    Lead(Backing band, int scale, int seed, int mode) {
        this(band, scale, seed, mode, new Options());
    }

    static int length(int cycle, int requested) {
        int unit = cycle * (cycle % 4 == 0 ? 1 : cycle % 2 == 0 ? 2 : 4);
        return (requested + unit - 1) / unit * unit;
    }

    Lead(Backing band, int scale, int seed, int mode, Options o) {
        opt = o;
        this.mode = mode;
        bars = new Phrase[length(band.roots.length * band.barsPerChord, o.length)];
        boolean[] allowed = Scales.notes(band.key, scale);
        Random motif = new Random(seed * 1000003L + band.key * 37L);
        int base = 62 + motif.nextInt(6);
        int direction = motif.nextBoolean() ? 1 : -1;
        int[] shape = SHAPES[o.style].clone();
        for (int i = 1; i < shape.length; i++) shape[i] += motif.nextInt(3)-1;
        int end = bars.length - (mode == TRADE ? 3 : 1);
        for (int bar = 0; bar < bars.length; bar++) {
            boolean finish = bar == end;
            Random r = new Random(7919L * seed + 31L * bar + (finish ? 577L * o.ending : 0));
            int ci = band.chordAt(bar);
            boolean[] tones = Backing.tones(band.roots[ci], band.kinds[ci]);
            boolean answer = (bar & 1) == 1;
            double arc = Math.max(0, Math.min(1, (bar/(double)end - .25) * 1.65));
            int[] slots = PATTERNS[2*o.style + (answer ? 1 : 0)];
            int energy = o.density + o.difficulty*8 + (int)(arc*30) - o.space/2;
            if (energy < 35 || o.difficulty == 1) slots = new int[]{0,4,7};
            else if (energy > 93) slots = new int[]{0,1,2,3,5,6,8};
            else if (bar > 3 && r.nextInt(100) < o.variation) slots = PATTERNS[r.nextInt(PATTERNS.length)];
            if (bar % 4 == 3 || r.nextInt(130) < o.space) slots = answer ? new int[]{0,2,4,6} : new int[]{1,3,6};
            if (finish) slots = o.ending % 2 == 0 ? new int[]{0,2,4,8} : new int[]{1,3,8};
            Phrase p = bars[bar] = new Phrase(slots);
            int start = base + (int)(arc*8) + (answer ? 2 : 0);
            for (int i = 0; i < p.notes.length; i++) {
                boolean last = i == p.notes.length-1;
                int prev = i == 0 ? -1 : p.notes[i-1];
                int wanted = i == 0 ? start : p.notes[0] + (answer ? -direction : direction)*shape[i];
                if (i > 0 && bar >= 4 && r.nextInt(100) < o.variation) wanted += r.nextInt(5)-2;
                if (prev > 0) wanted = Math.max(prev-o.difficulty-2, Math.min(prev+o.difficulty+2, wanted));
                boolean land = i == 0 || last || slots[i] == 4;
                int n = nearest(wanted, land ? tones : allowed, land ? allowed : tones, prev);
                if (finish && last) n = nearest(base, only(tones[band.key] ? band.key : band.roots[ci]), allowed, -1);
                if (!land && o.style == 6 && o.difficulty >= 3 && r.nextInt(100) >= o.melody/2)
                    n = nearest(wanted, tones, allowed, prev) - 1;
                if (!land && r.nextInt(100) >= o.melody) n = nearest(wanted + 3, allowed, tones, prev);
                // A chromatic approach or the tonic can fall in a gap in an alternate tuning.
                if (string(n) < 0) n = nearest(wanted, tones, allowed, prev);
                p.notes[i] = n;
                p.strings[i] = string(n);
                p.gain[i] = (float)((.45 + .10*arc + .08*r.nextDouble()) * (i == 0 || last ? 1.1 : .9));
                decorate(p, i, r, tones);
            }
        }
    }

    private static boolean[] only(int pc) {
        boolean[] result = new boolean[12];
        result[pc] = true;
        return result;
    }

    private int string(int n) {
        int best = -1, distance = Integer.MAX_VALUE;
        for (int s = 0; s < 6; s++) {
            int fret = n - opt.tuning[s];
            if (fret < opt.low || fret > opt.high) continue;
            int cost = Math.abs(fret - (opt.low + opt.high)/2);
            if (cost < distance) { distance = cost; best = s; }
        }
        return best;
    }

    private int nearest(int wanted, boolean[] required, boolean[] preferred, int avoid) {
        int best = 0, cost = Integer.MAX_VALUE;
        for (int open : opt.tuning) for (int n = open+opt.low; n <= open+opt.high; n++) {
            if (!required[n%12] || n < 51 || n > 76) continue;
            int d = 2*Math.abs(n-wanted) + (preferred[n%12] ? 0 : 1) + (n == avoid ? 20 : 0);
            if (d < cost) { best = n; cost = d; }
        }
        return best;
    }

    private void decorate(Phrase p, int i, Random r, boolean[] tones) {
        int n = p.notes[i], s = p.strings[i], fret = n-opt.tuning[s];
        if (opt.difficulty < 2 || r.nextInt(100) >= opt.emotion) return;
        int gap = p.rhythm[i+1]-p.rhythm[i];
        if (opt.has(6) && s > 0 && opt.difficulty >= 3 && r.nextInt(100) < (opt.style == 4 ? 55 : 22)) {
            for (int f = Math.max(opt.low,fret-2); f <= Math.min(opt.high,fret+2); f++) {
                int other = opt.tuning[s-1]+f;
                if (tones[other%12]) { p.art[i]=6; p.second[i]=other; return; }
            }
        }
        if (i > 0 && p.strings[i-1] == s && Math.abs(n-p.notes[i-1]) <= 4 && n != p.notes[i-1]) {
            int legato = n > p.notes[i-1] ? 4 : 5;
            if (opt.has(3) && (!opt.has(legato) || r.nextBoolean())) p.art[i]=3;
            else if (opt.has(legato)) p.art[i]=legato;
            if (p.art[i] != 0) { p.source[i]=p.notes[i-1]; return; }
        }
        if (gap >= 2 && opt.has(1) && fret >= opt.low+2 && opt.difficulty >= 3
                && (!opt.has(2) || r.nextBoolean())) {
            p.art[i]=1;
            p.source[i]=n-2;
        } else if (gap >= 2 && opt.has(2)) p.art[i]=2;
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
        return bars[(int)(bar % bars.length)];
    }

    void play(Drums.Sequencer seq, long bar, int step, int steps) {
        Phrase p = at(bar);
        if (step == 0) seq.release(TAG);
        if (p == null) return;
        for (int i = 0; i < p.notes.length; i++) {
            if (step != p.step(i, steps)) continue;
            seq.release(TAG);
            int delay = i == 0 ? 0 : (int)(BandPro.random(bar,step,78)*Drums.RATE*.008);
            seq.play(p.audio[i], p.gain[i], TAG, false, delay);
            if (p.second[i] != 0) seq.play(p.harmony[i], p.gain[i]*.68f, TAG, false, delay+150);
            return;
        }
        if (step == p.step(p.notes.length, steps)) seq.release(TAG);
    }

    void prepare() {
        LeadAmp amp = new LeadAmp(opt);
        for (Phrase p : bars) for (int i = 0; i < p.notes.length; i++) {
            p.audio[i] = amp.note(p.notes[i], p.art[i], p.source[i]);
            if (p.second[i] != 0) p.harmony[i] = amp.note(p.second[i], 0, 0);
        }
    }
}
