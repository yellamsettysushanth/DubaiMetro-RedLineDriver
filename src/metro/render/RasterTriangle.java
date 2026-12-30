package metro.render;

import java.util.Arrays;

/** Projected triangle. Attribute planes contain 1/z and perspective-divided varyings. */
final class RasterTriangle {
    static final class Vertex {
        double x,y,z,u,v,light;
        void interpolate(Vertex a,Vertex b,double t) {
            x=a.x+(b.x-a.x)*t; y=a.y+(b.y-a.y)*t; z=a.z+(b.z-a.z)*t;
            u=a.u+(b.u-a.u)*t; v=a.v+(b.v-a.v)*t; light=a.light+(b.light-a.light)*t;
        }
    }

    /** Fragments of transparent glass, lamps and signs at one screen band. */
    static final class Layers {
        private int[] head=new int[0], touched=new int[1024], next=new int[8192], rgba=new int[8192];
        private float[] z=new float[8192];
        private int used, active, origin;
        void begin(int offset,int size) {
            origin=offset;
            if(head.length<size) head=new int[size];
            used=1; active=0;
        }
        void put(int index,float q,int rgb,int alpha) {
            if(used==next.length) {
                next=Arrays.copyOf(next,used*2); rgba=Arrays.copyOf(rgba,used*2); z=Arrays.copyOf(z,used*2);
            }
            int pixel=index-origin, first=head[pixel], at=used++;
            if(first==0) {
                if(active==touched.length) touched=Arrays.copyOf(touched,active*2);
                touched[active++]=pixel;
            }
            z[at]=q; rgba[at]=alpha<<24|rgb&0xffffff;
            // Maintain far-to-near order at the actual pixel, including intersecting panes.
            if(first==0 || z[first]>=q) { next[at]=first; head[pixel]=at; }
            else {
                int prev=first;
                while(next[prev]!=0 && z[next[prev]]<q) prev=next[prev];
                next[at]=next[prev]; next[prev]=at;
            }
        }
        void resolve(int[] pixels) {
            for(int i=0;i<active;i++) {
                int p=touched[i], dst=pixels[p+origin];
                for(int f=head[p];f!=0;f=next[f]) {
                    int src=rgba[f], a=src>>>24, inv=255-a;
                    int r=(((src>>16)&255)*a+((dst>>16)&255)*inv+127)/255;
                    int g=(((src>>8)&255)*a+((dst>>8)&255)*inv+127)/255;
                    int b=((src&255)*a+(dst&255)*inv+127)/255;
                    int oa=a+((dst>>>24)*inv+127)/255;
                    dst=oa<<24|r<<16|g<<8|b;
                }
                pixels[p+origin]=dst;
                head[p]=0;
            }
        }
    }

    private double x0,y0,x1,y1,y2,longSlope,upperSlope,lowerSlope;
    private double q0,u0,v0,l0,qx,qy,ux,uy,vx,vy,lx,ly;
    int minY,maxY,alpha;
    private int red,green,blue,material,variant;
    private double depthBias;
    private Surface surface;
    private SunShadow shadows;

    boolean setup(Vertex a,Vertex b,Vertex c,int w,int h,int tint,int type,int seed,int opacity,double bias,Surface textures,SunShadow shadows) {
        if(a.y>b.y) { Vertex t=a;a=b;b=t; }
        if(b.y>c.y) { Vertex t=b;b=c;c=t; }
        if(a.y>b.y) { Vertex t=a;a=b;b=t; }
        x0=a.x; y0=a.y; x1=b.x; y1=b.y; y2=c.y;
        double bx=b.x-a.x,by=b.y-a.y,cx=c.x-a.x,cy=c.y-a.y;
        double det=bx*cy-by*cx;
        minY=Math.max(0,(int)Math.ceil(y0-.5));
        maxY=Math.min(h,(int)Math.ceil(y2-.5));
        if(minY>=maxY || Math.abs(det)<.006 || Math.max(a.x,Math.max(b.x,c.x))<.5 || Math.min(a.x,Math.min(b.x,c.x))>w-.5) return false;
        longSlope=cx/cy; upperSlope=by==0 ? 0 : bx/by;
        lowerSlope=cy==by ? 0 : (cx-bx)/(cy-by);
        double inv=1/det;
        q0=a.z; u0=a.u; v0=a.v; l0=a.light;
        qx=((b.z-q0)*cy-(c.z-q0)*by)*inv; qy=(bx*(c.z-q0)-cx*(b.z-q0))*inv;
        ux=((b.u-u0)*cy-(c.u-u0)*by)*inv; uy=(bx*(c.u-u0)-cx*(b.u-u0))*inv;
        vx=((b.v-v0)*cy-(c.v-v0)*by)*inv; vy=(bx*(c.v-v0)-cx*(b.v-v0))*inv;
        lx=((b.light-l0)*cy-(c.light-l0)*by)*inv; ly=(bx*(c.light-l0)-cx*(b.light-l0))*inv;
        red=tint>>16&255; green=tint>>8&255; blue=tint&255;
        this.shadows=shadows; material=type; variant=seed; alpha=opacity; surface=textures;
        depthBias=1+Math.max(-2,Math.min(2,bias))*0.000001;
        return true;
    }

