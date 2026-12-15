package sk.lubeno.riffy;

/** Match stable onsets to the nearest note on a clock that never waits for a correction. */
final class BeatPractice {
    final int[] notes;
    final double[] beats;
    final boolean[] hits;
    final double tolerance;
    int candidate=-1, held=-1, frames, score, mistakes;
    double onset;

    BeatPractice(int[] notes, double[] beats, float bpm) {
        this.notes=notes;
        this.beats=beats;
        hits=new boolean[notes.length];
        tolerance=Math.min(.32, bpm*.16/60);
    }

    int hear(int midi, double beat) {
        if (!Double.isFinite(beat)) return -1;
        if (midi!=candidate) {
            candidate=midi;
            onset=beat;
            frames=0;
        }
        if (++frames!=2 || held==midi) return -1;
        held=midi;
        if (midi<0 || onset < -tolerance) return -1;
        int target=0;
        for (int i=1;i<beats.length;i++)
            if (Math.abs(beats[i]-onset)<Math.abs(beats[target]-onset)) target=i;
        if (notes[target]==midi && !hits[target] && Math.abs(beats[target]-onset)<=tolerance) {
            hits[target]=true;
            score++;
        } else mistakes++;
        return target;
    }
}
