package sk.lubeno.riffy;

import org.junit.Test;
import static org.junit.Assert.*;

public class SoloGeneratorTest {
    @Test public void actualSamplesTrackPitchAndAmpChangesTone() throws Exception {
        short[][] old=LeadAmp.samples.clone();
        try {
            for (int i=0;i<4;i++) {
                java.nio.file.Path file=java.nio.file.Paths.get("src/main/res/raw/lead"+(57+6*i)+".pcm");
                if (!java.nio.file.Files.exists(file)) file=java.nio.file.Paths.get("app").resolve(file);
                LeadAmp.samples[i]=Drums.toShorts(java.nio.file.Files.readAllBytes(file));
            }
            Lead.Options o=new Lead.Options();
            o.amp=0;
            LeadAmp clean=new LeadAmp(o);
            for (int midi:new int[]{57,61,64,69,72,75}) {
                short[] note=clean.note(midi,0,0);
                float[] window=new float[2*Tuner.WINDOW];
                for (int j=0;j<window.length;j++) window[j]=note[7000+j]/32768f;
                Tuner.Pitch p=Tuner.detect(window,48000);
                assertNotNull(p);
                assertEquals(midi,p.midi);
            }
            o.amp=3;
            assertFalse(java.util.Arrays.equals(clean.note(69,0,0),new LeadAmp(o).note(69,0,0)));
        } finally {
            System.arraycopy(old,0,LeadAmp.samples,0,old.length);
        }
    }
    private final Backing band=new Backing(9,Backing.PRESET_CHORDS[4],1,true,true);

    @Test public void allProfilesStayPlayableAcrossTuningsAndMeters() {
        int seen=0;
        for (int[] tuning:Tunings.STRINGS) for (int style=0;style<8;style++) for (int low=0;low<=10;low++) {
            Lead.Options o=new Lead.Options();
            o.style=style;
            o.tuning=tuning;
            o.low=low;
            o.high=low+5;
            o.techniques=63;
            o.emotion=100;
            o.difficulty=5;
            Lead lead=new Lead(band,0,style+low,Lead.LOOP,o);
            for (Lead.Phrase p:lead.bars) {
                for (int i=0;i<p.notes.length;i++) {
                    int s=p.strings[i], fret=p.notes[i]-tuning[s];
                    assertTrue(fret>=o.low && fret<=o.high);
                    seen |= 1<<p.art[i];
                    if (p.art[i]==6) {
                        int f=p.second[i]-tuning[s-1];
                        assertTrue(f>=o.low && f<=o.high);
                    }
                    for (int steps:new int[]{6,12,16}) {
                        assertTrue(p.step(i,steps)<p.step(i+1,steps));
                        assertTrue(p.step(i+1,steps)<=steps);
                    }
                }
            }
        }
        assertEquals(127,seen);
    }

    @Test public void endingKeepsEarlierBarsAndBeginnerOmitsArticulations() {
        Lead.Options o=new Lead.Options();
        o.difficulty=1;
        Lead one=new Lead(band,0,3,Lead.LOOP,o);
        o.ending++;
        Lead two=new Lead(band,0,3,Lead.LOOP,o);
        int last=one.bars.length-1;
        for (int bar=0;bar<last;bar++) {
            assertArrayEquals(one.at(bar).notes,two.at(bar).notes);
            for (int art:one.at(bar).art) assertEquals(0,art);
        }
        assertNotEquals(one.at(last).notes.length,two.at(last).notes.length);
    }

    @Test public void clockDoesNotWaitForMissingNotes() {
        BeatPractice p=new BeatPractice(new int[]{64,67,69},new double[]{0,1,2},90);
        p.hear(64,-.05);
        assertEquals(0,p.hear(64,0));
        p.hear(65,.95);
        p.hear(65,1);
        p.hear(69,2);
        p.hear(69,2.05);
        assertEquals(2,p.score);
        assertEquals(1,p.mistakes);
        assertFalse(p.hits[1]);
        assertTrue(p.hits[2]);
    }
}
