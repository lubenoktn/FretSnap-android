package sk.lubeno.riffy;

import org.junit.Test;
import static org.junit.Assert.*;

public class SoloAttemptTest {
    private final SoloAttempt attempt = new SoloAttempt(new int[]{64,67,64}, new long[]{0,500,750});

    private void play(int note, long time) {
        attempt.accept(note, time);
        attempt.accept(note, time + 40);
    }

    @Test public void stablePitchAndExactOctaveRequired() {
        attempt.accept(64, 0);
        play(52, 50);
        play(52, 140);
        assertEquals(1, attempt.missed);
        assertEquals(0, attempt.index);
        play(64, 300);
        play(64, 400);
        assertEquals(1, attempt.index);
    }

    @Test public void firstCorrectNoteSetsClock() {
        play(64, 15000);
        play(67, 15500);
        play(64, 15950);
        assertTrue(attempt.done());
        assertEquals(1, attempt.timed);
        assertEquals(0, attempt.missed);
        play(65, 16000);
        assertEquals(3, attempt.index);
    }

    @Test public void previewPlaysOnlySelectedBarOnce() {
        Backing band = new Backing(9, Backing.PRESET_CHORDS[4], 1, true, true);
        band.lead = new Lead(band, 0, 3, Lead.LOOP);
        band.lead.prepare();
        band.levels = new float[]{1,1,1,1,1,1,1};
        band.lessonBar = 1;
        band.stopAfterBars = 1;
        Drums.Sequencer s = new Drums.Sequencer(DrumsTest.kit());
        s.backing = band;
        s.bpm = 120;
        s.seek(0);
        int bar = Drums.RATE / 2 * s.beatsPerBar();
        float[] data = new float[bar * 3];
        s.mix(data, data.length, 1);
        double energy = 0;
        for (int i = 0; i < bar; i++) energy += Math.abs(data[i]);
        assertTrue(energy > 1);
        for (int i = bar * 2; i < data.length; i++) assertEquals(0, data[i], 0);
    }
    @Test public void sustainedNoteDoesNotAdvanceNextBar() {
        SoloAttempt next=new SoloAttempt(new int[]{64},new long[]{0},64);
        for (int i=0;i<4;i++) next.accept(64,i*40);
        assertFalse(next.done());
        next.accept(-1,180);
        next.accept(-1,220);
        next.accept(64,260);
        next.accept(64,300);
        assertTrue(next.done());
    }

    @Test public void fullPreviewSkipsTradeGapsAndStopsAfterLastPhrase() {
        Backing band=new Backing(9,Backing.PRESET_CHORDS[4],1,true,true);
        band.lead=new Lead(band,0,3,Lead.TRADE);
        band.lead.prepare();
        band.levels=new float[]{0,0,0,0,0,0,1};
        band.lessonSequence=new int[]{0,1,4,5};
        band.stopAfterBars=band.lessonSequence.length;
        Drums.Sequencer s=new Drums.Sequencer(DrumsTest.kit());
        s.backing=band;
        s.bpm=120;
        s.seek(0);
        int n=Drums.RATE/2*s.beatsPerBar();
        for (int i=0;i<6;i++) {
            float[] data=new float[n];
            s.mix(data,n,1);
            double energy=0;
            for (float v:data) energy+=Math.abs(v);
            if (i<4) assertTrue(energy>1);
            if (i==5) assertEquals(0,energy,0);
        }
    }
}
