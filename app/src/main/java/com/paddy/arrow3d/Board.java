package com.paddy.arrow3d;
import java.util.*;

final class Board {
    static final String[] names={"Cube","Step","Pillar","Cross","Stairs","Arch","Crown","Bolt","Wing","Spire"};
    static final String[] shapes={"1","10/11","1/1","010/111/010","100/110/111","111/101","101/111","110/011","121/010","010/121/222"};
    static final int COUNT=2000, W=32;
    static final int[] dirs={1,-1,W,-W};
    final ArrayList<Plane> planes=new ArrayList<>();
    final ArrayList<Tile> tiles=new ArrayList<>();
    final ArrayList<Arrow> arrows=new ArrayList<>();
    final int n,kind;
    final float[] center=new float[3];
    float radius;
    Random random;
    static class Arrow {
        int[] cells;
        int dir,id;
        Plane plane;
        boolean gone, boostedEscape;
        long start;
        int effect;
        boolean free(){
            for(int k=cells[0]+dir;plane.mask[k];k+=dir){
                Arrow a=plane.owner[k];
                if(a!=null && a!=this && !a.gone)return false;
            }
            return true;
        }
    }
    static class Plane {
        int axis,u,v,sign,pos;
        boolean[] mask=new boolean[W*W];
        Arrow[] owner=new Arrow[W*W];
        ArrayList<Arrow> list=new ArrayList<>();
    }
    static class Tile {
        Plane p;
        int x,y;
        float depth;
        float[] xyz=new float[3];
    }
    Board(int level){
        random=new Random(211L+level*7919L);
        kind=level%names.length;
        n=(kind==0?6:kind<3?4:3)+Math.min(3,level/400);
        String[] rows=shapes[kind].split("/");
        boolean[][][] solid=new boolean[6][6][6];
        for(int y=0;y<rows.length;y++)for(int x=0;x<rows[y].length();x++)
            for(int z=0;z<rows[y].charAt(x)-48;z++){
                solid[x+1][rows.length-y][z+1]=true;
                center[2]=Math.max(center[2],(z+1)*.5f);
            }
        center[0]=rows[0].length()*.5f;center[1]=rows.length*.5f;
        for(int i=1;i<=3;i++)for(int j=1;j<=3;j++)for(int k=1;k<=3;k++){
            if(!solid[i][j][k])continue;
            int[] c={i,j,k};
            for(int a=0;a<3;a++)for(int s=-1;s<=1;s+=2){
                c[a]+=s;boolean hidden=solid[c[0]][c[1]][c[2]];c[a]-=s;
                if(hidden)continue;
                int pos=c[a]-(s<0?1:0);
                Plane p=null;
                for(Plane b:planes)if(b.axis==a&&b.pos==pos&&b.sign==s)p=b;
                if(p==null){
                    p=new Plane();p.axis=a;p.pos=pos;p.sign=s;p.u=(a+1)%3;p.v=(a+2)%3;planes.add(p);
                }
                Tile t=new Tile();t.p=p;t.x=(c[p.u]-1)*n;t.y=(c[p.v]-1)*n;
                float r=0;
                for(int m=0;m<3;m++){
                    t.xyz[m]=c[m]-0.5f-center[m];
                    float d=Math.abs(t.xyz[m])+.5f;r+=d*d;
                }
                radius=Math.max(radius,(float)Math.sqrt(r));
                tiles.add(t);
                for(int x=1;x<=n;x++)for(int y=1;y<=n;y++)p.mask[t.x+x+W*(t.y+y)]=true;
            }
        }
        for(Plane p:planes)fill(p,level);
    }
    // Carve in removal order. A head may only point through previously carved cells.
    void fill(Plane p,int level){
        boolean[] open=p.mask.clone();
        int[] path=new int[24];
        while(true){
            int best=-999,h=0,dir=0;
            for(int i=W;i<open.length-W;i++)if(open[i])for(int d:dirs){
                int k=i+d;
                while(p.mask[k]&&!open[k])k+=d;
                if(open[k])continue;
                int score=random.nextInt(12)+(open[i-d]?30:0)+(k!=i+d?6:0);
                if(score>best){best=score;h=i;dir=d;}
            }
            if(h==0)break;
            int len=1;
            path[0]=h;open[h]=false;
            int limit=4+random.nextInt(6+Math.min(10,level/150));
            while(len<limit){
                int next=0;best=-999;
                for(int d:dirs){
                    int k=path[len-1]+d;
                    if(!open[k]||(len==1&&d!=-dir))continue;
                    int score=random.nextInt(12);
                    for(int e:dirs)if(open[k+e])score-=4;
                    if(score>best){best=score;next=k;}
                }
                if(next==0)break;
                path[len++]=next;open[next]=false;
            }
            Arrow a=new Arrow();a.dir=dir;a.cells=Arrays.copyOf(path,len);
            a.plane=p;a.id=arrows.size();arrows.add(a);p.list.add(a);
            for(int i:a.cells)p.owner[i]=a;
        }
    }
}
