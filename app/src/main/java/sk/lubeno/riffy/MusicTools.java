package sk.lubeno.riffy;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

import static sk.lubeno.riffy.MainActivity.DRUMS;
import static sk.lubeno.riffy.MainActivity.LOOPER;

final class MusicTools {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final LinearLayout coach;
    private final ScaleView neck;
    private ScaleView large;
    private TextView target, feedback, chord, upcoming;
    private Dialog expanded;
    private ScaleSession session;
    private int root, type, from, direction, startBpm;
    private int[] strings;
    private int diagonalStart = -1, diagonalEnd;
    private ScaleSession route;
    private long started, elapsed;
    private boolean running, ownClick, auto;
    private String key;
    private int lastChord = -2;

    MusicTools(MainActivity activity) {
        a = activity;
        prefs = a.prefs;
        coach = a.findViewById(R.id.coach);
        neck = a.findViewById(R.id.scaleView);
        direction = prefs.getInt("coachDirection", 0);
        auto = prefs.getBoolean("coachAuto", false);
        if (!prefs.contains("muteBand0")) {
            prefs.edit().putBoolean("muteBand0", !prefs.getBoolean("backDrums", true))
                    .putBoolean("muteBand1", !prefs.getBoolean("backBass", true))
                    .putBoolean("muteBand2", !prefs.getBoolean("backKeys", true)).apply();
        }
        setupMixer();
    }

    private String tr(String sk, String en) {
        return Tr.en ? en : sk;
    }

    private int dp(int value) {
        return Math.round(value * a.getResources().getDisplayMetrics().density);
    }

    private TextView text(LinearLayout parent, String value, int size) {
        TextView v = new TextView(a);
        v.setText(value);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(size);
        v.setPadding(0, dp(5), 0, dp(5));
        parent.addView(v, -1, -2);
        return v;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout line = new LinearLayout(a);
        line.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(line, -1, -2);
        return line;
    }

