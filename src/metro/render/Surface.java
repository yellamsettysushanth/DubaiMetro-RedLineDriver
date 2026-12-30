package metro.render;

import java.util.Random;

/** Albedo detail in metres. Mip levels average the radiance, including luminous rooms. */
final class Surface {
    static final int PLAIN=0, FACADE=1, MASONRY=2, METAL=3, CONCRETE=4, ROAD=5, TILE=6, TACTILE=7, FROND=8;
    static final int SIZE = 256;
    private final int[][][][] maps = new int[9][4][9][];
    private final boolean evening, night;

    Surface(Palette p) {
        evening = p.time == metro.sim.TimeOfDay.SUNSET;
        night = p.night;
        for (int type=1; type<maps.length; type++) {
            for (int variant=0; variant<4; variant++) bake(type,variant);
        }
    }

    int[] level(int type, int variant, int level) { return maps[type][variant & 3][level]; }

    static int type(Poly p) {
        if (p.has(Poly.FROND)) return FROND;
        if (p.has(Poly.WINDOWS)) return p.has(Poly.GLASS) ? FACADE : MASONRY;
        if (p.has(Poly.TACTILE)) return TACTILE;
        if (p.has(Poly.STONE_TILE)) return TILE;
        if (p.has(Poly.ASPHALT)) return ROAD;
        if (p.has(Poly.METAL)) return METAL;
        if (p.has(Poly.CONCRETE)) return CONCRETE;
        return PLAIN;
    }

    static double density(int type) {
        switch (type) {
            case FACADE: case MASONRY: return 9.2;
            case METAL: return 43;
            case TACTILE: return 160;
            case CONCRETE: return 18;
            case ROAD: case TILE: return 54;
            default: return 1;
        }
    }

    private void bake(int type,int variant) {
        int[][] levels=maps[type][variant];
        int[] pixels=levels[0]=new int[SIZE*SIZE];
        Random noise=new Random(type*1567L+variant);
        double[][] rooms=new double[8][16];
        for (double[] floor:rooms) for(int i=0;i<floor.length;i++) floor[i]=noise.nextDouble();
        for(int y=0;y<SIZE;y++) {
            int brush=noise.nextInt(9)-4;
            for(int x=0;x<SIZE;x++) {
                int delta=0, warm=0, cool=0;
                int grain=noise.nextInt(11)-5;
                if(type==FACADE || type==MASONRY) {
                    int row=y&31, col=x&15;
                    double room=rooms[y>>5][x>>4];
                    int sill=type==MASONRY ? 8+variant : 3+variant;
                    boolean frame=row<sill || col<(type==MASONRY ? 3 : 1);
                    if(frame) delta=type==MASONRY ? 13 : -23;
                    else {
                        delta=(type==MASONRY ? -42 : -9)+(int)(room*15)+row/5;
                        if((night || evening) && room>(night ? .66 : .87)) {
                            warm=(int)((night ? 102 : 42)*(0.35+0.65*room));
                            if((col+variant)%11==0 || (row>14 && col<5)) warm/=3;
                            cool=room>.82 ? warm*2/3 : 0;
                        }
                        if(row>25 && room<.32) delta-=8;
                    }
                    if(row==sill || col==2) delta+=10;
                } else if(type==METAL) {
                    delta=brush+grain/2+((y&63)==0 ? -14 : 0);
                } else if(type==CONCRETE) {
                    delta=grain/2+(int)(3*Math.cos(x*.08)+2*Math.sin(y*.16));
                    if((x&127)==0) delta-=10;
                    if((x&63)<2 && (y&63)<2) delta-=17;
                } else if(type==ROAD) {
                    delta=grain+noise.nextInt(9)-4;
                } else if(type==TILE) {
                    delta=grain/2+(((x>>5)+(y>>5))%2)*3;
                    if((x&31)==0 || (y&31)==0) delta-=19;
                } else if(type==FROND) {
                    double across=(x-127.5)/127.5;
                    double axis=y/255.;
                    double offset=Math.abs(across)*13;
                    double leaflet=(y-offset*1.8-4*Math.sin(across*3))*.12;
                    double distance=Math.abs(leaflet-Math.rint(leaflet));
                    double envelope=.07+.91*Math.pow(Math.max(0,Math.sin(axis*Math.PI)),.65);
                    boolean leaf=Math.abs(across)<envelope && distance<.33-.17*Math.abs(across);
                    int alpha=leaf || Math.abs(across)<.022 ? 255 : 0;
                    delta=(int)(14*across-6*distance+grain/3);
                    pixels[y*SIZE+x]=alpha<<24|pack(128+delta,128+delta,128+delta);
                    continue;
                } else {
                    int dx=(x&15)-8,dy=(y&15)-8;
                    delta=dx*dx+dy*dy<16 ? 8-dy*5 : 0;
                }
                pixels[y*SIZE+x]=pack(128+delta+warm,128+delta+warm*3/4,128+delta+warm/3+cool);
            }
        }
        for(int l=1;l<9;l++) {
            int n=SIZE>>l, stride=n*2;
            int[] prev=levels[l-1], next=levels[l]=new int[n*n];
            for(int y=0;y<n;y++) for(int x=0;x<n;x++) {
                int i=y*2*stride+2*x;
                int a=prev[i], b=prev[i+1], c=prev[i+stride], d=prev[i+stride+1];
                next[y*n+x]=(((a&0xfcfcfc)+(b&0xfcfcfc)+(c&0xfcfcfc)+(d&0xfcfcfc))>>>2)&0xffffff;
                if(type==FROND) {
                    int alpha=((a>>>24)+(b>>>24)+(c>>>24)+(d>>>24))/4;
                    next[y*n+x]|=alpha<<24;
                }
            }
        }
    }
    static int pack(int r,int g,int b) {
        return (clamp(r)<<16)|(clamp(g)<<8)|clamp(b);
    }
    static int clamp(int c) { return Math.max(0,Math.min(255,c)); }
}