    void draw(FrameTarget target,Layers layers,int start,int end) {
        int w=target.width();
        for(int y=Math.max(start,minY);y<Math.min(end,maxY);y++) {
            double dy=y+.5-y0;
            double a=x0+longSlope*dy;
            double b=y+.5<y1 ? x0+upperSlope*dy : x1+lowerSlope*(y+.5-y1);
            int left=Math.max(0,(int)Math.ceil(Math.min(a,b)-.5));
            int right=Math.min(w,(int)Math.ceil(Math.max(a,b)-.5));
            double dx=left+.5-x0;
            double q=q0+qx*dx+qy*dy, u=u0+ux*dx+uy*dy, v=v0+vx*dx+vy*dy, l=l0+lx*dx+ly*dy;
            int i=y*w+left;
            if(material==Surface.PLAIN && l0==0 && lx==0 && ly==0 && shadows==null && alpha==255) {
                int color=0xff000000|red<<16|green<<8|blue;
                for(int x=left;x<right;x++,i++,q+=qx) {
                    float depth=(float)(q*depthBias);
                    if(depth>target.depth[i]) { target.depth[i]=depth; target.pixels[i]=color; }
                }
                continue;
            }
            for(int x=left;x<right;) {
                int count=Math.min(8,right-x);
                int span=count>1 ? count-1 : 1;
                double inv=1/q, invEnd=1/Math.max(.000001,q+qx*span);
                double s=u*inv,t=v*inv,light=l*inv;
                double ds=((u+ux*span)*invEnd-s)/span,dt=((v+vx*span)*invEnd-t)/span;
                double dl=((l+lx*span)*invEnd-light)/span;
                if(shadows!=null) {
                    double darkness=(red*.23+green*.34+blue*.13)*.52;
                    double aShade=(1-shadows.visibility(x,y,inv))*darkness;
                    double bShade=(1-shadows.visibility(x+span,y,invEnd))*darkness;
                    light-=aShade; dl-=(bShade-aShade)/span;
                }
                int mip=0,mask=0,shift=0;
                int[] tex=null;
                if(material!=Surface.PLAIN) {
                    double size=Math.max(Math.abs(ds)+Math.abs(dt),(Math.abs(uy-s*qy)+Math.abs(vy-t*qy))*inv);
                    mip=Math.min(8,Math.max(0,Math.getExponent(Math.max(1,size))));
                    tex=surface.level(material,variant,mip); shift=8-mip; mask=(1<<shift)-1;
                }
                for(int j=0;j<count;j++,i++,q+=qx,s+=ds,t+=dt,light+=dl) {
                    float depth=(float)(q*depthBias);
                    if(depth<=target.depth[i]) continue;
                    int val=(int)light, r=red+val,g=green+val,bv=blue+val;
                    if(tex!=null) {
                        // The positive offset keeps truncation equivalent to floor across the entire route.
                        int tx=(((int)(s+1048576))>>mip)&mask, ty=(((int)(t+1048576))>>mip)&mask;
                        int d=tex[(ty<<shift)+tx];
                        if(material==Surface.FROND && (d>>>24)<85) continue;
                        r+=((d>>16)&255)-128; g+=((d>>8)&255)-128; bv+=(d&255)-128;
                    }
                    int rgb=Surface.pack(r,g,bv);
                    if(alpha==255) { target.depth[i]=depth; target.pixels[i]=0xff000000|rgb; }
                    else layers.put(i,depth,rgb,alpha);
                }
                x+=count; u+=ux*count; v+=vx*count; l+=lx*count;
            }
        }
    }
}