    private TextView button(LinearLayout line, String label, boolean on, Runnable action) {
        TextView v = text(line, label, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        v.setLayoutParams(lp);
        v.setMinHeight(dp(48));
        v.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        v.setOnClickListener(ignore -> action.run());
        return v;
    }

    private final TextView[] mute = new TextView[7], solo = new TextView[7];
    private final SeekBar[] levels = new SeekBar[7], feel = new SeekBar[4];
    private final LinearLayout[] channels = new LinearLayout[7];
    private LinearLayout expression;
    private int soloMask;

    private void pickPreset() {
        String[] list = new String[BandPro.ALL.length];
        for (int i = 0; i < list.length; i++) {
            BandPro.Preset p = BandPro.ALL[i];
            list[i] = p.name + "   ·   " + Scales.key(p.key, p.scale != 1) + "   ·   " + p.bpm;
        }
        new android.app.AlertDialog.Builder(a).setTitle(tr("Kapela Pro", "Band Pro"))
                .setItems(list, (d, i) -> a.chooseBand(i)).show();
    }

    void showPreset() {
        int i = prefs.getInt("bandPro", -1);
        TextView select = a.findViewById(R.id.proPreset);
        select.setText((i < 0 ? tr("Kapela Pro · 12 štýlov", "Band Pro · 12 styles") : BandPro.ALL[i].name) + "  ▾");
        channels[4].setVisibility(i < 0 ? View.GONE : View.VISIBLE);
        channels[5].setVisibility(i < 0 ? View.GONE : View.VISIBLE);
        expression.setVisibility(i < 0 ? View.GONE : View.VISIBLE);
        if (i < 0) soloMask &= ~(16 | 32);
        int mode = prefs.getInt("leadMode", Lead.OFF);
        if (mode == Lead.OFF) soloMask &= ~(1 << 6);
        for (int n = 0; n < modes.length; n++) highlight(modes[n], mode == n);
        channels[6].setVisibility(mode == Lead.OFF ? View.GONE : View.VISIBLE);
        phraseText.setVisibility(mode == Lead.OFF ? View.GONE : View.VISIBLE);
        learn.setVisibility(phraseText.getVisibility());
        lastBar = -2;
        feel[3].setProgress(prefs.getInt("feel3", 0));
        updateMix();
    }

    void applyMix(Backing band) {
        float[] gains = new float[levels.length];
        for (int i = 0; i < gains.length; i++) {
            if (audible(i)) gains[i] = levels[i].getProgress() / 100f;
        }
        band.levels = gains;
        band.feel = new float[]{feel[0].getProgress()/100f, feel[1].getProgress()/100f,
                feel[2].getProgress()/100f, feel[3].getProgress()/100f};
    }

    private boolean audible(int i) {
        return !prefs.getBoolean("muteBand" + i, false) && (soloMask == 0 || (soloMask & (1 << i)) != 0);
    }

    private void updateMix() {
        for (int i = 0; i < levels.length; i++) {
            highlight(mute[i], prefs.getBoolean("muteBand" + i, false));
            highlight(solo[i], (soloMask & (1 << i)) != 0);
            levels[i].setAlpha(audible(i) ? 1f : 0.4f);
        }
        Backing band = DRUMS.backing;
        if (band != null) applyMix(band);
    }

    private void highlight(TextView key, boolean active) {
        key.setSelected(active);
        key.setBackgroundResource(active ? R.drawable.bg_chip_on : R.drawable.bg_chip);
    }

    private SeekBar slider(LinearLayout line, String label, String key, int initial, int width) {
        text(line, label, 13).setLayoutParams(new LinearLayout.LayoutParams(dp(width), -2));
        SeekBar bar = new SeekBar(a);
        bar.setMax(100);
        bar.setProgress(prefs.getInt(key, initial));
        bar.setContentDescription(label);
        line.addView(bar, new LinearLayout.LayoutParams(0, dp(48), 1));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt(key, s.getProgress()).apply();
            }
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (user && DRUMS.backing != null) applyMix(DRUMS.backing);
            }
        });
        return bar;
    }

    private final TextView[] modes = new TextView[3];
    private TextView phraseText, learn;
    private long lastBar = -2;
    private Lead lastLead;
    Lead.Options options() {
        Lead.Options o = new Lead.Options();
        int preset = prefs.getInt("bandPro", -1);
        o.style = prefs.getInt("soloStyle", preset >= 6 ? 1 : 0);
        o.amp = prefs.getInt("soloAmp", Lead.DEFAULT_AMP[o.style]);
        o.length = prefs.getInt("soloLength", 16);
        o.tuning = Tunings.strings(prefs.getInt("tuning",0));
        o.difficulty = prefs.getInt("soloDifficulty", 3);
        o.density = prefs.getInt("soloDensity", 50);
        o.melody = prefs.getInt("soloMelody", 75);
        o.emotion = prefs.getInt("soloEmotion", 75);
        o.space = prefs.getInt("soloSpace", 40);
        o.variation = prefs.getInt("soloVariation", 45);
        o.low = prefs.getInt("soloLow", 5);
        o.high = prefs.getInt("soloHigh", 15);
        o.techniques = prefs.getInt("soloArt", 31);
        o.ending = prefs.getInt("soloEnding", 0);
        o.delay = prefs.getInt("soloDelay", 22);
        o.room = prefs.getInt("soloRoom", 20);
        return o;
    }

    private SeekBar adjustment(LinearLayout body, String label, int value, int min, int max) {
        LinearLayout line = row(body);
        TextView name = text(line, label, 14);
        name.setLayoutParams(new LinearLayout.LayoutParams(dp(110), -2));
        SeekBar slider = new SeekBar(a);
        slider.setContentDescription(label);
        slider.setMin(min);
        slider.setMax(max);
        slider.setProgress(value);
        line.addView(slider, new LinearLayout.LayoutParams(0, dp(46), 1));
        TextView number = text(line, ""+value, 14);
        number.setLayoutParams(new LinearLayout.LayoutParams(dp(36), -2));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { number.setText(""+p); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        return slider;
    }

    private void generator() {
        Lead.Options o = options();
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),0,dp(12),0);
        scroll.addView(body);
        TextView style = button(row(body), Lead.STYLES[o.style]+"  ▾", true, () -> {});
        TextView amp = button(row(body), Lead.AMPS[o.amp]+"  ▾", false, () -> {});
        style.setOnClickListener(v -> new android.app.AlertDialog.Builder(a).setItems(Lead.STYLES,(d,i) -> {
            o.style=i;
            o.amp=Lead.DEFAULT_AMP[i];
            style.setText(Lead.STYLES[i]+"  ▾");
            amp.setText(Lead.AMPS[o.amp]+"  ▾");
        }).show());
        amp.setOnClickListener(v -> new android.app.AlertDialog.Builder(a).setItems(Lead.AMPS,(d,i) -> {
            o.amp=i;
            amp.setText(Lead.AMPS[i]+"  ▾");
        }).show());
        int cycle = a.progression().length * prefs.getInt("backBars",1);
        TextView duration = text(body,"",14);
        Runnable length = () -> duration.setText(tr("Takty po zarovnaní s akordmi · ","Bars aligned with chords · ")
                + Lead.length(cycle,o.length));
        length.run();
        LinearLayout lengths = row(body);
        for (int n : new int[]{4,8,16,32}) button(lengths,""+n,n == o.length,() -> {
            o.length=n;
            for (int i=0; i<4; i++) highlight((TextView)lengths.getChildAt(i), (4<<i)==n);
            length.run();
        });
        SeekBar difficulty = adjustment(body,tr("Náročnosť","Difficulty"),o.difficulty,1,5);
        SeekBar density = adjustment(body,tr("Hustota","Density"),o.density,0,100);
        SeekBar melody = adjustment(body,tr("Melodickosť","Melody"),o.melody,0,100);
        SeekBar emotion = adjustment(body,tr("Výraz","Expression"),o.emotion,0,100);
        SeekBar space = adjustment(body,tr("Pauzy","Space"),o.space,0,100);
        SeekBar variation = adjustment(body,tr("Obmeny","Variation"),o.variation,0,100);
        SeekBar low = adjustment(body,tr("Od pražca","First fret"),o.low,0,10);
        SeekBar high = adjustment(body,tr("Po pražec","Last fret"),o.high,5,15);
        SeekBar delay = adjustment(body,"Delay",o.delay,0,100);
        SeekBar room = adjustment(body,"Reverb",o.room,0,100);
        text(body,tr("Techniky od úrovne 2 · bend a dvojhmat od 3","Techniques from level 2 · bends and double stops from 3"),13);
        LinearLayout pair = null;
        for (int i=1; i<=6; i++) {
            if (i%2==1) pair=row(body);
            CheckBox check = new CheckBox(a);
            check.setText(i==6 ? tr("Dvojhmat","Double stop") : Lead.ART[i]);
            check.setChecked(o.has(i));
            int bit=1<<(i-1);
            check.setOnCheckedChangeListener((v,on) -> o.techniques = on ? o.techniques | bit : o.techniques & ~bit);
            pair.addView(check,new LinearLayout.LayoutParams(0,-2,1));
        }
        String[] variants = {tr("Ponechať motív","Keep motif"),tr("Nový motív","New motif"),
                tr("Iná koncovka","New ending"),tr("Zjednodušiť","Simplify"),tr("Viac emócií","More emotion"),
                tr("Viac energie","More energy"),tr("Rozvinúť motív","Develop motif")};
        int[] variant = {0};
        TextView choose = button(row(body),variants[0]+"  ▾",false,() -> {});
        choose.setOnClickListener(v -> new android.app.AlertDialog.Builder(a).setItems(variants,(d,i) -> {
            variant[0]=i;
            choose.setText(variants[i]+"  ▾");
        }).show());
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(a)
                .setTitle(tr("Generátor sól","Solo generator")).setView(scroll)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(tr("Vytvoriť","Generate"),null).show();
        dialog.getButton(-1).setOnClickListener(v -> {
            if (high.getProgress()-low.getProgress()<5) {
                android.widget.Toast.makeText(a,tr("Rozsah musí pokryť aspoň 6 pražcov.","Select at least six frets."),1).show();
                return;
            }
            int pick = variant[0];
            prefs.edit().putInt("soloStyle",o.style).putInt("soloAmp",o.amp)
                    .putInt("soloLength",pick==6 ? Math.min(32,o.length*2) : o.length)
                    .putInt("soloDifficulty",pick==3 ? 1 : difficulty.getProgress())
                    .putInt("soloDensity",pick==5 ? 100 : density.getProgress())
                    .putInt("soloEmotion",pick==4 ? 100 : emotion.getProgress())
                    .putInt("soloMelody",melody.getProgress()).putInt("soloSpace",space.getProgress())
                    .putInt("soloVariation",variation.getProgress()).putInt("soloArt",o.techniques)
                    .putInt("soloLow",low.getProgress()).putInt("soloHigh",high.getProgress())
                    .putInt("soloDelay",delay.getProgress()).putInt("soloRoom",room.getProgress())
                    .putInt("soloEnding",o.ending+(pick==2 ? 1 : 0)).apply();
            dialog.dismiss();
            changeLead(pick==1 ? 1 : 0);
        });
    }
    private final class Lesson {
        final Dialog dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final Backing band = a.buildBacking();
        final Drums.Sequencer grid = new Drums.Sequencer(null);
        final int[] tuning = Tunings.strings(prefs.getInt("tuning", 0));
        final java.util.List<Integer> bars = new java.util.ArrayList<>();
        final Tuner previous = a.engine.tuner;
        final Runnable tick = this::poll;
        final SoloBoard board=new SoloBoard(a,grid,tuning);
        final TextView[] tabs=new TextView[3], rates=new TextView[3];
        TextView heading, status, replay, action, whole;
        boolean continuous;
        int mistakes, onTime, intervals;
        int mode, streak;
        boolean playing, auto=true;
        int pos, speed = 75, shown = -1;
        boolean ready;
        long deadline;

        void open() {
            if (band.lead == null || a.lesson != null) return;
            if (a.engine.recording() || a.counting || LOOPER.hasLoop() || LOOPER.state() != LoopStation.EMPTY) {
                a.notice(tr("Najprv ukonči nahrávanie alebo looper.", "Finish recording or looping first."), null, null);
                return;
            }
            for (int i = 0; i < band.lead.bars.length; i++)
                if (band.lead.at(i) != null) bars.add(i);
            grid.style = DRUMS.style;
            grid.backing = band;
            a.prepareLesson(dialog);
            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(12),dp(4),dp(12),dp(6));
            root.setBackgroundColor(0xff090c11);
            LinearLayout title = row(root);
            TextView brand = text(title, "FretSnap   /   "+tr("Nauč ma toto sólo","Teach me this solo"),18);
            brand.setTextColor(0xfffafafa);
            brand.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            TextView close = text(title,"×",26);
            close.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(46)));
            close.setTextColor(0xffeff2f7);
            close.setContentDescription(tr("Zavrieť","Close"));
            close.setOnClickListener(v -> dialog.dismiss());
            LinearLayout panels = new LinearLayout(a);
            root.addView(panels,new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout sheet = new LinearLayout(a);
            sheet.setOrientation(LinearLayout.VERTICAL);
            heading = text(sheet,"",15);
            heading.setTextColor(0xffeff2f7);
            sheet.addView(board,new LinearLayout.LayoutParams(-1,0,1));
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            LinearLayout body = new LinearLayout(a);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(4),0,dp(4),0);
            scroll.addView(body);
            panels.setOrientation(LinearLayout.VERTICAL);
            panels.addView(sheet);
            panels.addView(scroll);
            root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                if (r-l==or-ol && b-t==ob-ot) return;
                boolean wide=r-l>b-t;
                panels.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                sheet.setLayoutParams(wide ? new LinearLayout.LayoutParams(0,-1,1)
                        : new LinearLayout.LayoutParams(-1,0,1));
                scroll.setLayoutParams(wide ? new LinearLayout.LayoutParams(Math.min(dp(330),(r-l)*43/100),-1)
                        : new LinearLayout.LayoutParams(-1,Math.min(dp(292),(b-t)*45/100)));
            });
            LinearLayout modes = row(body);
            String[] labels={tr("Učím sa","Learn"),tr("Trénujem","Practice"),tr("Koncert","Concert")};
            for (int i=0;i<3;i++) {
                int k=i;
                tabs[i]=button(modes,labels[i],i==0,() -> {
                    mode=k;
                    streak=0;
                    refresh();
                    runMode();
                });
            }
            status=text(body,tr("Pripravujem zvuk…","Preparing audio…"),17);
            status.setMinHeight(dp(65));
            status.setTextColor(0xffffb142);
            LinearLayout speeds=row(body);
            for (int i=0;i<3;i++) {
                int value=50+i*25;
                rates[i]=button(speeds,value+" %",value==speed,() -> {
                    speed=value;
                    streak=0;
                    if (playing && band.lessonSequence!=null) play(true,true);
                    else runMode();
                });
            }
            LinearLayout transport=row(body);
            TextView back=button(transport,"❮",false,() -> move(-1));
            accent(back,false);
            back.setContentDescription(tr("Späť","Back"));
            replay=button(transport,"",true,this::toggle);
            ((LinearLayout.LayoutParams)replay.getLayoutParams()).weight=2.3f;
            TextView next=button(transport,"❯",false,() -> move(1));
            accent(next,false);
            next.setContentDescription(tr("Ďalej","Next"));
            LinearLayout choices=row(body);
            whole=button(choices,tr("▶ Prehrať celé sólo","▶ Play full solo"),true,() -> play(true,true));
            action=button(choices,"",false,() -> {
                if (!ready) return;
                if (mode==0) {
                    pos=0;
                    mistakes=onTime=intervals=0;
                    continuous=true;
                    listen(-1);
                }
                else if (mode==2) play(true,true);
                else { auto=!auto; streak=0; refresh(); }
            });
            refresh();
            dialog.setContentView(root);
            dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            dialog.setOnDismissListener(d -> {
                stop();
                a.engine.tuner = previous;
                a.lesson = null;
                a.showBacking();
                a.showTools();
            });
            dialog.show();
            draw(bars.get(pos), -1);
            MainActivity.IO.execute(() -> {
                Drums.load(a.getApplicationContext());
                MainActivity.prewarm(band);
                a.ui.post(() -> {
                    if (!dialog.isShowing()) return;
                    ready = true;
                    runMode();
                });
            });
        }

        void accent(TextView view, boolean on) {
            android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
            surface.setCornerRadius(dp(11));
            surface.setColor(on ? 0xffffa51a : 0xff191e26);
            surface.setStroke(dp(1),on ? 0xffffbd53 : 0xff363d48);
            view.setBackground(surface);
            view.setTextColor(on ? 0xff100c06 : 0xffeff2f7);
            view.setSelected(on);
        }

        void refresh() {
            accent(replay,true);
            accent(action,continuous && !playing);
            whole.setVisibility(mode==0 ? View.VISIBLE : View.GONE);
            accent(whole,true);
            whole.setEnabled(ready);
            action.setEnabled(ready);
            for (int i=0;i<3;i++) {
                accent(tabs[i],mode==i);
                accent(rates[i],speed==50+i*25);
            }
            replay.setText(playing ? tr("■  Zastaviť","■  Stop") : mode==2 ? tr("▶  Hrám ja","▶  My turn")
                    : mode==1 ? tr("▶  Trénovať","▶  Practice") : tr("↻  Zopakovať","↻  Replay"));
            action.setText(mode==0 ? tr("Hrám ja od začiatku","I play from start") :
                    mode==2 ? tr("Celé sólo s gitarou","Full solo with lead") :
                    tr("Automatické tempo · ","Auto tempo · ")+(auto ? tr("zapnuté","on") : tr("vypnuté","off")));
        }

        void runMode() {
            if (!ready) return;
            play(mode==2,mode==0);
        }

        void toggle() {
            if (playing) {
                stop();
                status.setText(tr("Zastavené","Stopped"));
            } else runMode();
        }

        void move(int delta) {
            if (mode==2) mode=0;
            streak=0;
            pos=Math.max(0,Math.min(bars.size()-1,pos+delta));
            runMode();
        }

        void stop() {
            a.ui.removeCallbacks(tick);
            a.engine.tuner=null;
            DRUMS.stop();
            DRUMS.backing=null;
            DRUMS.bpm=a.bpm;
            playing=false;
            board.level=0;
            board.active=-1;
            board.cursor=-1;
            shown=-1;
            refresh();
            board.invalidate();
        }

        float tempo() { return a.bpm*speed/100f; }

        void play(boolean full, boolean lead) {
            if (!ready) return;
            stop();
            continuous=false;
            playing=true;
            refresh();
            applyMix(band);
            band.levels[6]=lead ? 1 : 0;
            boolean preview=full && mode==0;
            band.lessonSequence=preview ? bars.stream().mapToInt(Integer::intValue).toArray() : null;
            band.lessonBar=full ? -1 : bars.get(pos);
            band.practiceClick=mode==1;
            band.stopAfterBars=preview ? bars.size() : full ? band.lead.bars.length : 1;
            board.practice=null;
            board.correct=0;
            board.wrong=-1;
            DRUMS.bpm=tempo();
            DRUMS.backing=band;
            DRUMS.start(a,a.output(),Drums.DRUMS,mode!=0);
            deadline=SystemClock.elapsedRealtime()+5000;
            status.setText(mode!=0 ? tr("Odpočet…","Count in…") : tr("Počúvaj…","Listen…"));
            draw(band.scoreBar(0),-1);
            if (mode==1) {
                Lead.Phrase line=board.line;
                double[] times=new double[line.notes.length];
                for (int i=0;i<times.length;i++) times[i]=time(line,i);
                board.practice=new BeatPractice(line.notes,times,tempo());
                input(null);
            }
            poll();
        }

        void result() {
            BeatPractice p=board.practice;
            boolean clean=p.score==p.notes.length && p.mistakes==0;
            streak=clean ? streak+1 : 0;
            if (auto && streak>=3) {
                speed=Math.min(100,speed+10);
                streak=0;
            } else if (auto && !clean) speed=Math.max(50,speed-10);
            stop();
            draw(bars.get(pos),-1);
            status.setText(tr("V rytme ","On time ")+p.score+"/"+p.notes.length+
                    tr("  ·  Chyby ","  ·  Mistakes ")+p.mistakes+"\n"+
                    (auto ? tr("Séria ","Streak ")+streak+"/3  ·  "+speed+" %" : tr("Skús ďalší takt","Try the next bar")));
        }

        void poll() {
            double beat=DRUMS.audibleBeat();
            int beats=grid.beatsPerBar();
            if (Double.isNaN(beat)) {
                if (SystemClock.elapsedRealtime()>deadline) {
                    stop();
                    status.setText(tr("Skontroluj zvukový výstup.","Check audio output."));
                    return;
                }
            } else if (beat>=beats*band.stopAfterBars) {
                if (mode==1) result();
                else if (band.lessonBar>=0) listen(-1);
                else {
                    stop();
                    status.setText(band.lessonSequence!=null ? tr("Celé sólo prehrané","Full solo finished")
                            : tr("Hotovo! Skús vyššie tempo.","Done! Try a faster tempo."));
                }
                return;
            } else if (beat>=0) {
                int bar=band.scoreBar((int)(beat/beats));
                if (band.lessonSequence!=null) pos=(int)(beat/beats);
                Lead.Phrase phrase=band.lead.at(bar);
                int active=-1;
                if (phrase!=null) for (int i=0;i<phrase.notes.length;i++)
                    if (time(phrase,i)<=beat%beats && beat%beats<time(phrase,i+1)) active=i;
                int key=bar*10+active+1;
                if (shown!=key) {
                    shown=key;
                    draw(bar,active);
                    status.setText(active>=0 ? prompt(phrase,active) :
                            phrase==null ? tr("Hraj ty","Your turn") : tr("Pauza","Rest"));
                }
                board.cursor=(float)((beat%beats)/beats);
                board.invalidate();
            }
            a.ui.postDelayed(tick,25);
        }

        double time(Lead.Phrase phrase,int i) {
            return grid.time(phrase.step(i,grid.beatsPerBar()*grid.perBeat()));
        }

        void draw(int bar,int active) {
            board.bar=bar;
            board.count=band.lead.bars.length;
            board.line=band.lead.at(bar);
            board.active=active;
            heading.setText(tr("Takt ","Bar ")+(bar+1)+" / "+board.count+"   ·   "+speed+"%   ·   "+Math.round(tempo())+" BPM");
            board.invalidate();
        }

        String prompt(Lead.Phrase p,int i) {
            int s=p.strings[i], fret=p.notes[i]-tuning[s];
            String art=p.art[i]==6 ? tr("Dvojhmat","Double stop") : Lead.ART[p.art[i]];
            if (p.art[i]==6 && mode!=2) art=tr("iba horný tón","top note only");
            return Tunings.note(p.notes[i])+"  "+art+"\n"+tr("Struna ","String ")+(6-s)+tr("  ·  pražec ","  ·  fret ")
                    +(p.art[i]==1 ? (fret-2)+" ↗ " : "")+fret;
        }

        void listen(int previousPitch) {
            if (!ready) return;
            stop();
            int bar=bars.get(pos);
            Lead.Phrase phrase=band.lead.at(bar);
            long[] offsets=new long[phrase.notes.length];
            for (int i=1;i<offsets.length;i++)
                offsets[i]=Math.round((time(phrase,i)-time(phrase,0))*60000/tempo());
            SoloAttempt attempt=new SoloAttempt(phrase.notes,offsets,previousPitch);
            guide(attempt,-1);
            input(attempt);
        }

        void input(SoloAttempt attempt) {
            Tuner tuner=new Tuner();
            tuner.a4=prefs.getInt("a4",440);
            tuner.listener=(pitch,db) -> {
                long now=SystemClock.elapsedRealtime();
                double beat=attempt==null ? 0 : DRUMS.audibleBeat();
                int midi=pitch!=null && db>-55 && Math.abs(pitch.cents)<=40 ? pitch.midi : -1;
                a.ui.post(() -> {
                    if (!dialog.isShowing() || a.engine.tuner!=tuner) return;
                    board.level=(float)Math.max(0,Math.min(1,(db+65)/60));
                    board.invalidate();
                    if (attempt==null) {
                        int target=board.practice.hear(midi,beat);
                        if (target>=0) board.wrong=board.practice.hits[target] ? -1 : target;
                    } else if (attempt.accept(midi,now)) guide(attempt,midi);
                });
            };
            a.engine.tuner=tuner;
        }

        void guide(SoloAttempt attempt,int heard) {
            draw(bars.get(pos),attempt.done() ? -1 : attempt.index);
            board.correct=attempt.index;
            board.wrong=-1;
            if (attempt.done()) {
                a.engine.tuner=null;
                board.level=0;
                if (continuous) {
                    mistakes+=attempt.missed;
                    onTime+=attempt.timed;
                    intervals+=attempt.index-1;
                    if (pos+1<bars.size()) {
                        pos++;
                        listen(heard);
                        return;
                    }
                    continuous=false;
                    refresh();
                    status.setText(tr("Celé sólo · chyby ","Full solo · mistakes ")+mistakes+
                            tr("  ·  V rytme ","  ·  On time ")+onTime+"/"+intervals);
                    return;
                }
                status.setText(tr("Chyby ","Mistakes ")+attempt.missed+tr("  ·  V rytme ","  ·  On time ")
                        +attempt.timed+"/"+(attempt.index-1)+"\n"
                        +(pos==bars.size()-1 ? tr("Skús koncert!","Try concert mode!") : tr("Zopakuj alebo prejdi ďalej.","Replay or continue.")));
                return;
            }
            if (heard>=0 && (attempt.index==0 || heard!=attempt.notes[attempt.index-1])) board.wrong=attempt.index;
            board.cursor=board.position(attempt.index);
            status.setText((board.wrong>=0 ? Tunings.note(heard)+" → " : (continuous ? tr("Počúvam · ","Listening · ") : tr("Zahraj ","Play ")))+prompt(board.line,attempt.index));
        }
    }

    private void selectLead(int mode, int seed) {
        prefs.edit().putInt("leadMode", mode).putInt("leadSeed", seed).apply();
        a.backingChanged();
    }

    private void setupLead(LinearLayout mixer) {
        text(mixer, tr("Gitarové sólo", "Lead guitar"), 19);
        button(row(mixer), tr("Generátor sól · štýl a zvuk","Solo generator · style and tone"), true, this::generator);
        LinearLayout line = row(mixer);
        String[] names = {tr("Vypnuté", "Off"), tr("Slučka", "Loop"), tr("Striedať", "Trade")};
        for (int i = 0; i < names.length; i++) {
            int mode = i;
            modes[i] = button(line, names[i], false,
                    () -> selectLead(mode, prefs.getInt("leadSeed", 1)));
        }
        line = row(mixer);
        button(line, tr("Predošlá fráza", "Previous phrase"), false, () -> changeLead(-1));
        button(line, tr("Nová fráza", "New phrase"), true, () -> changeLead(1));
        phraseText = text(mixer, "", 15);
        learn = button(row(mixer), tr("Nauč ma toto sólo", "Teach me this solo"), true, () -> new Lesson().open());
    }

    private void changeLead(int delta) {
        int mode = prefs.getInt("leadMode", Lead.OFF);
        selectLead(mode == Lead.OFF ? Lead.LOOP : mode, Math.max(1, prefs.getInt("leadSeed", 1) + delta));
    }

    void showLead(Backing band) {
        if (prefs.getInt("leadMode", Lead.OFF) == Lead.OFF) return;
        double beat = DRUMS.audibleBeat();
        long bar = Double.isNaN(beat) || beat < 0 ? -1 : (long) (beat / DRUMS.beatsPerBar());
        Lead lead = band == null ? null : band.lead;
        if (bar == lastBar && lead == lastLead) return;
        lastBar = bar;
        lastLead = lead;
        String title = tr("Fráza ", "Phrase ") + prefs.getInt("leadSeed", 1) + "   ·   ";
        if (lead == null || bar < 0) {
            phraseText.setText(title + (prefs.getInt("leadMode", 0) == Lead.TRADE
                    ? tr("2 takty sólo, 2 takty ty", "2 bars lead, 2 bars you")
                    : tr("Opakovať s kapelou", "Repeat with band")));
            return;
        }
        Lead.Phrase phrase = lead.at(bar);
        if (phrase == null) {
            phraseText.setText(title + tr("Teraz hráš ty", "Your turn") + "   " + (bar % 4 - 1) + "/2");
            return;
        }
        int[] tuning = Tunings.strings(prefs.getInt("tuning", 0));
        StringBuilder notes = new StringBuilder(title);
        StringBuilder tab = new StringBuilder();
        for (int i = 0; i < phrase.notes.length; i++) {
            int midi = phrase.notes[i];
            notes.append(Tunings.note(midi)).append("  ");
            int string = phrase.strings[i];
            tab.append(6 - string).append('/').append(midi - tuning[string]).append("   ");
        }
        phraseText.setText(notes + "\n" + tr("Struna/pražec  ", "String/fret  ") + tab);
    }

    private void setupMixer() {
        a.findViewById(R.id.proPreset).setOnClickListener(v -> pickPreset());
        LinearLayout mixer = a.findViewById(R.id.mixer);
        setupLead(mixer);
        text(mixer, tr("Mixér", "Mixer"), 20);
        String[] names = {tr("Bicie", "Drums"), tr("Basa", "Bass"), tr("Klavír", "Piano"),
                tr("Gitara", "Guitar"), tr("Perkusie", "Percussion"), "Organ", tr("Sólo", "Lead")};
        int[] initial = {85, 85, 75, 65, 75, 55, 85};
        for (int i = 0; i < names.length; i++) {
            int channel = i;
            LinearLayout line = channels[i] = row(mixer);
            String key = "muteBand" + i;
            levels[i] = slider(line, names[i], "gainBand" + i, initial[i], 70);
            mute[i] = text(line, "M", 15);
            solo[i] = text(line, "S", 15);
            mute[i].setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(44)));
            solo[i].setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(44)));
            mute[i].setContentDescription(tr("Stíšiť ", "Mute ") + names[i]);
            solo[i].setContentDescription("Solo " + names[i]);
            mute[i].setOnClickListener(v -> {
                prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
                soloMask &= ~(1 << channel);
                updateMix();
            });
            solo[i].setOnClickListener(v -> {
                soloMask ^= 1 << channel;
                prefs.edit().putBoolean(key, false).apply();
                updateMix();
            });
        }
        expression = new LinearLayout(a);
        expression.setOrientation(LinearLayout.VERTICAL);
        mixer.addView(expression, -1, -2);
        String[] labels = {tr("Dynamika", "Dynamics"), tr("Humanizácia", "Humanize"), tr("Variácie", "Variations"), "Swing"};
        int[] defaults = {65, 60, 70, 0};
        for (int i = 0; i < labels.length; i++)
            feel[i] = slider(row(expression), labels[i], "feel" + i, defaults[i], 96);
        showPreset();
    }

    void configure(int[] tuning, int tonic, int scale, int position) {
        String id = "lesson." + tonic + "." + scale + "." + position + "." + prefs.getInt("tuning", 0);
        if (id.equals(key)) return;
        stop();
        key = id;
        strings = tuning;
        root = tonic;
        type = scale;
        from = position;
        diagonalStart = prefs.getInt(id + ".start", -1);
        diagonalEnd = prefs.getInt(id + ".end", 0);
        board();
        menu();
    }

    private ScaleSession lesson(int mode) {
        return diagonalStart < 0 ? new ScaleSession(strings, root, type, from, mode)
                : new ScaleSession(strings, root, type, diagonalStart, diagonalEnd, mode);
    }

    private void board() {
        route = diagonalStart < 0 ? null : lesson(0);
        neck.set(strings, root, Scales.notes(root, type), from);
        neck.route(route);
        neck.getLayoutParams().height = dp(route == null ? 254 : 340);
        neck.requestLayout();
    }

    private void chooseEnds() {
        boolean[] notes = Scales.notes(root, type);
        java.util.ArrayList<ScaleSession> choices = new java.util.ArrayList<>();
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        for (int start = 0; start < Scales.FRETS; start++) {
            if (!notes[(strings[0] + start) % 12]) continue;
            for (int end = start + 1; end <= Scales.FRETS; end++) {
                if (!notes[(strings[5] + end) % 12]) continue;
                try {
                    ScaleSession path = new ScaleSession(strings, root, type, start, end, 0);
                    int rank = start == 5 && end == 12 ? 0 : choices.size();
                    choices.add(rank, path);
                    labels.add(rank, start + "  " + Tunings.note(strings[0] + start)
                            + "    →    " + end + "  " + Tunings.note(strings[5] + end));
                } catch (IllegalArgumentException gap) {
                    // This fret span cannot cover every scale tone in this tuning.
                }
            }
        }
        new android.app.AlertDialog.Builder(a)
                .setTitle(tr("Pražce · 6. → 1. struna", "Frets · string 6 → 1"))
                .setItems(labels.toArray(new String[0]), (dialog, i) -> {
                    java.util.List<ScaleSession.Note> path = choices.get(i).notes;
                    diagonalStart = path.get(0).fret;
                    diagonalEnd = path.get(path.size() - 1).fret;
                    savePath();
                }).setNeutralButton(tr("Bez diagonály", "No diagonal"), (dialog, i) -> {
                    diagonalStart = -1;
                    savePath();
                }).show();
    }

    private void savePath() {
        prefs.edit().putInt(key + ".start", diagonalStart).putInt(key + ".end", diagonalEnd).apply();
        board();
        menu();
    }

    private void header() {
        coach.removeAllViews();
        chord = text(coach, "", 16);
        chord.setOnClickListener(v -> a.backingPlay());
        lastChord = -2;
        chord(DRUMS.backing, DRUMS.chordNow());
    }

    void chord(Backing band, int index) {
        if (chord == null) return;
        if (large != null) large.setChord(band != null && index >= 0 && index < band.roots.length
                ? Backing.tones(band.roots[index], band.kinds[index]) : new boolean[12]);
        if (index == lastChord && band == lastBand) return;
        lastChord = index;
        lastBand = band;
        chord.setVisibility(band == null ? View.GONE : View.VISIBLE);
        if (band == null) return;
        StringBuilder line = new StringBuilder("■  ");
        for (int i = 0; i < band.roots.length; i++) {
            String name = Backing.name(band.roots[i], band.kinds[i]);
            line.append(i == index ? "  【" + name + "】  " : "  " + name + "  ");
        }
        chord.setText(line);
    }

    private Backing lastBand;

    private void menu() {
        header();
        String path = route == null ? "" : "   " + diagonalStart + " → " + diagonalEnd;
        button(row(coach), tr("Diagonála", "Diagonal") + path, route != null, this::chooseEnds);
        LinearLayout line = row(coach);
        String[] modes = {tr("Nahor", "Up"), tr("Nadol", "Down"), tr("Oboma smermi", "Both ways")};
        for (int i = 0; i < modes.length; i++) {
            int mode = i;
            button(line, modes[i], direction == i, () -> {
                direction = mode;
                prefs.edit().putInt("coachDirection", mode).apply();
                menu();
            });
        }
        CheckBox speed = new CheckBox(a);
        speed.setText(tr("Po bezchybnom kole +5 BPM", "Perfect round +5 BPM"));
        speed.setChecked(auto);
        speed.setOnCheckedChangeListener((v, checked) -> {
            auto = checked;
            prefs.edit().putBoolean("coachAuto", checked).apply();
        });
        coach.addView(speed);
        line = row(coach);
        button(line, tr("Trénovať", "Train"), true, this::start);
        button(line, tr("Výsledky", "Results"), false, this::results);
        button(line, tr("Zväčšiť", "Expand"), false, this::expand);
        if (route != null) {
            StringBuilder tab = new StringBuilder();
            int last = -1;
            for (ScaleSession.Note n : lesson(direction).notes) {
                if (last != n.string) {
                    if (last >= 0) tab.append("   ");
                    tab.append(Scales.name(strings[n.string])).append(" ");
                } else tab.append("–");
                tab.append(n.fret);
                last = n.string;
            }
            text(coach, tab.toString(), 14);
        }
        text(coach, tr("Modrá · základ     Zlatá · akord     Zelená · hráš",
                "Blue · root     Gold · chord     Green · played"), 12);
    }

    private void expand() {
        Dialog dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        expanded = dialog;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        button(row(box), tr("Zavrieť", "Close"), false, dialog::dismiss);
        large = new ScaleView(a, null);
        large.set(strings, root, Scales.notes(root, type), from);
        large.route(route);
        if (running) {
            ScaleSession.Note n = session.notes.get(session.index);
            large.target(n.string, n.fret);
        }
        box.addView(large, new LinearLayout.LayoutParams(-1, 0, 1));
        dialog.setContentView(box);
        dialog.setOnDismissListener(d -> {
            large = null;
            expanded = null;
        });
        dialog.show();
        a.backingTick();
    }

    private void start() {
        session = lesson(direction);
        elapsed = 0;
        startBpm = a.bpm;
        resume();
    }

    private void resume() {
        if (a.player != null) a.stopPlaying();
        if (!DRUMS.running() && !LOOPER.hasLoop()) {
            a.rhythm(Drums.CLICK);
            ownClick = true;
            a.showTools();
        }
        running = true;
        started = SystemClock.elapsedRealtime();
        header();
        target = text(coach, "", 27);
        feedback = text(coach, "", 15);
        upcoming = text(coach, "", 15);
        next();
        coach.post(() -> {
            android.widget.ScrollView panel = a.findViewById(R.id.panels);
            panel.smoothScrollTo(0, ((View) coach.getParent()).getTop() + coach.getTop());
        });
        LinearLayout line = row(coach);
        button(line, tr("Pozastaviť", "Pause"), true, this::pause);
        button(line, tr("Zväčšiť", "Expand"), false, this::expand);
        button(line, tr("Ukončiť", "Finish"), false, this::finish);
    }

    private void next() {
        ScaleSession.Note note = session.notes.get(session.index);
        target.setText(Tunings.note(note.midi) + "     " + (session.index + 1) + "/" + session.notes.size());
        target.setTextColor(0xFFFFB928);
        feedback.setText(tr("Struna ", "String ") + (6 - note.string) + " · " + Tunings.note(strings[note.string])
                + "   " + tr("pražec ", "fret ") + note.fret);
        StringBuilder sequence = new StringBuilder();
        for (int i = session.index; i < Math.min(session.notes.size(), session.index + 5); i++) {
            if (i > session.index) sequence.append("  →  ");
            sequence.append(Tunings.note(session.notes.get(i).midi));
        }
        upcoming.setText(sequence);
        neck.target(note.string, note.fret);
        if (large != null) large.target(note.string, note.fret);
    }

    void pitch(int midi, long now) {
        neck.heard(midi);
        if (large != null) large.heard(midi);
        if (!running) return;
        int result = session.feed(midi, now);
        if (result < 0) {
            target.setTextColor(0xFFFF5454);
            feedback.setText(tr("Zaznelo ", "Heard ") + Tunings.note(midi) + tr(" · skús znova", " · try again"));
        } else if (result > 0) {
            if (session.done()) finish();
            else next();
        }
    }

    void stop() {
        if (running) elapsed += SystemClock.elapsedRealtime() - started;
        running = false;
        neck.target(-1, -1);
        if (expanded != null) expanded.dismiss();
        if (ownClick && DRUMS.playing(Drums.CLICK)) {
            a.rhythmOff();
            a.showTools();
        }
        ownClick = false;
    }

    void pause() {
        if (!running) return;
        stop();
        header();
        LinearLayout line = row(coach);
        button(line, tr("Pokračovať", "Resume"), true, this::resume);
        button(line, tr("Ukončiť", "Finish"), false, this::finish);
    }

    private String history() {
        return key + "." + direction + "." + diagonalStart + "." + (route == null ? 0 : diagonalEnd) + ".";
    }

    private void finish() {
        stop();
        if (session.attempts == 0) {
            menu();
            return;
        }
        String k = history();
        SharedPreferences.Editor e = prefs.edit().putInt(k + "score", session.percent())
                .putInt(k + "best", session.best).putLong(k + "time", elapsed)
                .putInt(k + "hits", session.index).putInt(k + "total", session.attempts);
        if (session.done() && a.bpm == startBpm) {
            String day = k + LocalDate.now();
            e.putInt(day, Math.max(startBpm, prefs.getInt(day, 0)));
            e.remove(k + LocalDate.now().minusDays(7));
            if (auto && session.percent() == 100 && !LOOPER.hasLoop() && LOOPER.state() == LoopStation.EMPTY
                    && startBpm < 300) a.setBpm(startBpm + 5);
        }
        e.apply();
        results();
    }

    private void results() {
        header();
        String k = history();
        text(coach, tr("Výsledky", "Results") + " · " + Scales.name(root) + " " + Scales.NAMES[type], 16);
        if (prefs.contains(k + "score")) {
            coach.addView(new Score(prefs.getInt(k + "score", 0)), -1, dp(135));
            text(coach, tr("Správne tóny ", "Correct notes ") + prefs.getInt(k + "hits", 0) + "/" + prefs.getInt(k + "total", 0)
                    + "   ·   " + MainActivity.clock(prefs.getLong(k + "time", 0))
                    + tr("   ·   Séria ", "   ·   Streak ") + prefs.getInt(k + "best", 0), 15);
            text(coach, tr("Dokončené kolá · najvyššie BPM", "Completed rounds · highest BPM"), 13);
            coach.addView(new Week(k), -1, dp(100));
        } else text(coach, tr("Zatiaľ bez výsledkov", "No results yet"), 16);
        LinearLayout line = row(coach);
        button(line, tr("Cvičiť znova", "Train again"), true, this::start);
        button(line, tr("Späť", "Back"), false, this::menu);
    }

    private final class Score extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int percent;
        private final String label;

        Score(int percent) {
            super(a);
            this.percent = percent;
            label = percent + " %";
            setContentDescription(label);
        }

        protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f, y = getHeight() / 2f, radius = Math.min(x, y) - dp(9);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(8));
            paint.setColor(0x44808080);
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(0xFF25BA8B);
            canvas.drawArc(x - radius, y - radius, x + radius, y + radius, -90, percent * 3.6f, false, paint);
            paint.setTextSize(dp(26));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Look.color(a, android.R.attr.textColorPrimary));
            canvas.drawText(label, x, y + dp(9), paint);
        }
    }

    private final class Week extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int[] bpm = new int[7];
        final String[] days = new String[7];
        int max = 1;

        Week(String prefix) {
            super(a);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(12));
            Locale lang = Locale.forLanguageTag(Tr.en ? "en" : "sk");
            for (int i = 0; i < 7; i++) {
                LocalDate date = LocalDate.now().minusDays(6 - i);
                days[i] = date.getDayOfWeek().getDisplayName(TextStyle.SHORT, lang);
                bpm[i] = prefs.getInt(prefix + date, 0);
                max = Math.max(max, bpm[i]);
            }
        }

        protected void onDraw(Canvas canvas) {
            float step = getWidth() / 7f;
            for (int i = 0; i < 7; i++) {
                float x = step * (i + 0.5f), base = getHeight() - dp(22);
                float y = base - bpm[i] * (base - dp(22)) / max;
                paint.setColor(Look.accent(a));
                canvas.drawRoundRect(x - step / 4, y, x + step / 4, base, dp(4), dp(4), paint);
                paint.setColor(Look.color(a, android.R.attr.textColorPrimary));
                canvas.drawText(days[i], x, getHeight() - dp(4), paint);
                canvas.drawText(bpm[i] == 0 ? "–" : String.valueOf(bpm[i]), x, y - dp(5), paint);
            }
        }
    }
}
