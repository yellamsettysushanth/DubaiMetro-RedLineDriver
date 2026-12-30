package metro.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** A contiguous premultiplied colour target and reciprocal camera-depth buffer. */
public final class FrameTarget {
    BufferedImage image;
    int[] pixels;
    float[] depth;
    private BufferedImage[] bands=new BufferedImage[0];
    private int[] scratch;
    private int[] bloom, blur;
    private int bloomWidth, bloomHeight;

    public void ensure(int w,int h,int count) {
        if(w<=0 || h<=0 || count<=0) throw new IllegalArgumentException("Invalid render target size");
        count=Math.min(h,count);
        if(image!=null && width()==w && height()==h && count==bands.length) return;
        image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB_PRE);
        pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        depth=new float[w*h];
        scratch=new int[w*h];
        bloomWidth=(w+7)/8;
        bloomHeight=(h+7)/8;
        bloom=new int[bloomWidth*bloomHeight];
        blur=bloom.clone();
        bands=new BufferedImage[count];
        for(int i=0;i<count;i++) {
            int y=h*i/count;
            bands[i]=image.getSubimage(0,y,w,h*(i+1)/count-y);
        }
    }
    public int width() { return image==null ? 0 : image.getWidth(); }
    public int height() { return image==null ? 0 : image.getHeight(); }
    public int count() { return bands.length; }
    public BufferedImage band(int i) { return bands[i]; }
    public int offset(int i) { return height()*i/count(); }

    void clear() { Arrays.fill(depth,0f); Arrays.fill(pixels,0); }

    /** Build a one-eighth-resolution highlight pyramid; blur before compositing. */
    void highlights() {
        int w=width(),h=height();
        for(int by=0;by<bloomHeight;by++) for(int bx=0;bx<bloomWidth;bx++) {
            int r=0,g=0,b=0;
            for(int y=by*8;y<Math.min(by*8+8,h);y+=2) for(int x=bx*8;x<Math.min(bx*8+8,w);x+=2) {
                int c=pixels[y*w+x], cr=(c>>>16)&255,cg=(c>>>8)&255,cb=c&255;
                int peak=Math.max(cr,Math.max(cg,cb));
                if(peak>190 && (c>>>24)==255) {
                    int weight=peak-190;
                    r+=cr*weight; g+=cg*weight; b+=cb*weight;
                }
            }
            bloom[by*bloomWidth+bx]=Surface.pack(r>>13,g>>13,b>>13);
        }
        for(int y=0;y<bloomHeight;y++) for(int x=0;x<bloomWidth;x++) {
            int r=0,g=0,b=0;
            for(int j=-1;j<=1;j++) for(int i=-1;i<=1;i++) {
                int c=bloom[Math.max(0,Math.min(bloomHeight-1,y+j))*bloomWidth+Math.max(0,Math.min(bloomWidth-1,x+i))];
                int weight=(i==0 ? 2 : 1)*(j==0 ? 2 : 1);
                r+=((c>>16)&255)*weight; g+=((c>>8)&255)*weight; b+=(c&255)*weight;
            }
            blur[y*bloomWidth+x]=Surface.pack(r>>4,g>>4,b>>4);
        }
    }

    private static int luma(int c) { return ((c>>16)&255)+2*((c>>8)&255)+(c&255); }

    /** Luma-directed edge smoothing, restricted to opaque geometry. HUD is drawn later. */
    void finishRows(int first,int end,boolean glow) {
        int w=width(),h=height();
        for(int y=first;y<end;y++) {
            int i=y*w;
            for(int x=0;x<w;x++,i++) {
                int c=pixels[i];
                if((c>>>24)==255) {
                    if(x>0 && y>0 && x+1<w && y+1<h) {
                        int left=pixels[i-1],right=pixels[i+1],up=pixels[i-w],down=pixels[i+w];
                        int dx=luma(left)-luma(right),dy=luma(up)-luma(down);
                        if(Math.abs(dx)+Math.abs(dy)>190 && Math.min(Math.abs(dx),Math.abs(dy))>26) {
                            int a=Math.abs(dx)>Math.abs(dy) ? up : left, b=Math.abs(dx)>Math.abs(dy) ? down : right;
                            if((a&b)>>>24==255) c=0xff000000|(((c&0xfcfcfc)>>>1)+((a&0xfcfcfc)>>>2)+((b&0xfcfcfc)>>>2));
                        }
                    }
                    if(glow) {
                        int light=blur[(y>>3)*bloomWidth+(x>>3)];
                        c=0xff000000|Surface.pack(((c>>16)&255)+(light>>16),((c>>8)&255)+((light>>8)&255),(c&255)+(light&255));
                    }
                }
                scratch[i]=c;
            }
        }
    }
    void commitPost() { System.arraycopy(scratch,0,pixels,0,pixels.length); }
    public void drawTo(Graphics2D g,int w,int h) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image,0,0,w,h,null);
    }
    public BufferedImage snapshot() {
        if(image==null) return null;
        BufferedImage copy=new BufferedImage(width(),height(),BufferedImage.TYPE_INT_ARGB_PRE);
        copy.setData(image.getRaster());
        return copy;
    }
}
