package metro.render;

import metro.app.CameraRig;
import metro.math.Vec3;
import metro.sim.*;
import java.util.Arrays;
import java.util.Collections;

/** Headless checks for regressions that a simulation-only run cannot see. */
public final class RasterChecks {
    private static final Palette DAY=Palette.of(TimeOfDay.DAY);
    private static final Renderer3D R=new Renderer3D();
    private static final FrameTarget TARGET=new FrameTarget();

    private static void check(boolean ok,String label) {
        if(!ok) throw new AssertionError(label);
        System.out.println("PASS  "+label);
    }
    private static void panel(MeshBuilder b,double left,double right,int rgb) {
        b.quad(new Vec3(-2,-1,left),new Vec3(2,-1,right),new Vec3(2,1,right),
                new Vec3(-2,1,left),rgb,Poly.EMISSIVE,null);
    }
    private static int[] draw(MeshBuilder b,int bands) {
        R.begin(160,93,DAY);
        R.submitAll(b.polys());
        TARGET.ensure(160,93,bands);
        R.flush(TARGET,null,null);
        return TARGET.pixels.clone();
    }
    public static void main(String[] args) {
        MeshBuilder mesh=new MeshBuilder();
        panel(mesh,2,5,0xff0000);
        panel(mesh,5,2,0x0000ff);
        int[] a=draw(mesh,1);
        int red=a[46*160+45],blue=a[46*160+115];
        check((red>>16&255)>(red&255) && (blue&255)>(blue>>16&255),"intersecting solids change order across the frame");
        Collections.reverse(mesh.polys());
        check(Arrays.equals(a,draw(mesh,7)),"opaque depth is independent of order and band count");
        mesh.polys().clear();
        mesh.alpha(.42);
        panel(mesh,2,5,0xff0000); panel(mesh,5,2,0x0000ff);
        int[] translucent=draw(mesh,3);
        Collections.reverse(mesh.polys());
        check(Arrays.equals(translucent,draw(mesh,8)),"intersecting glass is sorted per pixel");
        mesh.polys().clear();mesh.reset();
        panel(mesh,-1,1.48,0x00ff00);
        int[] clipped=draw(mesh,5);
        int seen=0;
        for(int i=0;i<clipped.length;i++) {
            if(clipped[i]!=0) seen++;
            float q=TARGET.depth[i];
            if(!Float.isFinite(q) || q<0 || q>1/Camera.NEAR+.0001) throw new AssertionError("invalid depth");
        }
        check(seen>0 && seen<clipped.length,"near-plane crossing stays bounded");
        mesh.polys().clear();
        panel(mesh,-2,-1,0xffffff);
        check(Arrays.stream(draw(mesh,1)).allMatch(v->v==0),"geometry behind the eye is rejected");
        check(!R.visible(0,90,2,1,400),"vertical frustum culling");
        Route route=RouteFactory.redLine();
        DriveSession session=new DriveSession(route,2,5,Difficulty.DRIVER,TimeOfDay.DAY,3);
        Camera c=new Camera();
        CameraRig rig=new CameraRig();
        double time=0;
        for(CameraRig.Mode m:CameraRig.Mode.values()) {
            rig.setMode(m);
            for(int i=0;i<360;i++) {
                double x=c.x,y=c.y,z=c.z;
                rig.apply(c,route,session.train(),time,1./60);
                double delta=Math.sqrt((c.x-x)*(c.x-x)+(c.y-y)*(c.y-y)+(c.z-z)*(c.z-z));
                if(!Double.isFinite(delta+c.yaw+c.pitch+c.roll+c.hfovDeg) || c.hfovDeg<19 || c.hfovDeg>100 ||
                        (time>0 && delta>32)) throw new AssertionError("unstable camera "+m+" "+delta);
                time+=1./60;
            }
        }
        check(session.elapsed()==0 && session.train().front()==route.station(2).stopPosition(),"six camera transitions leave simulation state intact");
    }
}
