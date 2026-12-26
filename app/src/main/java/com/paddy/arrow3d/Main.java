package com.paddy.arrow3d;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import java.util.*;
import static com.paddy.arrow3d.Board.*;

public class Main extends ComponentActivity {
    Puzzle game;
    public void onCreate(Bundle state){
        super.onCreate(state);
        game=new Puzzle(this);
        if(Build.VERSION.SDK_INT>=35){
            android.widget.FrameLayout content=new android.widget.FrameLayout(this);
            content.setBackgroundColor(0xff10152b);
            content.addView(game);
            content.setOnApplyWindowInsetsListener((view,insets)->{
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return WindowInsets.CONSUMED;
            });
            setContentView(content);
        }else{
            getWindow().setStatusBarColor(0xff10152b);
            getWindow().setNavigationBarColor(0xff10152b);
            setContentView(game);
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (game.menu == Puzzle.GAME_OVER) return;
                if (game.menu == Puzzle.SETTINGS_MENU) {
                    game.closeSettings();
                } else if (game.menu != 0 && game.menu != 3) {
                    game.menu = 0;
                    game.invalidate();
                } else {
                    setEnabled(false);
                    try {
                        getOnBackPressedDispatcher().onBackPressed();
                    } finally {
                        setEnabled(true);
                    }
                }
            }
        });
    }
}
class Puzzle extends View {
    private static final int FREE_BOOSTERS = 3;
    private static final float MIN_FACING = .005f;
    private static final long SURFACE_TURN_MS = 520;
    private static final float OVERVIEW_PITCH = (float)Math.toRadians(16);
    private static final float HALF_TURN = (float)Math.PI;
    private static final float QUARTER_TURN = HALF_TURN/2;
    static final int SETTINGS_MENU = 5;
    private static final String TRANSPARENCY_ENABLED_KEY = "cubeTransparencyEnabled";
    private static final String TRANSPARENCY_PERCENT_KEY = "cubeTransparencyPercent";
    private static final int DEFAULT_TRANSPARENCY = 30;
    private static final int REAR_ARROW_COLOR = 0xff757981;
    private static final int REAR_ARROW_ALPHA = 160;
    private static final float SLIDER_LEFT = 50;
    private static final float SLIDER_RIGHT = 310;
    private static final String BOOSTERS_KEY = "boosters_level_";
    private static final long BOOST_ESCAPE_MS = 400;
    private static final long ESCAPE_MS = 600;
    private static final float BUBBLE_SPACING = .20f;
    private static final long BUBBLE_LIFETIME_MS = 285;
    private static final int[] BUBBLE_COLORS = {
            0xffed5194, 0xff1695a4, 0xffc19249, 0xff9c66da, 0xff55b994
    };
    private static final int PORCELAIN = 1;
    private static final int RANDOM_THEME = 5;
    private static final int THEME_ROW_TOP = -115;
    private static final int THEME_ROW_SPACING = 54;
    // Background, halo, surface, ink, accent, panel, text, secondary
    final int[][] palettes={
            {0xff0b1026,0xff293768,0xff263862,0xff87fff2,0xff68f3ce,0xff202b4b,0xfff6f9ff,0xffabbae0},
            {0xffd9daff,0xffffffff,0xfff8f7ff,0xff0d193e,0xff7224dc,0xfff7f6ff,0xff12193a,0xff434572},
            {0xff1e102d,0xff502665,0xff412758,0xffffbae3,0xffffaa75,0xff412545,0xfffff6fc,0xffd9afd5},
            {0xff061f21,0xff125056,0xff16494a,0xffc2ff9a,0xffc3fa75,0xff153d40,0xfff5ffef,0xff96c8bf},
            {0xff101122,0xff27294c,0xff29294a,0xff98eaff,0xffa8abff,0xff252641,0xffffffff,0xffb7b6da}};
    final int[] rainbow={0xff74ffde,0xfff78edb,0xff7dcfff,0xffffda74,0xffb39aff};
    final String[] titles={"Aurora","Porcelain","Sunset","Forest","Prism","Random"};
    private final Random themeRandom=new Random();
    private int themeChoice;
    private static final String COLORFUL_ARROWS_KEY = "colorfulArrows";
    private static final float SETTINGS_HEIGHT = 190f;
    private static final int[] LIGHT_BOARD_INK = {
            0xff086b68, 0xffac2963, 0xff19599a, 0xff985000, 0xff673ea2
    };
    private boolean colorfulArrows;
    private boolean transparencyEnabled,adjustingTransparency;
    private int transparencyPercent;

    int[] col;
    SharedPreferences prefs;
    Paint paint=new Paint(3);
    private final Paint facePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    Path line=new Path();
    Matrix mat=new Matrix(), inverse=new Matrix();
    float[] m={0,0,0,0,0,0,0,0,1},point=new float[2],right=new float[3],up=new float[3],eye=new float[3];
    float unit,height,cy,scale,yaw,pitch,zoom,vx,vy;
    long now,last,born,won,notice;
    private long turnStarted;
    private float turnStartZoom;
    private float turnStartYaw,turnStartPitch,turnEndYaw,turnEndPitch;
    boolean active;
    Board b;
    Arrow hint;

    private Arrow firstBoost, secondBoost;
    int level,unlocked,left,theme,menu,page,mistakes;
    float pageOffset;
    long slideStart;
    int tappedLevel=-1, levelTapCount;
    int boosters;
    String message="";
    Shader bg;
    Canvas c;
    Comparator<Tile> order=new Comparator<Tile>(){
        public int compare(Tile a,Tile b){return Float.compare(a.depth,b.depth);}
    };
    Puzzle(Context ctx){
        super(ctx);
        prefs=ctx.getSharedPreferences("progress",0);
        clicks=prefs.getBoolean("hudClicks",false);
        unlocked=prefs.getInt("max",0);
        transparencyEnabled=prefs.getBoolean(TRANSPARENCY_ENABLED_KEY,true);
        transparencyPercent=prefs.getInt(TRANSPARENCY_PERCENT_KEY,DEFAULT_TRANSPARENCY);
        themeChoice=prefs.getInt("theme",RANDOM_THEME);
        theme=themeChoice==RANDOM_THEME?prefs.getInt("randomTheme",PORCELAIN):themeChoice;
        boosters=FREE_BOOSTERS;
        applyTheme(theme);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
        facePaint.setStrokeJoin(Paint.Join.ROUND);
        load(prefs.getInt("level",0),false);
    }

    void reset() {
        yaw = .71f;
        pitch = .54f;
        zoom = 1;
        vx = vy = 0;
        hint = null;

        firstBoost = secondBoost = null;

        cancelSurfaceTurn();
    }

