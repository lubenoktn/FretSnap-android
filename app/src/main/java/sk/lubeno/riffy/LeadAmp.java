package sk.lubeno.riffy;

import android.content.Context;
import java.io.*;
import java.util.HashMap;

/** Offline 24 kHz sample bank. Resampling and amplifier processing run before playback. */
final class LeadAmp {
    static final short[][] samples = new short[4][];
    private final HashMap<Integer,short[]> cache = new HashMap<>();
    private final Lead.Options opt;

    LeadAmp(Lead.Options o) { opt = o; }

    static void load(Context context) {
        int[] ids = {R.raw.lead57,R.raw.lead63,R.raw.lead69,R.raw.lead75};
        for (int i=0; i<ids.length; i++) {
            try (InputStream in = context.getResources().openRawResource(ids[i]);
                 ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[16384];
                int n;
                while ((n=in.read(chunk)) > 0) data.write(chunk,0,n);
                samples[i] = Drums.toShorts(data.toByteArray());
            } catch (IOException ignored) { samples[i] = null; }
        }
    }

    short[] note(int midi, int art, int source) {
        int key = midi*1024 + art*128 + source;
        short[] found = cache.get(key);
        if (found != null) return found;
        int bank = Math.max(0, Math.min(3,(midi-54)/6));
        short[] input = samples[bank];
        if (input == null) return Backing.guitar(midi);
        double rate = .5*Math.pow(2,(midi-57-bank*6)/12.0);
        double drive = new double[]{1.3,2.7,4.6,6.2}[opt.amp];
        double color = new double[]{.57,.42,.31,.25}[opt.amp];
        short[] out = new short[Drums.RATE*2];
        boolean soft = art >= 3 && art <= 5;
        double pos = soft ? 1050 : 0, filtered = 0, prev = 0;
        for (int i=0; i<out.length && pos<input.length-1; i++) {
            double t = i/(double)Drums.RATE;
            int k = (int)pos;
            double x = (input[k]+(pos-k)*(input[k+1]-input[k]))/22000;
            double pitch = 1;
            if (art == 1 || art == 3) {
                double u = Math.min(1,t/(art == 1 ? .18 : .095));
                if (u < 1) pitch = Math.pow(2,(source-midi)*(1-u*u*(3-2*u))/12);
            }
            if (art == 2 && t>.13)
                pitch += .009*Math.sin(t*33)*Math.min(1,(t-.13)*7);
            pos += rate*pitch;
            double inputGain = 1 + Math.min(1,t)*opt.amp*.28;
            double z = (x + (x-prev)*.55)*drive*inputGain;
            prev = x;
            filtered += color*(z/Math.sqrt(1+z*z)-filtered);
            double fade = Math.min(1,t*(soft ? 90 : 700))*Math.min(1,(2-t)*15);
            out[i] = (short)(filtered*fade*(opt.amp == 0 ? 26000 : 19500)*(art == 5 ? .85 : 1));
        }
        cache.put(key,out);
        return out;
    }

    /** Two short room reflections and a longer feedback tap on the isolated lead bus. */
    static final class Space {
        final float[] ring = new float[13200];
        int cursor;
        float mix(float dry, Lead.Options o) {
            float echo = ring[cursor];
            float room = ring[(cursor+11663)%ring.length]+ring[(cursor+10621)%ring.length];
            ring[cursor] = dry + echo*.24f + room*.12f;
            cursor = (cursor+1)%ring.length;
            return echo*o.delay*.007f + room*o.room*.0035f;
        }
    }
}
