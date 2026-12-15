package sk.lubeno.riffy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.TreeMap;

/** One pass through a position. Equal pitches have a single recommended fingering. */
final class ScaleSession {
    static final class Note {
        final int midi, string, fret;

        Note(int midi, int string, int fret) {
            this.midi = midi;
            this.string = string;
            this.fret = fret;
        }
    }

    final ArrayList<Note> notes = new ArrayList<>();
    int index, attempts, streak, best;
    private int candidate = -1, held = -1, frames;
    private long releaseAt;

    ScaleSession(int[] strings, int root, int type, int from, int direction) {
        boolean[] scale = Scales.notes(root, type);
        TreeMap<Integer, Note> sorted = new TreeMap<>();
        for (int s = 0; s < strings.length; s++) {
            for (int f = Math.max(0, from); f <= (from < 0 ? Scales.FRETS : from + 4); f++) {
                int midi = strings[s] + f;
                if (scale[midi % 12]) sorted.put(midi, new Note(midi, s, f));
            }
        }
        notes.addAll(sorted.values());
        order(direction);
    }

    /** Move along the neck while keeping each pitch once and both endpoints exact. */
    ScaleSession(int[] strings, int root, int type, int start, int end, int direction) {
        boolean[] scale = Scales.notes(root, type);
        int low = strings[0] + start, high = strings[5] + end;
        if (start < 0 || end > Scales.FRETS || end <= start || !scale[low % 12] || !scale[high % 12])
            throw new IllegalArgumentException("Invalid scale endpoints");
        for (int midi = low; midi <= high; midi++) {
            if (!scale[midi % 12]) continue;
            double ideal = start + (end - start) * (midi - low) / (double) (high - low);
            Note best = null;
            for (int string = 0; string < strings.length; string++) {
                int fret = midi - strings[string];
                if (fret < start || fret > end) continue;
                if (best == null || Math.abs(fret - ideal) < Math.abs(best.fret - ideal))
                    best = new Note(midi, string, fret);
            }
            if (best == null) throw new IllegalArgumentException("Missing pitch");
            notes.add(best);
        }
        order(direction);
    }

    private void order(int direction) {
        if (direction == 1) Collections.reverse(notes);
        if (direction == 2) {
            for (int i = notes.size() - 2; i >= 0; i--) notes.add(notes.get(i));
        }
    }

    boolean done() {
        return index == notes.size();
    }

    int percent() {
        return attempts == 0 ? 0 : Math.round(100f * index / attempts);
    }

    // Ignore short transients and repeated analysis frames from a sustained note.
    int feed(int midi, long now) {
        if (done()) return 0;
        if (midi < 0) {
            frames = 0;
            if (now >= releaseAt) held = -1;
            return 0;
        }
        releaseAt = now + 110;
        if (candidate != midi) {
            candidate = midi;
            frames = 0;
        }
        if (++frames < 2 || held == midi) return 0;
        held = midi;
        attempts++;
        if (midi != notes.get(index).midi) {
            streak = 0;
            return -1;
        }
        best = Math.max(best, ++streak);
        index++;
        return 1;
    }
}