    void applyTheme(int palette){
        theme=palette;col=palettes[palette];bg=null;
        colorfulArrows=prefs.getBoolean(COLORFUL_ARROWS_KEY,theme==4);
    }
    void chooseRandomTheme(){
        int palette=themeRandom.nextInt(palettes.length-1);
        applyTheme(palette>=theme?palette+1:palette);
    }
    void saveTheme(){
        prefs.edit().putInt("theme",themeChoice).putInt("randomTheme",theme)
                .putInt("randomThemeLevel",level).apply();
    }
    void load(int l,boolean restart){
        boolean newGame=b!=null||prefs.getInt("randomThemeLevel",-1)!=l;
        level=l;
        boosters=restart?FREE_BOOSTERS:Math.max(0,Math.min(FREE_BOOSTERS,
                prefs.getInt(BOOSTERS_KEY+l,FREE_BOOSTERS)));
        if(themeChoice==RANDOM_THEME&&newGame){
            chooseRandomTheme();
            saveTheme();
        }
        b=new Board(l);left=b.arrows.size();menu=0;won=0;notice=0;
        born=SystemClock.uptimeMillis();reset();
        String save=restart?"":prefs.getString("map"+l,"");
        lives=restart?3:Math.max(0,Math.min(3,prefs.getInt("lives_"+l,3)));
        blinkStart=-1;
        if(lives==0)menu=GAME_OVER;
        mistakes=restart?0:prefs.getInt("errors"+l,0);
        for(Arrow a:b.arrows)if(a.id<save.length()&&save.charAt(a.id)=='1'){a.gone=true;left--;}
        persist();invalidate();
    }
    void persist(){
        StringBuilder s=new StringBuilder();
        if(left>0)for(Arrow a:b.arrows)s.append(a.gone?'1':'0');
        prefs.edit().putString("map"+level,s.toString()).putInt("max",unlocked)
                .putInt("level",left==0?Math.min(level+1,COUNT-1):level)
                .putInt("lives_"+level,left==0?3:lives)
                .putInt("errors"+level,left==0?0:mistakes)
                .putInt(BOOSTERS_KEY+level,left==0?FREE_BOOSTERS:boosters).apply();
    }
    float clamp(float a,float l,float h){return Math.min(h,Math.max(l,a));}
    int shade(int rgb,float light){
        return Color.rgb((int)(Color.red(rgb)*light),(int)(Color.green(rgb)*light),(int)(Color.blue(rgb)*light));
    }
    void fill(int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);}
    void box(float x,float y,float w,float h,float r,int color){
        fill(color);c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,r,r,paint);
    }
    void label(String text,float x,float y,float size,int color,boolean bold){
        fill(color);paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        paint.setTextSize(size);c.drawText(text,x,y-(paint.ascent()+paint.descent())*.5f,paint);
    }
    private enum Icon {
        LEVELS, THEMES, RESTART, HINT, CENTER, CLOSE, PREVIOUS, NEXT, SETTINGS
    }
    private int iconColor(int lightBackground, int darkBackground){
        return theme==1?lightBackground:darkBackground;
    }
    private void icon(Icon icon,float x,float y){
        int blue=iconColor(0xff175dc4,0xff80baff);
        int pink=iconColor(0xffb73270,0xffff8fcb);
        int gold=iconColor(0xffff9500,0xffffd166);
        int green=iconColor(0xff007a62,0xff63efc6);
        int purple=iconColor(0xff7721ea,0xffbf9cff);
        c.save();
        c.translate(x,y);
        switch(icon){
            case LEVELS:
                box(-5,-5,8,8,2,blue);
                box(5,-5,8,8,2,purple);
                box(-5,5,8,8,2,green);
                box(5,5,8,8,2,gold);
                break;
            case THEMES:
                fill(purple);
                line.rewind();line.moveTo(10,-1);
                line.cubicTo(11,-7,3,-10,-3,-8);
                line.cubicTo(-12,-6,-12,5,-5,8);
                line.cubicTo(1,11,5,8,4,5);
                line.cubicTo(3,2,10,4,10,-1);
                line.close();c.drawPath(line,paint);
                fill(0xffffd166);c.drawCircle(-5,-2,1.5f,paint);
                fill(0xff63efc6);c.drawCircle(-1,-5,1.5f,paint);
                fill(0xffff9ecb);c.drawCircle(4,-5,1.5f,paint);
                break;
            case RESTART:
                fill(purple);

                c.save();
                c.scale(0.85f, 0.85f);

                for (int i = 0; i < 2; i++) {
                    line.rewind();

                    line.moveTo(9, -7);
                    line.cubicTo(2, -17, -11, -10, -11, 0);

                    line.lineTo(-12, 0);
                    line.quadTo(-13, 0, -12, 1);

                    line.lineTo(-8, 6);
                    line.quadTo(-7.5f, 7, -7, 6);

                    line.lineTo(-3, 1);
                    line.quadTo(-2, 0, -3.5f, 0);

                    line.lineTo(-7, 0);
                    line.cubicTo(-7, -9, 3, -13, 9, -7);

                    line.close();

                    c.drawPath(line, paint);
                    c.rotate(180);
                }

                c.restore();
                break;
            case HINT:
                fill(0xffffa622);
                c.drawCircle(0,-2,6,paint);box(0,3,7,6,2,0xffffa622);
                fill(0xffffdd5c);c.drawCircle(-1,-3,4,paint);
                iconStroke(0xffff9400);paint.setStrokeWidth(1.3f);
                c.drawLine(-2,8,2,8,paint);
                c.save();c.translate(0,-2);c.rotate(-90);
                for(int j=0;j<5;j++){c.drawLine(0,-8,0,-9.5f,paint);c.rotate(45);}
                c.restore();break;
            case CENTER:
                iconStroke(col[6]);
                paint.setStrokeWidth(2.8f);
                for(int i=0;i<4;i++){
                    c.drawLine(-3,-3,-10,-10,paint);
                    iconLine(-10,-4,-10,-10,-4,-10);
                    c.rotate(90);
                }
                break;
            case SETTINGS:
                fill(col[7]);c.drawCircle(0,0,7.5f,paint);
                for(int i=0;i<8;i++){
                    box(0,-8,3.5f,4,1,col[7]);
                    c.rotate(45);
                }
                fill(col[0]);c.drawCircle(0,0,3.2f,paint);
                break;
            case CLOSE:
                iconStroke(pink);
                c.drawLine(-5,-5,5,5,paint);c.drawLine(5,-5,-5,5,paint);
                break;
            case PREVIOUS:
                iconStroke(blue);
                iconLine(3,-6,-3,0,3,6);
                break;
            case NEXT:
                NextIcon.draw(c, menu == 3 ? 48f : 24f);
                break;
        }
        c.restore();
    }
    private void iconStroke(int color){
        paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.3f);
    }
    private void iconLine(float x1,float y1,float x2,float y2,float x3,float y3){
        line.rewind();line.moveTo(x1,y1);line.lineTo(x2,y2);line.lineTo(x3,y3);
        c.drawPath(line,paint);
    }
    float dot(float[] a,float[] d){return a[0]*d[0]+a[1]*d[1]+a[2]*d[2];}
    void camera(){
        float co=(float)Math.cos(yaw),si=(float)Math.sin(yaw),t=(float)Math.sin(pitch),q=(float)Math.cos(pitch);
        right[0]=co;right[1]=0;right[2]=-si;
        up[0]=si*t;up[1]=-q;up[2]=co*t;
        eye[0]=si*q;eye[1]=t;eye[2]=co*q;
        // xyz is the voxel center. Each face lies half a voxel along its normal.
        for(Tile tile:b.tiles){
            Plane p=tile.p;
            tile.depth=dot(tile.xyz,eye)+.5f*p.sign*eye[p.axis];
        }
        Collections.sort(b.tiles,order);
    }
    private float faceYaw(Plane plane){
        if(plane.axis==0)return plane.sign*QUARTER_TURN;
        return plane.axis==2&&plane.sign<0?HALF_TURN:0;
    }
    private float facePitch(Plane plane){
        return plane.axis==1?plane.sign*QUARTER_TURN:0;
    }
    private boolean isCleared(Plane plane) {
        for (Arrow arrow : plane.list) if (!arrow.gone) return false;
        return true;
    }

    private void startOverview(long started) {
        // Prefer the nearest corner that still shows a playable side.
        float bestDistance = Float.POSITIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            float angle = (corner + .5f) * QUARTER_TURN;
            float delta = (float)Math.IEEEremainder(angle - yaw, 2 * Math.PI);
            for (Plane plane : b.planes) {
                if (isCleared(plane)) continue;
                if (plane.axis == 0 && plane.sign * Math.sin(angle) < 0) continue;
                if (plane.axis == 2 && plane.sign * Math.cos(angle) < 0) continue;
                float tilt = plane.axis == 1 ? plane.sign * OVERVIEW_PITCH : OVERVIEW_PITCH;
                // Keep the top visible unless only underside arrows remain.
                float distance = Math.abs(delta) + (tilt < 0 ? HALF_TURN : 0);
                // From a straight-on view, put the cleared face on the right.
                boolean tied = Math.abs(distance - bestDistance) < .0001f;
                if (tied ? delta < 0 : distance < bestDistance) {
                    bestDistance = distance;
                    turnEndYaw = yaw + delta;
                    turnEndPitch = tilt;
                }
            }
        }
        turnStartYaw = yaw;
        turnStartPitch = pitch;
        turnStartZoom = zoom;
        vx = vy = 0;
        if (Math.abs(turnEndYaw - yaw) < .001f && Math.abs(turnEndPitch - pitch) < .001f
                && zoom == 1) return;
        turnStarted = started;
    }

    private void updateSurfaceTurn() {
        float progress = clamp((now - turnStarted) / (float)SURFACE_TURN_MS, 0, 1);
        float eased = progress * progress * (3 - 2 * progress);
        yaw = turnStartYaw + (turnEndYaw - turnStartYaw) * eased;
        pitch = turnStartPitch + (turnEndPitch - turnStartPitch) * eased;
        zoom = turnStartZoom + (1 - turnStartZoom) * eased;

        if (progress >= 1) turnStarted = 0;
        else active = true;
    }

    private void cancelSurfaceTurn(){
        turnStarted=0;
    }
    private Plane displayedSurface(){
        return hint == null ? null : hint.plane;
    }
    void project(Plane p){
        float s=scale/b.n;
        m[0]=s*right[p.u];m[1]=s*right[p.v];
        m[2]=180+scale*(p.pos*right[p.axis]-dot(right,b.center));
        m[3]=s*up[p.u];m[4]=s*up[p.v];
        m[5]=cy+scale*(p.pos*up[p.axis]-dot(up,b.center));
        mat.setValues(m);
    }
    // Draw in local grid coordinates. Clip a continuous route to each visible voxel.
    private final RectF boardBounds = new RectF();

    void drawArrow(Arrow a, boolean rearFacing, float travelLength){
        float f=0;
        if(a.effect!=0){
            float duration = a.gone ? escapeDuration(a) : 440f;
            f=clamp((now-a.start)/duration,0,1);
            if(f>=1)a.effect=0;else active=true;
        }
        if(a.gone&&a.effect==0)return;
        int[] arrowColors=theme==PORCELAIN?LIGHT_BOARD_INK:rainbow;
        int color=colorfulArrows?arrowColors[a.id%arrowColors.length]:col[3];
        float dx=a.dir%W,dy=a.dir/W;
        int[] cells=a.cells;
        float x=cells[0]%W-.5f,y=cells[0]/W-.5f;
        float shift=0,tail=cells.length-1;
        if(a.gone){
            shift=escapeDistance(travelLength,f);tail-=shift;color=col[4];
        }else if(a.effect!=0){
            shift=.21f*(float)Math.sin(15*f)*(1-f);color=0xffff5368;
        }else if(a==hint)color=theme==1?0xffdc4214:0xffffce46;
        x+=dx*shift;y+=dy*shift;
        line.rewind();line.moveTo(x,y);
        if(tail<0)line.lineTo(x-dx*(cells.length-1+.35f),y-dy*(cells.length-1+.35f));
        else if(cells.length==1)line.lineTo(x-.32f*dx,y-.32f*dy);
        else {
            if(a.gone)line.lineTo(x-dx*shift,y-dy*shift);
            for(int j=1;j<cells.length&&j-1<tail;j++){
                float w=Math.min(1,tail-j+1);
                int k=cells[j-1],l=cells[j];
                line.lineTo(k%W-.5f+w*(l%W-k%W),k/W-.5f+w*(l/W-k/W));
            }
        }
        float tx=x+.29f*dx,ty=y+.29f*dy;
        line.moveTo(x,y);line.lineTo(tx,ty);
        line.moveTo(tx-.34f*dx+.24f*dy,ty-.34f*dy-.24f*dx);
        line.lineTo(tx,ty);line.lineTo(tx-.34f*dx-.24f*dy,ty-.34f*dy+.24f*dx);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(rearFacing ? REAR_ARROW_COLOR : color);
        if(!rearFacing && (a==hint||a.gone)){
            paint.setStrokeWidth(.44f);
            paint.setAlpha(62);
            c.drawPath(line,paint);
        }
        paint.setStrokeWidth(theme==PORCELAIN?.18f:.155f);
        int alpha = rearFacing ? REAR_ARROW_ALPHA : 255;
        paint.setAlpha(alpha);
        c.drawPath(line,paint);
    }
    private long escapeDuration(Arrow arrow){
        return arrow.boostedEscape ? BOOST_ESCAPE_MS : ESCAPE_MS;
    }

    private float escapeDistance(float length, float progress){
        return length * progress * progress * (3 - 2 * progress);
    }

    // Return the distance in grid cells needed for the entire shaft to cross the square.
    private float projectEscape(Arrow arrow){
        projectHead(arrow);
        int axis = Math.abs(arrow.dir) == 1 ? 0 : 1;
        int sign = Integer.signum(arrow.dir);
        float dx = sign * m[axis], dy = sign * m[axis + 3];
        float step = (float)Math.hypot(dx, dy);
        if(step < 4){
            // Keep a foreshortened escape moving visibly, even on an edge-on face.
            float factor = 4 / Math.max(step, .001f);
            dx = step < .001f ? sign * 4 : dx * factor;
            dy = step < .001f ? 0 : dy * factor;
            int head = arrow.cells[0];
            float anchor = (axis == 0 ? head % W : head / W) - .5f;
            m[2] += (m[axis] - sign * dx) * anchor;
            m[5] += (m[axis + 3] - sign * dy) * anchor;
            m[axis] = sign * dx;
            m[axis + 3] = sign * dy;
            mat.setValues(m);
        }
        float toX = dx == 0 ? Float.POSITIVE_INFINITY
                : ((dx > 0 ? boardBounds.right : boardBounds.left) - point[0]) / dx;
        float toY = dy == 0 ? Float.POSITIVE_INFINITY
                : ((dy > 0 ? boardBounds.bottom : boardBounds.top) - point[1]) / dy;
        return Math.max(0, Math.min(toX, toY)) + arrow.cells.length + 1;
    }

    // A positive offset follows the bent shaft from head to tail.
    // Once the tail passes the head, it continues in the escape direction.
    private void projectTail(Arrow arrow, float offset){
        int segment = Math.max(0, (int)offset);
        int cell = arrow.cells[segment];
        int col = cell % W, row = cell / W;
        float x = col - .5f, y = row - .5f;
        if(offset < 0){
            x -= offset * (arrow.dir % W);
            y -= offset * (arrow.dir / W);
        }else if(segment + 1 < arrow.cells.length){
            int next = arrow.cells[segment + 1];
            float fraction = offset - segment;
            x += fraction * (next % W - col);
            y += fraction * (next / W - row);
        }
        point[0] = x;
        point[1] = y;
        mat.mapPoints(point);
    }

    private void drawEscapes(){
        for(Arrow arrow : b.arrows){
            if(!arrow.gone || arrow.start == 0) continue;
            long age = now - arrow.start;
            long duration = escapeDuration(arrow);
            if(age < 0 || age >= duration + BUBBLE_LIFETIME_MS) continue;
            active = true;
            float pathLength = projectEscape(arrow);
            if(age < duration){
                c.save();
                c.concat(mat);
                drawArrow(arrow, false, pathLength);
                c.restore();
            }
            float travelled = escapeDistance(pathLength, clamp(age / (float)duration, 0, 1));
            for(int i = 0; i * BUBBLE_SPACING <= travelled; i++){
                float distance = i * BUBBLE_SPACING;
                float fraction = distance / pathLength;
                // Invert the arrow's easing to timestamp each mark along the path.
                double emitted = .5 - Math.sin(Math.asin(1 - 2 * fraction) / 3);
                float life = (float)((age - emitted * duration) / BUBBLE_LIFETIME_MS);
                if(life < 0 || life >= 1) continue;
                projectTail(arrow, arrow.cells.length - 1 - distance);
                int seed = arrow.id * 31 + i * 17;
                float spread = .4f + life;
                float x = point[0] + (seed % 7 - 3) * spread;
                float y = point[1] + (seed % 5 - 2) * spread;
                float radius = (1.8f + (seed % 4) * .65f) * (1 - .28f * life);
                fill(BUBBLE_COLORS[seed % BUBBLE_COLORS.length]);
                paint.setAlpha(Math.round(225 * (1 - life)));
                c.drawCircle(x, y, radius, paint);
            }
        }
    }

    private void drawTileFace(Tile t,float facing,int alpha){
        Plane p=t.p;
        float light=.76f+.15f*facing-.12f*up[p.axis]*p.sign-.06f*right[p.axis]*p.sign;
        facePaint.setStyle(Paint.Style.FILL);
        facePaint.setColor(shade(col[2],Math.min(1,light+(theme==1?.08f:0))));
        if(theme==PORCELAIN){
            float k=clamp(.965f+.035f*facing-.045f*up[p.axis]*p.sign-.02f*right[p.axis]*p.sign,.89f,1);
            facePaint.setColor(shade(col[2],k));
        }
        facePaint.setAlpha(alpha);
        // Only opaque tiles can overlap at the seams without double blending.
        float bleed=alpha==255?.008f:0;
        c.drawRect(t.x-bleed,t.y-bleed,t.x+b.n+bleed,t.y+b.n+bleed,facePaint);
        facePaint.setStyle(Paint.Style.STROKE);
        if(theme==PORCELAIN){
            facePaint.setStrokeWidth(.10f);
            facePaint.setColor(Color.WHITE);facePaint.setAlpha(alpha/2);
            c.drawRect(t.x+.055f,t.y+.055f,t.x+b.n-.055f,t.y+b.n-.055f,facePaint);
        }
        facePaint.setStrokeWidth(.035f);
        facePaint.setColor(theme==PORCELAIN?0xff9051dc:col[3]);
        facePaint.setAlpha(Math.round((theme==PORCELAIN?102f:48f)*alpha/255));
        c.drawRect(t.x,t.y,t.x+b.n,t.y+b.n,facePaint);
    }
    private void drawTileArrows(Tile t, boolean rearFacing){
        c.save();
        c.clipRect(t.x,t.y,t.x+b.n,t.y+b.n);
        for (Arrow a : t.p.list) {
            if (!a.gone) drawArrow(a, rearFacing, 0);
        }
        c.restore();
    }
    void model() {
        Plane surface = displayedSurface();

        int alpha = transparencyEnabled
                ? Math.round(255 * (1f -
                (transparencyPercent / 100f) * 0.8f))
                : 255;

        for (Tile t : b.tiles) {

            Plane p = t.p;

            if (surface != null && surface != p)
                continue;

            float facing = eye[p.axis] * p.sign;

            if (Math.abs(facing) < MIN_FACING)
                continue;

            if (facing < 0 && alpha == 255)
                continue;

            project(p);

            c.save();
            c.concat(mat);

            if (alpha > 0) {
                drawTileFace(t, facing, alpha);
            }
            drawTileArrows(t, facing < 0);

            c.restore();
        }
    }
    protected void onDraw(Canvas canvas){
        c=canvas;
        unit=Math.min(getWidth()/360f,getHeight()/560f);
        if(unit<=0)return;
        height=getHeight()/unit;
        if(lastHeight!=height){bg=null;lastHeight=height;}
        c.save();c.translate((getWidth()-360*unit)/2,0);c.scale(unit,unit);
        now=SystemClock.uptimeMillis();
        float dt=Math.min(40,now-last)/16.67f;last=now;active=false;

        if (firstBoost != null && now >= firstBoost.start + BOOST_ESCAPE_MS) {
            boolean cleared = isCleared(firstBoost.plane)
                    || (secondBoost != null && isCleared(secondBoost.plane));
            firstBoost.effect = 0;
            if (secondBoost != null) secondBoost.effect = 0;
            firstBoost = secondBoost = null;
            if (left > 0 && cleared) startOverview(now);
        }
        if(bg==null)bg=new RadialGradient(180,height*.46f,height*.59f,theme==PORCELAIN?0xff122044:col[1],theme==PORCELAIN?0xff020d24:col[0],Shader.TileMode.CLAMP);
        fill(col[0]);paint.setShader(bg);c.drawPaint(paint);paint.setShader(null);
        if(turnStarted!=0)updateSurfaceTurn();
        else if(menu==0&&(Math.abs(vx)+Math.abs(vy)>.0004f)){
            yaw+=vx*dt;pitch=clamp(pitch+vy*dt,-1.57f,1.57f);
            vx*=Math.pow(.88,dt);vy*=Math.pow(.88,dt);active=true;
        }
        float enter=clamp((now-born)/480f,0,1);
        if(enter<1)active=true;
        layoutBoard(enter);
        aurora();
        c.save();c.clipRect(0,111,360,dockY()-27);
        drawPlatform();
        float halfSide = Math.min(176, Math.min(cy - 111, dockY() - 27 - cy));
        boardBounds.set(180-halfSide, cy-halfSide, 180+halfSide, cy+halfSide);
        c.clipRect(boardBounds);
        model();
        drawEscapes();
        c.restore();
        drawTopBar();
        if (firstBoost != null) {
            drawBoost(firstBoost);
            if (secondBoost != null) drawBoost(secondBoost);
            active = true;
        }
        if(lives==0 && menu==0 && blinkStart<0)menu=GAME_OVER;
        if(won!=0&&menu==0){if(now-won>420)menu=3;else active=true;}
        if(menu!=0)overlay();
        c.restore();
        if(active)postInvalidateOnAnimation();
    }
    private int uiAccent(){return theme==PORCELAIN?0xff7938dc:col[4];}
    private float dockY(){return height-51;}
    private float fitY(){return Math.min(137,height*.18f);}
    private float platformY;
    private float lastHeight;
    // Fit the projected voxel bounds, including corners, before applying manual zoom.
    private void layoutBoard(float enter){
        camera();
        float halfX=0,halfY=0;
        float dx=(Math.abs(right[0])+Math.abs(right[2]))*.5f;
        float dy=(Math.abs(up[0])+Math.abs(up[1])+Math.abs(up[2]))*.5f;
        for(Tile tile:b.tiles){
            halfX=Math.max(halfX,Math.abs(dot(right,tile.xyz))+dx);
            halfY=Math.max(halfY,Math.abs(dot(up,tile.xyz))+dy);
        }
        float top=fitY()+22,bottom=dockY()-72;
        cy=(top+bottom)*.5f;
        float fit=Math.min(136/halfX,Math.min(179,(bottom-top)*.5f)/halfY);
        if(menu==SETTINGS_MENU){
            // Leave room for the platform, its shadow and a gap above Settings.
            float ceiling=118f, floor=settingsTop()-54f;
            float preview=Math.min(fit*Math.min(zoom,1f),(floor-ceiling)/(2*halfY));
            cy=Math.min(cy,floor-halfY*preview);
            platformY=cy+halfY*preview+14;
            scale=preview*(1-.35f*(float)Math.pow(1-enter,3));
            return;
        }
        scale=fit*zoom*(1-.35f*(float)Math.pow(1-enter,3));
        platformY=Math.min(dockY()-53,cy+halfY*fit*zoom+14);
    }
    private void gradient(float y,float h,int a,int z){
        fill(Color.WHITE);
        paint.setShader(new LinearGradient(0,y,0,y+h,a,z,Shader.TileMode.CLAMP));
    }
    static final int GAME_OVER=6;
    private int lives=3;
    private long blinkStart=-1;
    private boolean clicks;
    private static final int FIRST_BUTTON=186, BUTTON_SPACING=50;
    private static int topButton(float x){
        float offset=x-FIRST_BUTTON+BUTTON_SPACING/2f;
        return offset>=0 && offset<4*BUTTON_SPACING?(int)(offset/BUTTON_SPACING):-1;
    }
    private static boolean restartHit(float x,float dy){
        return Math.abs(x-180)<=85 && Math.abs(dy-34)<=23;
    }
    private final Path heart=new Path();
    private final Path star=new Path();
    private final Paint hud=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader levelInk=new LinearGradient(13,0,102,0,0xffff54b1,0xff757aff,Shader.TileMode.CLAMP);
    private final Shader ribbon=new LinearGradient(0,-44,0,44,
            new int[]{0x0000ffaa,0x3500ffaa,0x9900e9c3,0x2300a0ff,0x0000aaff},null,Shader.TileMode.CLAMP);
    {
        heart.moveTo(0,6.7f);
        heart.cubicTo(-12,-1,-5,-10,0,-4.5f);
        heart.cubicTo(5,-10,12,-1,0,6.7f);
        heart.close();
        star.moveTo(0,-16);
        for(int i=1;i<10;i++){
            double angle=i*Math.PI/5;
            float radius=i%2==0?16f:7.5f;
            star.lineTo(radius*(float)Math.sin(angle),-radius*(float)Math.cos(angle));
        }
        star.close();
        hud.setTextAlign(Paint.Align.CENTER);
        hud.setTypeface(Typeface.DEFAULT_BOLD);
    }
    private void aurora(){
        for(int i=0;i<2;i++){
            c.save();c.translate(180,i==0?46:height-28);
            c.rotate(i==0?-21:17);hud.setShader(ribbon);
            c.drawRect(-400,-44,400,44,hud);hud.setShader(null);c.restore();
        }
    }
    private void circleButton(float x,float y,float r,String glyph){
        fill(0xff304878);c.drawCircle(x,y,r,paint);
        fill(0xff122040);c.drawCircle(x,y,r-1.2f,paint);
        if(!glyph.isEmpty())label(glyph,x,y,15,Color.WHITE,false);
    }
    private void badge(float x,float y,String value){
        fill(0xff079df5);c.drawCircle(x,y,8,paint);
        label(value,x,y,10,Color.WHITE,true);
    }
    private void drawLives(){
        long elapsed=now-blinkStart;
        int opacity=LifePulse.opacity(elapsed);
        if(blinkStart<0)opacity=255;
        else if(elapsed<LifePulse.MS)active=true;
        else blinkStart=-1;
        for(int i=0;i<3;i++){
            c.save();c.translate(94+i*21,76);
            hud.setColor(i<lives?0xffff443c:0xffb8c3d9);
            hud.setAlpha(opacity);c.drawPath(heart,hud);
            hud.setColor(Color.WHITE);hud.setAlpha(opacity/2);
            c.drawCircle(-3.4f,-3.3f,1.15f,hud);
            c.restore();
        }
        hud.setAlpha(255);
    }
    private void drawTopBar(){
        box(57,25,96,32,16,0xff34487a);
        box(57,25,93,29,15,0xff111f40);
        hud.setShader(levelInk);hud.setTextSize(level>=999?13:15);
        c.drawText("Level "+(level+1),57,30,hud);hud.setShader(null);
        circleButton(FIRST_BUTTON,25,16,"");
        icon(Icon.LEVELS,FIRST_BUTTON,25);
        circleButton(FIRST_BUTTON+BUTTON_SPACING,25,16,clicks?"🔊":"🔇");
        circleButton(FIRST_BUTTON+2*BUTTON_SPACING,25,16,"🎨");
        circleButton(FIRST_BUTTON+3*BUTTON_SPACING,25,16,"⚙️");
        box(180,76,334,48,24,0xff304575);
        box(180,76,331,45,23,0xff101b39);
        label("↗ "+left,46,76,14,Color.WHITE,true);
        box(74,76,1,16,1,0xff39496e);
        drawLives();
        circleButton(271,76,17,"💡");badge(281,66,"∞");
        circleButton(316,76,17,"🚀");badge(326,66,Integer.toString(boosters));
        float y=dockY();
        circleButton(151,y,19,"");circleButton(209,y,19,"");
        label("↻",151,y,24,Color.WHITE,true);
        c.save();c.translate(209,y);c.scale(.82f,.82f);
        iconStroke(Color.WHITE);
        for(int i=0;i<4;i++){iconLine(-10,-4,-10,-10,-4,-10);c.rotate(90);}
        c.restore();
        if(now<notice&&menu==0){
            box(180,y-38,180,20,10,0xee101b39);
            label(message,180,y-38,10,Color.WHITE,true);active=true;
        }
    }
    private void drawGameOver(){
        c.drawColor(0xa5090c1e);
        float y=height/2;
        box(180,y,308,156,24,0xff314873);
        box(180,y,305,153,23,0xff101c39);
        label("Game Over",180,y-42,23,0xffff8390,true);
        label("Level "+(level+1)+"  ·  No lives left",180,y-11,13,0xffc8d7ff,false);
        box(180,y+34,170,46,16,0xff703be7);
        label("Restart",180,y+34,16,Color.WHITE,true);
    }
    private void openLevels(){
        page=level/25;tappedLevel=-1;menu=1;
    }
    private void drawPlatform(){
        float y=platformY;
        for(int i=10;i>0;i--){
            fill(0x093e12a9);c.drawOval(48-i,y+9-i,312+i,y+19+i,paint);
        }
        fill(uiAccent());c.drawOval(44,y-10,316,y+15,paint);
        gradient(y-12,24,theme==PORCELAIN?0xffc9b6ff:col[1],
                theme==PORCELAIN?0xfffaf6ff:col[5]);
        c.drawOval(44,y-12,316,y+12,paint);paint.setShader(null);
        iconStroke(0x99ffffff);paint.setStrokeWidth(.7f);
        c.drawOval(44,y-12,316,y+12,paint);
    }
    private void drawWinStars(float y){
        int outline=theme==PORCELAIN?0xffb56a00:0xffffca4a;
        for(int i=0;i<3;i++){
            c.save();
            c.translate(180+(i-1)*44,y);
            if(i<lives){
                fill(0xffffca36);
                c.drawPath(star,paint);
            }
            iconStroke(outline);
            c.drawPath(star,paint);
            c.restore();
        }
    }
    void overlay(){
        if(menu==GAME_OVER){drawGameOver();return;}
        if(menu==SETTINGS_MENU){
            drawSettings();
            return;
        }
        c.drawColor(0xb3090c1e);
        float y=height/2;
        if(menu==4){
            box(180,y,314,176,24,col[0]);
            label("Restart this level?",180,y-39,21,col[6],true);
            box(110,y+37,110,42,12,col[5]);
            label("NO",110,y+37,16,col[6],true);
            box(250,y+37,110,42,12,0xff16a34a);
            label("YES",250,y+37,16,Color.WHITE,true);
            return;
        }
        if(menu==3){
            float f=clamp((now-won-420)/1700f,0,1);
            if(f<1){
                active=true;
                for(int i=0;i<72;i++){
                    float x=180+(i*71%620-310)*f;
                    float py=y-(300+i*51%690)*f+1050*f*f;
                    c.save();c.rotate(600*f+i*29,x,py);box(x,py,5,10,1,rainbow[i%5]);c.restore();
                }
            }
            box(180,y,310,240,28,col[5]);
            label("LEVEL "+(level+1),180,y-78,13,col[4],true);
            label(level==COUNT-1?"All levels clear!":"Level cleared!",180,y-37,28,col[6],true);
            drawWinStars(y+4);
            icon(level==COUNT-1?Icon.RESTART:Icon.NEXT,180,y+66);
            return;
        }
        box(180,y,322,420,28,col[0]);
        label(menu==1?"Levels":"Themes",180,y-174,22,col[6],true);
        icon(Icon.CLOSE,310,y-175);
        if(menu==1){
            float t=slideStart==0?1:clamp((now-slideStart)/220f,0,1);
            if(t<1)active=true;
            float ease=(float)(1-Math.pow(1-t,3));
            float curOffset=pageOffset*(1-ease);
            c.save();
            c.clipRect(24,y-145,336,y+145);
            for(int p=-1;p<=1;p++){
                int targetPage=page+(int)Math.signum(pageOffset)+p;
                if(p==0)targetPage=page;
                if(targetPage<0||targetPage>=COUNT/25)continue;
                float pageShift=(targetPage-page)*285f+curOffset;
                c.save();c.translate(pageShift,0);
                for(int j=0;j<25;j++){
                    int l=25*targetPage+j;
                    float x=180+(j%5-2)*57,ty=y-113+j/5*54;
                    int color=l==level?iconColor(0xff175dc4,0xff80baff)
                            :l<=unlocked?col[6]:col[7];
                    label(Integer.toString(l+1),x,ty,14,color,l<=unlocked);
                    if(l==level)box(x,ty+13,15,2,1,color);
                }
                c.restore();
            }
            c.restore();
            if(page>0||curOffset<0)icon(Icon.PREVIOUS,66,y+164);
            if(page<COUNT/25-1||curOffset>0)icon(Icon.NEXT,294,y+164);
            label((page+1)+" / "+(COUNT/25),180,y+164,14,col[7],true);
        }else for(int j=0;j<titles.length;j++){
            float ty=y+THEME_ROW_TOP+j*THEME_ROW_SPACING;
            fill(j==RANDOM_THEME?col[7]:palettes[j][4]);c.drawCircle(80,ty,6,paint);
            label(titles[j],180,ty,16,col[6],themeChoice==j);
            if(themeChoice==j){
                iconStroke(iconColor(0xff007a62,0xff63efc6));
                iconLine(272,ty,276,ty+4,283,ty-4);
            }
        }
    }
    private float settingsTop(){
        return dockY() - 34f - SETTINGS_HEIGHT;
    }
    private void drawSettings(){
        float top=settingsTop();
        int accent=iconColor(0xff7721ea,0xffbf9cff);
        box(180,top+SETTINGS_HEIGHT/2,322,SETTINGS_HEIGHT,24,col[5]);
        label("Settings",180,top+24,20,col[6],true);
        icon(Icon.CLOSE,310,top+24);

        paint.setTextAlign(Paint.Align.LEFT);
        label("Colorful arrows",SLIDER_LEFT,top+163,16,col[6],true);
        label("Cube Transparency",SLIDER_LEFT,top+62,16,col[6],true);
        label("Transparency",SLIDER_LEFT,top+97,13,col[7],false);
        paint.setTextAlign(Paint.Align.RIGHT);
        label(transparencyPercent+"%",SLIDER_RIGHT,top+97,13,col[7],true);
        paint.setTextAlign(Paint.Align.CENTER);

        drawSettingsSwitch(top+62,transparencyEnabled,accent);
        drawSettingsSwitch(top+163,colorfulArrows,accent);

        float thumb=SLIDER_LEFT+(SLIDER_RIGHT-SLIDER_LEFT)*transparencyPercent/100f;
        float sliderY=top+121;
        box((SLIDER_LEFT+SLIDER_RIGHT)/2,sliderY,SLIDER_RIGHT-SLIDER_LEFT,4,2,col[7]);
        if(transparencyEnabled&&thumb>SLIDER_LEFT){
            box((SLIDER_LEFT+thumb)/2,sliderY,thumb-SLIDER_LEFT,4,2,accent);
        }
        fill(transparencyEnabled?accent:col[7]);c.drawCircle(thumb,sliderY,8,paint);
    }
    private void drawSettingsSwitch(float y,boolean enabled,int accent){
        box(290,y,40,22,11,enabled?accent:col[7]);
        fill(col[0]);c.drawCircle(enabled?299:281,y,8,paint);
    }
    void closeSettings(){
        finishTransparencyAdjustment();
        menu=0;invalidate();
    }
    private void finishTransparencyAdjustment(){
        if(!adjustingTransparency)return;
        adjustingTransparency=false;
        prefs.edit().putInt(TRANSPARENCY_PERCENT_KEY,transparencyPercent).apply();
    }
    private void updateTransparency(float x){
        transparencyPercent=Math.round(clamp((x-SLIDER_LEFT)/(SLIDER_RIGHT-SLIDER_LEFT),0,1)*100);
    }
    private void touchSettings(MotionEvent event,float x,float y){
        float top=settingsTop();
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                startX=x;startY=y;
                adjustingTransparency=transparencyEnabled&&Math.abs(y-(top+121))<=21
                        &&x>=SLIDER_LEFT-14&&x<=SLIDER_RIGHT+14;
                if(adjustingTransparency)updateTransparency(x);
                break;
            case MotionEvent.ACTION_MOVE:
                if(adjustingTransparency)updateTransparency(x);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if(event.getActionIndex()==0)finishTransparencyAdjustment();
                break;
            case MotionEvent.ACTION_UP:
                if(adjustingTransparency){
                    updateTransparency(x);
                    finishTransparencyAdjustment();
                }else if(Math.hypot(x-startX,y-startY)<10){
                    if(y<top||y>top+SETTINGS_HEIGHT||x<19||x>341||(x>=288&&Math.abs(y-(top+24))<=16)){
                        closeSettings();
                    }else if(x>=SLIDER_LEFT-10&&x<=322&&Math.abs(y-(top+163))<=20){
                        colorfulArrows=!colorfulArrows;
                        prefs.edit().putBoolean(COLORFUL_ARROWS_KEY,colorfulArrows).apply();
                    }else if(x>=SLIDER_LEFT-10&&x<=322&&Math.abs(y-(top+62))<=21){
                        transparencyEnabled=!transparencyEnabled;
                        prefs.edit().putBoolean(TRANSPARENCY_ENABLED_KEY,transparencyEnabled).apply();
                    }
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                finishTransparencyAdjustment();
                break;
        }
        invalidate();
    }
    Arrow pick(float x,float y){
        if (!boardBounds.contains(x,y)) return null;
        Plane surface=displayedSurface();
        for(int i=b.tiles.size()-1;i>=0;i--){
            Tile t=b.tiles.get(i);Plane p=t.p;
            if(surface!=null&&surface!=p)continue;
            if(eye[p.axis]*p.sign<MIN_FACING)continue;
            project(p);
            if(!mat.invert(inverse))continue;
            point[0]=x;point[1]=y;inverse.mapPoints(point);
            if(point[0]>=t.x&&point[0]<t.x+b.n&&point[1]>=t.y&&point[1]<t.y+b.n)
                return p.owner[1+(int)point[0]+W*(1+(int)point[1])];
        }
        return null;
    }
    void reveal(){
        for(Arrow a:b.arrows)if(!a.gone&&a.free()){
            cancelSurfaceTurn();
            hint=a;zoom=1;notice=0;
            pitch=facePitch(a.plane);
            yaw=faceYaw(a.plane);
            return;
        }
    }
    private boolean isBoosted(Arrow arrow) {
        return arrow == firstBoost || arrow == secondBoost;
    }

    private void projectHead(Arrow arrow) {
        project(arrow.plane);
        int head = arrow.cells[0];
        point[0] = head % W - .5f;
        int row = head / W;
        point[1] = row - .5f;
        mat.mapPoints(point);
    }

    private Arrow findFreeArrow() {
        Arrow fallback = null;
        for (Arrow arrow : b.arrows) {
            if (arrow.gone || !arrow.free()) continue;
            if (fallback == null) fallback = arrow;
            Plane plane = arrow.plane;
            if (eye[plane.axis] * plane.sign < MIN_FACING) continue;
            projectHead(arrow);
            float x = point[0], y = point[1];
            if (x >= 0 && x <= 360 && y >= 111 && y < dockY()-27 && pick(x,y) == arrow)
                return arrow;
        }
        return fallback;
    }

    void useBooster() {
        if (firstBoost != null || won != 0) return;
        if (boosters <= 0) {
            notice = SystemClock.uptimeMillis() + 1500;
            message = "No boosters left";
            return;
        }
        firstBoost = hint != null && !hint.gone && hint.free() ? hint : findFreeArrow();
        if (firstBoost == null) return;

        cancelSurfaceTurn();
        vx = vy = 0;
        long launch = SystemClock.uptimeMillis();
        // Resolve blockers in order, then animate both exits on the same frame.
        removeArrow(firstBoost, launch);
        secondBoost = findFreeArrow();
        if (secondBoost != null) removeArrow(secondBoost, launch);
        boosters--;
        persist();
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        invalidate();
    }

    private void drawBoost(Arrow arrow) {
        projectHead(arrow);
        float x = point[0], y = point[1];
        float t = clamp((now - arrow.start) / (float)BOOST_ESCAPE_MS, 0, 1);
        float fade = (1 - t) * (1 - t);
        float radius = 3 + 18 * (1 - fade);

        c.save();
        c.clipRect(boardBounds);

        c.translate(x, y);
        fill(0xffdedaff);
        paint.setAlpha(Math.round(220 * fade));
        c.drawCircle(0, 0, 5 * (1 - t), paint);
        iconStroke(0xff9687ff);
        paint.setAlpha(Math.round(195 * fade));
        c.drawCircle(0, 0, radius, paint);

        c.rotate(arrow.id % 60);
        for (int i = 0; i < 6; i++) {
            float reach = radius * (i % 2 == 0 ? 1.28f : 1.05f);
            line.rewind();
            line.moveTo(0, -reach * (.35f + .5f * t));
            line.quadTo(0, -reach * .83f, reach * .2f, -reach);
            iconStroke(i % 2 == 0 ? 0xff8275ff : 0xff61d8ff);
            paint.setStrokeWidth(3);
            paint.setAlpha(Math.round(165 * fade));
            c.drawPath(line, paint);
            paint.setStrokeWidth(1);
            paint.setColor(0xffe1f6ff);
            paint.setAlpha(Math.round(245 * fade));
            c.drawPath(line, paint);
            c.rotate(60);
        }
        c.restore();
    }

    private void removeArrow(Arrow arrow, long start) {
        arrow.start = start;
        arrow.effect = 1;
        arrow.gone = true;
        arrow.boostedEscape = isBoosted(arrow);
        left--;
        notice = 0;
        hint = null;
        if (left == 0) {
            won = start;
            unlocked = Math.max(unlocked, Math.min(level + 1, COUNT - 1));
        }
    }
    private void fitToScreen(){
        zoom=1f;
        invalidate();
    }
    void tap(float x,float y){
        float dy=y-height/2;
        if(menu==GAME_OVER){
            if(restartHit(x,dy))load(level,true);
            return;
        }
        if(menu==4){if(Math.abs(dy-37)<=21){if(Math.abs(x-250)<=55)load(level,true);else if(Math.abs(x-110)<=55)menu=0;}return;}
        if(menu==3){
            if(Math.abs(dy-66)<30&&Math.abs(x-180)<116)load((level+1)%COUNT,false);
            return;
        }
        if(menu!=0){
            if(Math.abs(dy)>210||dy< -145||x<19||x>341){menu=0;return;}
            if(menu==2){
                int i=Math.round((dy-THEME_ROW_TOP)/THEME_ROW_SPACING);
                if(i>=0&&i<titles.length){
                    if(i==RANDOM_THEME){
                        if(themeChoice!=RANDOM_THEME)chooseRandomTheme();
                    }else applyTheme(i);
                    themeChoice=i;menu=0;saveTheme();
                }
            }else if(dy>132){
                tappedLevel=-1;
                if(x<110&&page>0){
                    page--;
                    pageOffset=285f;
                    slideStart=SystemClock.uptimeMillis();
                }else if(x>250&&page<COUNT/25-1){
                    page++;
                    pageOffset=-285f;
                    slideStart=SystemClock.uptimeMillis();
                }
            }else{
                int row=Math.round((dy+113)/54),k=Math.round((x-66)/57);
                int l=page*25+row*5+k;
                if(row<0||row>=5||k<0||k>=5){
                    tappedLevel=-1;
                    return;
                }
                if(tappedLevel!=l){
                    tappedLevel=l;
                    levelTapCount=0;
                }
                if(l<=unlocked||++levelTapCount==5)load(l,false);
            }
            return;
        }
        if(won!=0)return;
        if(y<51){
            if(x>=7&&x<=107)openLevels();
            else switch(topButton(x)){
                case 0: openLevels();break;
                case 1: clicks=!clicks;prefs.edit().putBoolean("hudClicks",clicks).apply();break;
                case 2: menu=2;break;
                case 3: menu=SETTINGS_MENU;break;
            }
        }else if(y<=101){
            if(Math.abs(x-271)<=22)reveal();
            else if(Math.abs(x-316)<=22)useBooster();
        }else if(Math.abs(y-dockY())<=25){
            if(Math.abs(x-151)<=25)menu=4;
            else if(Math.abs(x-209)<=25)fitToScreen();
        }else if(y>=111&&y<dockY()-27){
            if(turnStarted!=0)return;
            Arrow a=pick(x,y);
            if(a==null||a.gone)return;
            if(a.free()){
                removeArrow(a, SystemClock.uptimeMillis());
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (left > 0 && isCleared(a.plane)) startOverview(a.start);
            }else{
                a.start=SystemClock.uptimeMillis();a.effect=1;
                mistakes++;notice=0;
                lives=Math.max(0,lives-1);
                blinkStart=a.start;
            }
            persist();
        }
    }
    float startX,startY,px,py,distance;
    boolean dragging,multi;
    float menuTouchX,menuTouchY;
    boolean menuDragging;

    public boolean onTouchEvent(MotionEvent e){

        if (firstBoost != null) {
            dragging = true;
            return true;
        }

        if(unit<=0)return true;
        float x=(e.getX()-getWidth()/2f)/unit+180,y=e.getY()/unit;
        if(lives==0 && menu==0)return true;
        if(menu==SETTINGS_MENU){touchSettings(e,x,y);return true;}
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                vx=vy=0;
                startX=px=x;startY=py=y;dragging=multi=false;distance=0;
                menuTouchX=x;menuTouchY=y;menuDragging=false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelSurfaceTurn();multi=true;distance=0;break;
            case MotionEvent.ACTION_MOVE:
                if(menu==1&&won==0){
                    float dy=y-height/2;
                    if(Math.abs(dy)<=210&&dy>= -145&&x>=19&&x<=341){
                        if(Math.abs(x-menuTouchX)>12)menuDragging=true;
                        if(menuDragging){
                            float delta=x-menuTouchX;
                            pageOffset=delta;
                            if(delta>90&&page>0){
                                page--;
                                menuTouchX=x;
                                pageOffset=285f+delta-285f;
                                slideStart=SystemClock.uptimeMillis();
                                menuDragging=false;
                            }else if(delta<-90&&page<COUNT/25-1){
                                page++;
                                menuTouchX=x;
                                pageOffset=-285f+delta+285f;
                                slideStart=SystemClock.uptimeMillis();
                                menuDragging=false;
                            }
                        }
                    }
                }
                if(menu!=0||won!=0||startY<111||startY>=dockY()-27)break;
                if(e.getPointerCount()>1){
                    float d=(float)Math.hypot(e.getX(1)-e.getX(),e.getY(1)-e.getY());
                    if(distance>0)zoom=clamp(zoom*d/distance,.65f,2.35f);
                    distance=d;vx=vy=0;
                }else if(!multi){
                    if(Math.hypot(x-startX,y-startY)>5)dragging=true;
                    if(dragging){
                        cancelSurfaceTurn();
                        hint=null;
                        float dx=(x-px)*.012f,dy=(y-py)*.012f;
                        yaw-=dx;pitch=clamp(pitch+dy,-1.57f,1.57f);
                        vx=vy=0;
                    }
                    px=x;py=y;
                }
                break;
            case MotionEvent.ACTION_UP:
                if(menu==1&&menuDragging){
                    menuDragging=false;
                    pageOffset=0;
                }
                if(!dragging&&!multi&&Math.hypot(x-startX,y-startY)<10){
                    tap(x,y);
                    if(clicks)playSoundEffect(SoundEffectConstants.CLICK);
                }
                break;
        }
        invalidate();return true;
    }
}

final class LifePulse {
    static final int MS=1500;
    static int opacity(long elapsed){
        if(elapsed<0||elapsed>=MS)return 255;
        return 255-(int)Math.round(100*(1-Math.cos(2*Math.PI*(elapsed%500)/500.0)));
    }
}
