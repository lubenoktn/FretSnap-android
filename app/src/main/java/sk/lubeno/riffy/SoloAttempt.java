package sk.lubeno.riffy;

/** One bar, timed from the player's first correct note to avoid input latency bias. */
final class SoloAttempt {
    final int[] notes;
    final long[] offsets;
    int index, missed, timed;
    private int candidate = -1, held = -1, frames;
    private long onset, start;

    SoloAttempt(int[] notes, long[] offsets) {
        this.notes = notes;
        this.offsets = offsets;
    }

    SoloAttempt(int[] notes, long[] offsets, int previousPitch) {
        this(notes, offsets);
        held = previousPitch;
    }

    boolean done() { return index == notes.length; }

    boolean accept(int midi, long now) {
        if (done()) return false;
        if (candidate != midi) {
            candidate = midi;
            frames = 0;
            onset = now;
        }
        if (++frames != 2 || held == midi) return false;
        held = midi;
        if (midi < 0) return false;
        if (notes[index] != midi) {
            missed++;
            return true;
        }
        if (index == 0) start = onset;
        else if (Math.abs(onset - start - offsets[index]) <= 140) timed++;
        index++;
        return true;
    }
}
