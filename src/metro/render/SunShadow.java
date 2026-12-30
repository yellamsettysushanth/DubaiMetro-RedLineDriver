package metro.render;

import metro.math.Vec3;

/** A light-space height atlas for static roofs, viaducts and tower silhouettes. Units are metres. */
public final class SunShadow {
    private static final double CELL=2.5;
    private final double sunX,sunZ,minX,minZ;
    private final int w,h;
    private final short[] height;
    private double originU,originV,eyeY,ux,uy,uc,vx,vy,vc,hx,hy,hc;

    public SunShadow(Vec3 sun,double x0,double z0,double x1,double z1) {
        sunX=sun.x/sun.y; sunZ=sun.z/sun.y; minX=x0; minZ=z0;
        w=(int)Math.ceil((x1-x0)/CELL)+2; h=(int)Math.ceil((z1-z0)/CELL)+2;
        height=new short[w*h];
    }
    public void cast(Poly p) {
        if(p.alpha<.85 || p.cyw<.9) return;
        for(int i=2;i<p.n;i++) triangle(p,0,i-1,i);
    }
    private void triangle(Poly p,int a,int b,int c) {
        double ax=(p.x[a]-sunX*p.y[a]-minX)/CELL, az=(p.z[a]-sunZ*p.y[a]-minZ)/CELL;
        double bx=(p.x[b]-sunX*p.y[b]-minX)/CELL, bz=(p.z[b]-sunZ*p.y[b]-minZ)/CELL;
        double cx=(p.x[c]-sunX*p.y[c]-minX)/CELL, cz=(p.z[c]-sunZ*p.y[c]-minZ)/CELL;
        double det=(bx-ax)*(cz-az)-(bz-az)*(cx-ax);
        if(Math.abs(det)<.1) return;
        int x0=Math.max(0,(int)Math.ceil(Math.min(ax,Math.min(bx,cx)))),
                x1=Math.min(w-1,(int)Math.floor(Math.max(ax,Math.max(bx,cx))));
        int z0=Math.max(0,(int)Math.ceil(Math.min(az,Math.min(bz,cz)))),
                z1=Math.min(h-1,(int)Math.floor(Math.max(az,Math.max(bz,cz))));
        for(int z=z0;z<=z1;z++) for(int x=x0;x<=x1;x++) {
            double u=((x-ax)*(cz-az)-(z-az)*(cx-ax))/det;
            double v=((bx-ax)*(z-az)-(bz-az)*(x-ax))/det;
            if(u<0 || v<0 || u+v>1) continue;
            int y=(int)Math.round(16*(p.y[a]+u*(p.y[b]-p.y[a])+v*(p.y[c]-p.y[a])));
            int i=z*w+x;
            if(y>height[i]) height[i]=(short)Math.min(32767,y);
        }
    }
    void camera(Camera c) {
        double sy=Math.sin(c.yaw),cy=Math.cos(c.yaw),sp=Math.sin(c.pitch),cp=Math.cos(c.pitch);
        double sr=Math.sin(c.roll),cr=Math.cos(c.roll);
        Vec3 right=new Vec3(cy*cr-sy*sp*sr,cp*sr,-sy*cr-cy*sp*sr).scale(1/c.focal);
        Vec3 down=new Vec3(cy*sr+sy*sp*cr,-cp*cr,-sy*sr+cy*sp*cr).scale(1/c.focal);
        Vec3 start=new Vec3(sy*cp,sp,cy*cp).sub(right.scale(c.cx-.5)).sub(down.scale(c.cy-.5));
        originU=(c.x-c.y*sunX-minX)/CELL; originV=(c.z-c.y*sunZ-minZ)/CELL; eyeY=c.y;
        ux=(right.x-right.y*sunX)/CELL; uy=(down.x-down.y*sunX)/CELL; uc=(start.x-start.y*sunX)/CELL;
        vx=(right.z-right.y*sunZ)/CELL; vy=(down.z-down.y*sunZ)/CELL; vc=(start.z-start.y*sunZ)/CELL;
        hx=right.y; hy=down.y; hc=start.y;
    }
    double visibility(double x,double y,double z) {
        double u=originU+(uc+x*ux+y*uy)*z, v=originV+(vc+x*vx+y*vy)*z;
        return visibilityAt(u,v,eyeY+(hc+x*hx+y*hy)*z);
    }
    double world(double x,double y,double z) {
        return visibilityAt((x-y*sunX-minX)/CELL,(z-y*sunZ-minZ)/CELL,y);
    }
    private double visibilityAt(double u,double v,double receiverHeight) {
        if(u<0 || v<0 || u>=w-1 || v>=h-1) return 1;
        int col=(int)u,row=(int)v;
        double fx=u-col,fy=v-row;
        int threshold=(int)((receiverHeight+2.2)*16),i=row*w+col;
        double a=height[i]>threshold?0:1,b=height[i+1]>threshold?0:1;
        double c=height[i+w]>threshold?0:1,d=height[i+w+1]>threshold?0:1;
        return (a+(b-a)*fx)*(1-fy)+(c+(d-c)*fx)*fy;
    }
}
