package metro.render;

import metro.sim.TimeOfDay;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.InputStream;
import java.io.IOException;
import java.util.EnumMap;
import javax.imageio.ImageIO;

/** Cylindrical desert atmosphere sampled along camera rays, with a stationary skyline and moving cirrus. */
public final class SkyRenderer {
    private static final int W=2048,H=512, MASK=W-1;
    private static final double TAU=Math.PI*2;
    private static final EnumMap<TimeOfDay,Dome> CACHE=new EnumMap<>(TimeOfDay.class);
    private final Palette palette;
    private final Dome dome;
    private BufferedImage view,screen;
    private int[] enlarged;
    private int[] pixels;
    private int[] colour;
    private int cachedShift=Integer.MIN_VALUE,cachedBlueHour=-1;
    private static int blend(int a,int b,int weight) {
        int inv=256-weight;
        return (((a&0xFF00FF)*inv+(b&0xFF00FF)*weight)>>>8&0xFF00FF)
                |(((a&0xFF00)*inv+(b&0xFF00)*weight)>>>8&0xFF00);
    }
    private void cacheDome(int shift,int twilight,int tint) {
        if(cachedShift==shift && cachedBlueHour==twilight) return;
        if(colour==null) colour=new int[W*H];
        for(int y=0;y<H;y++) {
            int off=y*W;
            for(int x=0;x<W;x++) {
                int i=off+x, cloud=dome.cloud[off+((x+shift)&MASK)]&255;
                int col=cloud==0 ? dome.sky[i] : blend(dome.sky[i],tint,cloud);
                int city=dome.skyline[i];
                if(city!=0) col=blend(col,city,city>>>24);
                colour[i]=twilight==0 ? col : blend(col,0x334867,twilight);
            }
        }
        cachedShift=shift; cachedBlueHour=twilight;
    }
    private double[] ua,va,ub,vb;
    private double time;
    private double lastPitch=Double.NaN,lastYaw,lastRoll,lastFov,lastTime;
    private int lastWidth,lastHeight;
    private static final class Dome {
        final int[] sky=new int[W*H], skyline=new int[W*H];
        final byte[] cloud=new byte[W*H];
    }
    public SkyRenderer(Palette palette) {
        this.palette=palette;
        synchronized(CACHE) { dome=CACHE.computeIfAbsent(palette.time,t->bake(palette)); }
    }
    public void setTime(double seconds) { time=seconds; }
    private static double sat(double v) { return Math.max(0,Math.min(1,v)); }
    private static int mix(int c,int d,double t) {
        return Surface.pack((int)(((c>>16)&255)*(1-t)+((d>>16)&255)*t),
                (int)(((c>>8)&255)*(1-t)+((d>>8)&255)*t),(int)((c&255)*(1-t)+(d&255)*t));
    }
    private static double hash(int x,int y) {
        int n=x*1597334677+y*381201581;
        n=(n^(n>>>15))*0x27d4eb2d; return (n>>>8)/16777216.;
    }
    private static double noise(double x,double y,int cells) {
        double sx=x*cells,sy=y*cells;
        int i=(int)Math.floor(sx),j=(int)Math.floor(sy);
        double u=sx-i,v=sy-j; u=u*u*(3-2*u); v=v*v*(3-2*v);
        double a=hash(i&(cells-1),j),b=hash((i+1)&(cells-1),j);
        double c=hash(i&(cells-1),j+1),d=hash((i+1)&(cells-1),j+1);
        return (a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;
    }
    private static Dome bake(Palette p) {
        BufferedImage photo=null;
        try(InputStream in=SkyRenderer.class.getResourceAsStream("/assets/skyline.png")) {
            if(in!=null) photo=ImageIO.read(in);
        } catch(IOException ex) { throw new IllegalStateException("Cannot decode skyline",ex); }
        Dome out=new Dome();
        double sunAz=Math.atan2(p.sunDir.x,p.sunDir.z);
        double[] azCos=new double[W];
        for(int x=0;x<W;x++) azCos[x]=Math.cos(x*TAU/W-sunAz);
        for(int y=0;y<H;y++) {
            double el=(.5-y/(double)(H-1))*Math.PI;
            double sin=Math.sin(el), cos=Math.cos(el), height=Math.max(0,sin);
            double rayleigh=1-Math.exp(-3.3*height), top=sat((height-.2)/.8);
            int base=mix(mix(p.skyHorizon.getRGB(),p.skyMid.getRGB(),rayleigh),p.skyTop.getRGB(),top);
            for(int x=0;x<W;x++) {
                int i=y*W+x; double u=x/(double)W;
                if(el<0) {
                    out.sky[i]=mix(p.groundFar.getRGB(),p.ground.getRGB(),1-Math.exp(el*11));
                    continue;
                }
                double dot=sin*p.sunDir.y+cos*Math.sqrt(1-p.sunDir.y*p.sunDir.y)*azCos[x];
                double mie=.008/Math.pow(Math.max(.015,1.045-dot),1.22);
                int sky=mix(base,p.sun.getRGB(),sat(mie*(p.night?.20:1)));
                double disk=sat((dot-.99970)*18000);
                if(disk>0) sky=mix(sky,p.night?0xD2DDEF:0xFFF7D7,disk);
                if(p.night && el>.11 && hash(x,y)>.9996) sky=mix(sky,0xD5E0FB,hash(y,x)*.58);
                out.sky[i]=sky;
                if(!p.night && el>.016 && el<1.45) {
                    double v=el*.8,warp=noise(u,v,8)*.16;
                    double clouds=.48*noise(u,v+warp,8)+.28*noise(u,v+warp,16)+.16*noise(u,v+warp,32)+.08*noise(u,v+warp,64);
                    out.cloud[i]=(byte)(sat((clouds-.42)*1.9)*sat(el*6)*100);
                }
                if(photo!=null && el<.31) {
                    double repeat=u*4, tile=repeat-Math.floor(repeat);
                    if(((int)repeat&1)==1) tile=1-tile;
                    int px=(int)(tile*(photo.getWidth()-1)),py=(int)((1-el/.31)*(photo.getHeight()-1));
                    int argb=photo.getRGB(px,py),a=argb>>>24;
                    if(a>0) {
                        int col=Surface.pack((int)(((argb>>16)&255)*p.tint[0]),(int)(((argb>>8)&255)*p.tint[1]),(int)((argb&255)*p.tint[2]));
                        col=mix(col,p.haze.getRGB(),.43+.20*(1-el/.31));
                        if(p.night && a>220 && hash(px,py)>.955) col=mix(col,0xE7CD9F,.58);
                        out.skyline[i]=a<<24|col;
                    }
                }
            }
        }
        return out;
    }
    public int prepare(Camera c) {
        int w=Math.max(1,(c.width()+1)/2),h=Math.max(1,(c.height()+1)/2);
        if(view==null || view.getWidth()!=w || view.getHeight()!=h) {
            view=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
            pixels=((DataBufferInt)view.getRaster().getDataBuffer()).getData();
            int cols=(w+15)/16+1;
            ua=new double[cols]; ub=new double[cols]; va=new double[cols]; vb=new double[cols];
            lastPitch=Double.NaN;
        }
        if(screen==null || screen.getWidth()!=c.width() || screen.getHeight()!=c.height()) {
            screen=new BufferedImage(c.width(),c.height(),BufferedImage.TYPE_INT_RGB);
            enlarged=((DataBufferInt)screen.getRaster().getDataBuffer()).getData();
        }
        return h;
    }
    private void rayRow(Camera c,int y,double[] u,double[] v) {
        int w=view.getWidth(),h=view.getHeight();
        double cp=Math.cos(c.pitch),sp=Math.sin(c.pitch),cr=Math.cos(c.roll),sr=Math.sin(c.roll);
        double inv=c.width()/(double)w/c.focal(), up=(h*.5-y)*c.height()/h/c.focal();
        for(int i=0;i<u.length;i++) {
            double right=(Math.min(w,i*16)-w*.5)*inv;
            double rx=right*cr-up*sr,ry=right*sr+up*cr;
            double forward=cp-ry*sp, vertical=sp+ry*cp;
            u[i]=(c.yaw+Math.atan2(rx,forward))*W/TAU;
            v[i]=(.5-Math.atan2(vertical,Math.hypot(rx,forward))/Math.PI)*(H-1);
        }
    }
    private static double near(double a,double b) { return b-W*Math.rint((b-a)/W); }
    public void draw(Graphics2D g,Camera c) {
        prepare(c);
        if(c.yaw!=lastYaw || c.pitch!=lastPitch || c.roll!=lastRoll || c.hfovDeg!=lastFov || lastWidth!=c.width() || lastHeight!=c.height() ||
                (!palette.night && (int)(time*.47)!=cachedShift) || (int)(palette.twilight()*150)!=cachedBlueHour) {
            project(c);
            upscale();
            lastYaw=c.yaw; lastPitch=c.pitch; lastRoll=c.roll; lastFov=c.hfovDeg; lastTime=time; lastWidth=c.width(); lastHeight=c.height();
        }
        g.drawImage(screen,0,0,null);
    }
    private static int average(int a,int b) { return (a&b)+(((a^b)&0xfefefe)>>>1); }
    private void upscale() {
        int w=screen.getWidth(), h=screen.getHeight(),small=view.getWidth();
        for(int y=0;y<h;y++) {
            int row=(y>>1)*small,next=Math.min(row+small,pixels.length-small),i=y*w;
            for(int x=0;x<w;x+=2) {
                int j=x>>1,k=Math.min(small-1,j+1);
                int a=pixels[row+j],b=pixels[row+k];
                if((y&1)!=0) { a=average(a,pixels[next+j]); b=average(b,pixels[next+k]); }
                enlarged[i+x]=a;
                if(x+1<w) enlarged[i+x+1]=average(a,b);
            }
        }
    }
    private void project(Camera c) {
        int w=view.getWidth(),h=view.getHeight();
        int shift=(int)Math.floor(time*.47),cloudTint=palette.time==TimeOfDay.SUNSET ? 0xF5C8B5 : 0xEFF2F1;
        double twilight=palette.twilight();
        cacheDome(palette.night ? 0 : shift,(int)(twilight*150),cloudTint);
        rayRow(c,0,ua,va);
        for(int row=0;row<h;row+=16) {
            int stop=Math.min(h,row+16);
            rayRow(c,stop,ub,vb);
            for(int y=row;y<stop;y++) {
                double t=(y+.5-row)/(stop-row);
                for(int k=0;k<ua.length-1;k++) {
                    int start=k*16,end=Math.min(w,start+16);
                    double u=ua[k]+(near(ua[k],ub[k])-ua[k])*t;
                    double u1=ua[k+1]+(near(ua[k+1],ub[k+1])-ua[k+1])*t;
                    double v=va[k]+(vb[k]-va[k])*t,v1=va[k+1]+(vb[k+1]-va[k+1])*t;
                    double du=(near(u,u1)-u)/(end-start),dv=(v1-v)/(end-start);
                    for(int x=start;x<end;x++,u+=du,v+=dv) {
                        int off=(int)Math.max(0,Math.min(H-1,v))*W;
                        int s=(int)(u+W*1024)&MASK,i=off+s;
                        pixels[y*w+x]=colour[i];
                    }
                }
            }
            double[] swap=ua;ua=ub;ub=swap; swap=va;va=vb;vb=swap;
        }
    }
}
