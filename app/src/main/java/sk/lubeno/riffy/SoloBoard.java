package sk.lubeno.riffy;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Tab positions are measured in sequencer steps, fret positions in the selected tuning. */
final class SoloBoard extends View {
    private static final int GOLD=0xffffa51a, GREEN=0xff41df94, INK=0xff11151b, WHITE=0xffeef1f7;
    private static final String[] SYMBOL = {"","b","~","/","h","p",""};
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Drums.Sequencer grid;
    final int[] tuning;
    Lead.Phrase line;
    BeatPractice practice;
    int active=-1, correct, wrong=-1, bar, count;
    float cursor=-1, level;

    SoloBoard(Context context, Drums.Sequencer grid, int[] tuning) {
        super(context);
        this.grid=grid;
        this.tuning=tuning;
        brush.setTypeface(Typeface.DEFAULT_BOLD);
        brush.setTextAlign(Paint.Align.CENTER);
    }

    private void label(Canvas c, String text, float x, float y, float size, int color) {
        brush.setColor(color);
        brush.setTextSize(size);
        c.drawText(text,x,y-(brush.ascent()+brush.descent())/2,brush);
    }

    private void box(Canvas c,float x,float y,float right,float bottom,float radius,int color) {
        brush.setColor(color);
        c.drawRoundRect(x,y,right,bottom,radius,radius,brush);
    }

    float position(int i) {
        int steps=grid.beatsPerBar()*grid.perBeat();
        return grid.perBeat()==3 ? line.step(i,steps)/(float)steps : line.rhythm[i]/8f;
    }

    @Override protected void onDraw(Canvas c) {
        float w=getWidth(), h=getHeight(), u=Math.min(w/340,h/300);
        float top=h*.117f, dy=h*.066f, left=w*.083f, right=w*.975f;
        int beats=grid.beatsPerBar(), per=grid.perBeat(), steps=beats*per;
        int ticks=per==3 ? steps : 8;
        float cell=(right-left)/ticks;
        for (int i=0; i<count; i++)
            box(c,w*i/count,0,w*(i+1)/count-2*u,4*u,2*u,i<=bar ? GOLD : 0xff343b45);
        box(c,0,h*.04f,w,h*.493f,12*u,INK);
        for (int i=0; i<ticks; i++) {
            String beat=beats==4 ? (i%2==0 ? ""+(i/2+1) : "+") : per==3 ? ""+(i+1) : "·";
            label(c,beat,left+cell*(i+.5f),h*.071f,12*u,0xffa4acb9);
        }
        for (int s=0; s<6; s++) {
            float y=top+s*dy;
            label(c,""+(s+1),left*.45f,y,12*u,0xffafb8c5);
            box(c,left,y,right,y+u,0,0xff76808e);
        }
        if (cursor>=0) {
            float cx=left+cursor*(right-left);
            box(c,cx,top-dy*.48f,Math.min(right,cx+cell),top+dy*5.5f,5*u,0x55ff9d00);
            box(c,cx,top-dy*.48f,cx+2*u,top+dy*5.5f,u,GOLD);
        }
        int lo=15, hi=0;
        if (line!=null) for (int i=0; i<line.notes.length; i++) {
            int s=line.strings[i], fret=line.notes[i]-tuning[s];
            float x=left+cell*.5f+(right-left)*position(i);
            x=Math.min(right-cell*.38f,x);
            int color=i==wrong ? 0xffff6363 : (i<correct || (practice!=null && practice.hits[i])) ? GREEN : i==active ? GOLD : WHITE;
            int extra=line.second[i]==0 ? fret : line.second[i]-tuning[s-1];
            lo=Math.min(lo,Math.min(line.art[i]==1 ? fret-2 : fret,extra));
            hi=Math.max(hi,Math.max(fret,extra));
            String mark=SYMBOL[line.art[i]];
            if (line.art[i]==1) mark=(fret-2)+"b";
            float y=top+(5-s)*dy;
            float size=Math.min(dy*.87f,cell/(.65f*(mark.length()+2)));
            box(c,x-cell*.45f,y-dy*.46f,x+cell*.45f,y+dy*.46f,5*u,INK);
            label(c,mark+fret,x,y,size,color);
            if (line.second[i]!=0) label(c,""+extra,x,y+dy,size,color);
        }
        int first=Math.max(0,Math.min(lo,Math.min(8,(lo+hi-7)/2)));
        int span=Math.max(8,hi-first+1);
        float fw=w/span, neck=h*.55f, gap=h*.056f;
        box(c,0,neck-gap*.5f,w,neck+5.5f*gap,8*u,0xff261e1b);
        for (int i=0; i<span; i++) {
            int f=first+i;
            float x=(i+.5f)*fw;
            label(c,""+f,x,h*.902f,13*u,WHITE);
            box(c,x+fw/2-2*u,neck-gap*.5f,x+fw/2,neck+5.5f*gap,0,0xffb7aca0);
            brush.setColor(0xff9c9189);
            if (f==3 || f==5 || f==7 || f==9 || f==15) c.drawCircle(x,neck+gap*2.5f,3*u,brush);
            if (f==12) for (int k=1;k<=3;k+=2) c.drawCircle(x,neck+gap*(k+.5f),3*u,brush);
        }
        for (int i=0; i<6; i++)
            box(c,0,neck+gap*i,w,neck+gap*i+u*(1+i*.25f),0,0xffdfd7cc);
        if (line!=null && active>=0) {
            for (int i=Math.min(active+2,line.notes.length-1);i>=active;i--) {
                int s=line.strings[i];
                brush.setColor(i==active ? GOLD : 0x99a6bed6);
                c.drawCircle((line.notes[i]-tuning[s]-first+.5f)*fw,neck+(5-s)*gap,
                        gap*(i==active ? .53f : .28f),brush);
                if (line.second[i]!=0) c.drawCircle((line.second[i]-tuning[s-1]-first+.5f)*fw,
                        neck+(6-s)*gap,gap*.48f,brush);
            }
        }
        for (int i=0;i<24;i++) box(c,w*i/24,h*.969f,w*(i+1)/24-2*u,h*.983f,u,i<level*24 ? GREEN : 0xff29323a);
    }
}
