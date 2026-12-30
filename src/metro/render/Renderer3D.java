package metro.render;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import metro.render.RasterTriangle.Vertex;

/** CPU rasterizer. Geometry is clipped in camera space and shared by independent screen bands. */
public final class Renderer3D {
    private static final int WORKERS=Math.max(1,Math.min(8,Runtime.getRuntime().availableProcessors()));
    private static final ExecutorService POOL=Executors.newFixedThreadPool(WORKERS,r->{
        Thread t=new Thread(r,"metro-raster"); t.setDaemon(true); return t;
    });
    public static int bandCount() { return WORKERS; }
    private static final Map<metro.sim.TimeOfDay,Surface> SURFACES=new EnumMap<>(metro.sim.TimeOfDay.class);
    private static synchronized Surface materials(Palette p) {
        return SURFACES.computeIfAbsent(p.time,k->new Surface(p));
    }
    private final Camera camera=new Camera();
    private Palette palette;
    private Surface textures;
    private SunShadow shadows;
    public void setShadows(SunShadow value) {
        shadows=value;
        if(value!=null) value.camera(camera);
    }
    private final FrameTarget overlayTarget=new FrameTarget();
    private boolean highQuality=true;
    private double slopeX,slopeY,radiusX,radiusY;
    private static final double FAR=9000;
    private int polyCount,used;
    private final List<RasterTriangle> triangles=new ArrayList<>();
    private final List<Sprite> sprites=new ArrayList<>();
    private final double[] tmp=new double[3];
    private Vertex[] points=vertices(48),scratch=vertices(48);
    private static final class Band {
        final ArrayList<RasterTriangle> solid=new ArrayList<>(),glass=new ArrayList<>();
        void clear() { solid.clear(); glass.clear(); }
    }
    private Band[] bins=new Band[0];
    private RasterTriangle.Layers[] layers=new RasterTriangle.Layers[0];
    private final Map<TextKey,BufferedImage> labels=new LinkedHashMap<>(128,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<TextKey,BufferedImage> e) { return size()>384; }
    };
    private static Vertex[] vertices(int n) {
        Vertex[] v=new Vertex[n];
        for(int i=0;i<n;i++) v[i]=new Vertex();
        return v;
    }
    public Camera camera() { return camera; }
    public Palette palette() { return palette; }
    public void setHighQuality(boolean value) { highQuality=value; }
    public boolean highQuality() { return highQuality; }
    public int lastPolyCount() { return polyCount; }
    public double drawDistance() { return 2600; }
    public void begin(int w,int h,Palette p) {
        if(palette!=p) { textures=materials(p); palette=p; }
        camera.setup(w,h); shadows=null; polyCount=used=0; sprites.clear();
        slopeX=w*.5/camera.focal; slopeY=h*.5/camera.focal;
        radiusX=Math.sqrt(1+slopeX*slopeX); radiusY=Math.sqrt(1+slopeY*slopeY);
    }
    public boolean visible(double x,double y,double z,double radius,double maxDist) {
        camera.toCamera(x,y,z,tmp);
        double d=tmp[2],limit=Math.min(FAR,maxDist)+radius;
        return d+radius>=Camera.NEAR && d-radius<=FAR &&
                Math.abs(tmp[0])<=slopeX*d+radius*radiusX && Math.abs(tmp[1])<=slopeY*d+radius*radiusY &&
                tmp[0]*tmp[0]+tmp[1]*tmp[1]+d*d<=limit*limit;
    }
    public double distanceTo(double x,double y,double z) {
        double dx=x-camera.x,dy=y-camera.y,dz=z-camera.z;
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }
    public void submitAll(List<Poly> polys) { for(int i=0;i<polys.size();i++) submit(polys.get(i)); }
    public void submitGroup(List<Poly> polys) { submitAll(polys); }

    private double distance(Vertex v,int plane) {
        switch(plane) {
            case 0: return v.z-Camera.NEAR;
            case 1: return FAR-v.z;
            case 2: return v.z*slopeX+v.x;
            case 3: return v.z*slopeX-v.x;
            case 4: return v.z*slopeY+v.y;
            default:return v.z*slopeY-v.y;
        }
    }
    private int clip(int n,int plane) {
        Vertex prev=points[n-1];
        double a=distance(prev,plane);
        int out=0;
        for(int i=0;i<n;i++) {
            Vertex v=points[i];
            double b=distance(v,plane);
            if((a<0)!=(b<0)) scratch[out++].interpolate(prev,v,a/(a-b));
            if(b>=0) scratch[out++].interpolate(v,v,0);
            prev=v; a=b;
        }
        Vertex[] swap=points; points=scratch; scratch=swap;
        return out;
    }
    public void submit(Poly p) {
        double dx=camera.x-p.cxw,dy=camera.y-p.cyw,dz=camera.z-p.czw;
        double d2=dx*dx+dy*dy+dz*dz;
        double limit=Math.min(p.lod,p.has(Poly.FAR) ? FAR : drawDistance());
        if(d2>limit*limit || p.n<3) return;
        double facing=dx*p.nx+dy*p.ny+dz*p.nz;
        if(facing<=0 && p.has(Poly.CULL)) return;
        int n=p.n, intersection=63, union=0;
        if(points.length<n+12) { points=vertices(n*2+12); scratch=vertices(points.length); }
        for(int i=0;i<n;i++) {
            camera.toCamera(p.x[i],p.y[i],p.z[i],tmp);
            Vertex v=points[i];
            v.x=tmp[0]; v.y=tmp[1]; v.z=tmp[2];
            int mask=(v.z<Camera.NEAR?1:0)|(v.z>FAR?2:0)|(v.x< -v.z*slopeX?4:0)|(v.x>v.z*slopeX?8:0)|
                    (v.y< -v.z*slopeY?16:0)|(v.y>v.z*slopeY?32:0);
            intersection &=mask; union |=mask;
        }
        if(intersection!=0) return;
        int material=Surface.type(p);
        boolean reflective=p.has(Poly.GLASS) || p.has(Poly.METAL);
        double dist=Math.sqrt(d2);
        int tint=albedo(p,facing<0 ? -1 : 1,dist);
        double density=Surface.density(material);
        boolean horizontal=Math.abs(p.ny)>.67;
        double normalXZ=Math.sqrt(p.nx*p.nx+p.nz*p.nz);
        double tu=normalXZ>1e-8 ? p.nz/normalXZ : 1, tv=normalXZ>1e-8 ? -p.nx/normalXZ : 0;
        boolean shadowed=shadows!=null && dist<1200 && p.alpha>.9 && !p.has(Poly.EMISSIVE);
        boolean mapped=shadowed && highQuality && p.ny>.75 && (p.has(Poly.ASPHALT)||p.has(Poly.STONE_TILE)||p.has(Poly.CONCRETE));
        double darkness=((tint>>16&255)*.23+(tint>>8&255)*.34+(tint&255)*.13)*.52;
        for(int i=0;i<n;i++) {
            Vertex v=points[i];
            v.u=density*(horizontal ? p.x[i] : p.x[i]*tu+p.z[i]*tv)+(p.seed&255);
            v.v=density*(horizontal ? p.z[i] : p.y[i]);
            if(material==Surface.FROND) {
                v.u=(i==0 || i==3) ? .5 : 255.5;
                v.v=(p.seed&3)*64+(i<2 ? .25 : 63.75);
            }
            v.light=reflective ? reflection(p,i,facing<0 ? -1 : 1) : 0;
            if(shadowed && !mapped) v.light-=darkness*(1-shadows.world(p.x[i],p.y[i],p.z[i]));
        }
        for(int plane=0;union!=0 && plane<6;plane++) if((union&(1<<plane))!=0) {
            n=clip(n,plane);
            if(n<3) return;
        }
        for(int i=0;i<n;i++) {
            Vertex v=points[i]; double q=1/v.z;
            v.x=camera.cx+v.x*camera.focal*q; v.y=camera.cy-v.y*camera.focal*q;
            v.z=q; v.u*=q; v.v*=q; v.light*=q;
        }
        int before=used;
        int opacity=Math.max(0,Math.min(255,Math.round(p.alpha*255)));
        for(int i=2;i<n;i++) {
            if(used==triangles.size()) triangles.add(new RasterTriangle());
            RasterTriangle triangle=triangles.get(used);
            if(triangle.setup(points[0],points[i-1],points[i],camera.width,camera.height,tint,material,p.seed,opacity,p.bias,textures,mapped ? shadows : null)) used++;
        }
        if(used>before) polyCount++;
    }

    private int albedo(Poly p,double side,double dist) {
        boolean emissive=p.has(Poly.EMISSIVE) || (palette.night && p.has(Poly.NIGHT_GLOW));
        double ny=p.ny*side;
        double sun=(1-.76*palette.twilight())*Math.max(0,(p.nx*palette.sunDir.x+p.ny*palette.sunDir.y+p.nz*palette.sunDir.z)*side);
        double sky=palette.ambient+palette.skyLight*(.5+.5*ny);
        sky*=1-.22*palette.twilight();
        double bounce=(1-ny)*.048,lit=Math.max(0,p.has(Poly.LIT) ? (palette.night?.54:.52)-sky : 0);
        int base=p.color;
        double r=base>>16&255,g=base>>8&255,b=base&255;
        if(!emissive) {
            r*=sky*.93+bounce+lit+sun*palette.diffuse*palette.sun.getRed()/255.;
            g*=sky+bounce*.82+lit*.98+sun*palette.diffuse*palette.sun.getGreen()/255.;
            b*=sky*1.09+bounce*.65+lit*.89+sun*palette.diffuse*palette.sun.getBlue()/255.;
            if(p.has(Poly.GLASS)) {
                double mix=p.has(Poly.WINDOWS) ? .32 : .22;
                r+=mix*(palette.reflectLow.getRed()-r);
                g+=mix*(palette.reflectLow.getGreen()-g);
                b+=mix*(palette.reflectLow.getBlue()-b);
            }
        }
        double fog=1-Math.exp(-Math.max(0,dist-45)*palette.fogDensity*(p.has(Poly.FAR)?.6:1));
        return Surface.pack((int)(film(r)*(1-fog)+palette.haze.getRed()*fog),
                (int)(film(g)*(1-fog)+palette.haze.getGreen()*fog),(int)(film(b)*(1-fog)+palette.haze.getBlue()*fog));
    }
    private static final int[] RESPONSE=new int[1024];
    static {
        for(int i=0;i<RESPONSE.length;i++) {
            double x=Math.pow(i/255.,2.2)*.82;
            double fitted=x*(2.51*x+.03)/(x*(2.43*x+.59)+.14);
            RESPONSE[i]=Surface.clamp((int)Math.round(255*Math.pow(Math.min(1,fitted),1/2.2)));
        }
    }
    private static int film(double value) { return RESPONSE[Math.max(0,Math.min(1023,(int)value))]; }
    private double reflection(Poly p,int i,double side) {
        double x=camera.x-p.x[i],y=camera.y-p.y[i],z=camera.z-p.z[i];
        double inv=1/Math.max(.001,Math.sqrt(x*x+y*y+z*z));
        x*=inv; y*=inv; z*=inv;
        double nx=side*p.nx,ny=side*p.ny,nz=side*p.nz;
        double ndv=Math.max(0,nx*x+ny*y+nz*z);
        double f=1-Math.min(1,ndv); double fresnel=.05+.95*f*f*f*f*f;
        double hy=palette.sunDir.y+y,hx=palette.sunDir.x+x,hz=palette.sunDir.z+z;
        double nh=Math.max(0,(nx*hx+ny*hy+nz*hz)/Math.max(.001,Math.sqrt(hx*hx+hy*hy+hz*hz)));
        double spec=nh*nh; spec*=spec; spec*=spec; spec*=spec; spec*=spec;
        double sky=Math.max(-1,Math.min(1,2*ndv*ny-y));
        double contrast=(palette.reflectTop.getGreen()-palette.reflectLow.getGreen())/100.;
        return (palette.night ? .48 : 1)*(fresnel*(24+18*sky)+14*sky*contrast+100*spec);
    }

    private record TextKey(String text,int size,int fg,Integer bg) {}
    private static BufferedImage textImage(TextKey k) {
        Font font=new Font(Font.SANS_SERIF,Font.BOLD,k.size);
        java.awt.font.FontRenderContext context=new java.awt.font.FontRenderContext(null,true,false);
        int pad=Math.max(1,k.size/3),w=(int)Math.ceil(font.getStringBounds(k.text,context).getWidth())+pad*2+2;
        BufferedImage img=new BufferedImage(w,k.size+pad*2+3,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            if(k.bg!=null) { g.setColor(new Color(k.bg,true));g.fillRoundRect(0,0,w,img.getHeight(),pad,pad); }
            g.setFont(font); g.setColor(new Color(k.fg,true));
            FontMetrics fm=g.getFontMetrics();
            g.drawString(k.text,pad,(img.getHeight()-fm.getHeight())/2+fm.getAscent());
        } finally { g.dispose(); }
        return img;
    }
    private record Sprite(int x,int y,int width,int height,float depth,int rgb,double strength,BufferedImage text) {
        void draw(FrameTarget t,RasterTriangle.Layers layers,int first,int end) {
            int[] image=text==null ? null : ((DataBufferInt)text.getRaster().getDataBuffer()).getData();
            double inv=2./width;
            for(int row=Math.max(first,y);row<Math.min(end,y+height);row++) {
                double dy=(row+.5-y)*inv-1;
                for(int col=Math.max(0,x);col<Math.min(t.width(),x+width);col++) {
                    int i=row*t.width()+col;
                    if(depth<t.depth[i]) continue;
                    int color=rgb,alpha;
                    if(image!=null) {
                        color=image[(row-y)*width+col-x]; alpha=color>>>24;
                    } else {
                        double dx=(col+.5-x)*inv-1, d=dx*dx+dy*dy;
                        if(d>=1) continue;
                        double k=1-d;
                        alpha=Math.min(255,(int)(strength*255*k*k/(1+16*d)));
                    }
                    if(alpha>0) layers.put(i,depth,color,alpha);
                }
            }
        }
    }
    public void glow(double x,double y,double z,double radius,Color color,double intensity) {
        camera.toCamera(x,y,z,tmp);
        if(tmp[2]<Camera.NEAR+.1 || tmp[2]>3000) return;
        int rr=(int)Math.ceil(Math.min(200,Math.max(1.4,camera.focal*radius/tmp[2])));
        int cx=(int)camera.screenX(tmp[0],tmp[2]), cy=(int)camera.screenY(tmp[1],tmp[2]);
        if(cx+rr<0 || cy+rr<0 || cx-rr>=camera.width || cy-rr>=camera.height) return;
        sprites.add(new Sprite(cx-rr,cy-rr,2*rr,2*rr,(float)(1/Math.max(.25,tmp[2]-.12)),color.getRGB(),intensity,null));
    }
    public void label(double x,double y,double z,String text,double metres,Color fg,Color bg,double maxDist) {
        camera.toCamera(x,y,z,tmp);
        if(tmp[2]<1 || distanceTo(x,y,z)>maxDist) return;
        double size=camera.focal*metres/tmp[2];
        if(size<5) return;
        int px=(int)Math.max(6,Math.min(size,28*camera.width/1280.));
        BufferedImage img=labels.computeIfAbsent(new TextKey(text,px,fg.getRGB(),bg==null ? null : bg.getRGB()),Renderer3D::textImage);
        int left=(int)camera.screenX(tmp[0],tmp[2])-img.getWidth()/2, top=(int)camera.screenY(tmp[1],tmp[2])-img.getHeight()/2;
        if(left+img.getWidth()<=0 || top+img.getHeight()<=0 || left>=camera.width || top>=camera.height) return;
        sprites.add(new Sprite(left,top,img.getWidth(),img.getHeight(),(float)(1/(tmp[2]-.08)),0,1,img));
    }

    private void parallel(int count,IntConsumer action) {
        if(count==1) { action.accept(0); return; }
        List<Callable<Void>> jobs=new ArrayList<>(count);
        for(int i=0;i<count;i++) {
            final int band=i;
            jobs.add(()->{action.accept(band); return null;});
        }
        try {
            for(Future<Void> f:POOL.invokeAll(jobs)) f.get();
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt(); throw new IllegalStateException("Frame interrupted",e);
        } catch(ExecutionException e) { throw new IllegalStateException("Raster worker failed",e.getCause()); }
    }
    private void render(FrameTarget t,Consumer<Graphics2D> bg,Consumer<Graphics2D> overlay) {
        t.clear();
        if(bg!=null) paint(t,bg);
        if(layers.length!=t.count()) {
            layers=new RasterTriangle.Layers[t.count()];
            bins=new Band[t.count()];
            for(int i=0;i<layers.length;i++) {
                layers[i]=new RasterTriangle.Layers();
                bins[i]=new Band();
            }
        }
        for(Band bucket:bins) bucket.clear();
        int height=t.height(),count=t.count();
        for(int i=0;i<used;i++) {
            RasterTriangle tri=triangles.get(i);
            int first=((tri.minY+1)*count-1)/height;
            int last=(tri.maxY*count-1)/height;
            for(int k=first;k<=last;k++) {
                Band bucket=bins[k];
                if(tri.alpha==255) bucket.solid.add(tri);
                else bucket.glass.add(tri);
            }
        }
        parallel(t.count(),band->{
            int first=t.offset(band),end=first+t.band(band).getHeight();
            RasterTriangle.Layers glass=layers[band];
            glass.begin(first*t.width(),(end-first)*t.width());
            Band bucket=bins[band];
            for(RasterTriangle tri:bucket.solid) tri.draw(t,glass,first,end);
            for(RasterTriangle tri:bucket.glass) tri.draw(t,glass,first,end);
            for(Sprite sprite:sprites) sprite.draw(t,glass,first,end);
            glass.resolve(t.pixels);
        });
        if(highQuality) {
            boolean bloom=palette.time!=metro.sim.TimeOfDay.DAY;
            if(bloom) t.highlights();
            parallel(t.count(),i->t.finishRows(t.offset(i),t.offset(i)+t.band(i).getHeight(),bloom));
            t.commitPost();
        }
        if(overlay!=null) paint(t,overlay);
    }
    private static void paint(FrameTarget t,Consumer<Graphics2D> layer) {
        Graphics2D g=t.image.createGraphics();
        try { layer.accept(g); } finally { g.dispose(); }
    }
    public void flush(Graphics2D g) {
        overlayTarget.ensure(camera.width,camera.height,1);
        render(overlayTarget,null,null);
        g.drawImage(overlayTarget.image,0,0,null);
    }
    public void flush(FrameTarget t,Consumer<Graphics2D> bg,Consumer<Graphics2D> overlay) { render(t,bg,overlay); }
}
