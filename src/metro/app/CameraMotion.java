package metro.app;

import metro.math.Vec3;
import metro.render.Camera;
import metro.sim.Route;
import metro.sim.Station;
import metro.sim.TrackGeometry;

/** Critically damped camera pose with a portal path for switches through the station envelope. */
final class CameraMotion {
    private final double[] pose=new double[7],speed=new double[7],goal=new double[7],previousGoal=new double[7];
    private final Vec3[] waypoints=new Vec3[3];
    private int next,count;
    private boolean ready;
    private CameraRig.Mode previousMode;
    private static double angle(double a) { return Math.atan2(Math.sin(a),Math.cos(a)); }

    private record RailPoint(double s,double lat,double up) {}
    private static RailPoint local(TrackGeometry tr,double from,double x,double y,double z) {
        double s=from,lat=0;
        for(int i=0;i<4;i++) {
            Vec3 centre=tr.point(s,0,0); double h=tr.heading(s),dx=x-centre.x,dz=z-centre.z;
            lat=dx*Math.cos(h)-dz*Math.sin(h);
            double step=dx*Math.sin(h)+dz*Math.cos(h);
            if(Math.abs(step)<.001) break;
            s+=step;
        }
        return new RailPoint(s,lat,y-tr.deckHeight(s));
    }
    private static boolean inside(RailPoint p,Station station) {
        if(p.s<station.platformStart()-16 || p.s>station.platformEnd()+16 || Math.abs(p.lat)>13.4 || p.up<0) return false;
        double along=(p.s-station.platformStart()+16)/(station.platformEnd()-station.platformStart()+32);
        double rise=10.5+3.4*Math.sin(Math.PI*along);
        return p.up<2.5+rise*Math.sqrt(Math.max(0,1-p.lat*p.lat/(13.4*13.4)));
    }
    private void plan(Route route,double front) {
        count=next=0;
        TrackGeometry tr=route.track();
        RailPoint a=local(tr,front,pose[0],pose[1],pose[2]),b=local(tr,front,goal[0],goal[1],goal[2]);
        for(Station st:route.stations()) {
            boolean leaving=inside(a,st),entering=inside(b,st);
            if(leaving==entering) continue;
            RailPoint outside=leaving?b:a;
            double middle=(st.platformStart()+st.platformEnd())*.5;
            double sign=outside.s>=middle ? 1 : -1;
            double end=sign>0 ? st.platformEnd()+16 : st.platformStart()-16;
            Vec3 throat=tr.point(end-sign*2,0,5.35);
            Vec3 clear=tr.point(end+sign*9,0,5.35);
            Vec3 flank=tr.point(end+sign*11,Math.copySign(17,outside.lat),Math.max(5.35,Math.min(23,outside.up)));
            waypoints[count++]=leaving ? throat : flank;
            waypoints[count++]=clear;
            waypoints[count++]=leaving ? flank : throat;
            break;
        }
    }
    void seed(Camera c) {
        pose[0]=c.x; pose[1]=c.y; pose[2]=c.z; pose[3]=c.yaw; pose[4]=c.pitch; pose[5]=c.hfovDeg; pose[6]=c.roll;
        System.arraycopy(pose,0,previousGoal,0,7);
        java.util.Arrays.fill(speed,0); ready=true; previousMode=null;
    }
    void follow(Camera c,Route route,double front,CameraRig.Mode mode,double dt,boolean cut) {
        goal[0]=c.x; goal[1]=c.y; goal[2]=c.z; goal[3]=c.yaw; goal[4]=c.pitch; goal[5]=c.hfovDeg; goal[6]=c.roll;
        if(!ready) { seed(c); previousMode=mode; return; }
        boolean switching=previousMode!=mode || cut;
        if(switching) { plan(route,front); previousMode=mode; }
        dt=Math.min(2,Math.max(0,dt));
        boolean transit=next<count;
        if(transit) {
            Vec3 p=waypoints[next];
            goal[0]=p.x; goal[1]=p.y; goal[2]=p.z;
            if(Math.hypot(p.x-pose[0],p.z-pose[2])<.75 && Math.abs(p.y-pose[1])<.65) next++;
        }
        double omega=transit?9:11;
        double decay=Math.exp(-omega*dt);
        for(int i=0;i<7;i++) {
            if(i==3) goal[i]=pose[i]+angle(goal[i]-pose[i]);
            // Feed forward small translations of the tracked vehicle; cab eye stays fixed in its socket.
            if(!switching && !transit && i<3) {
                double delta=goal[i]-previousGoal[i];
                if(Math.abs(delta)<Math.max(.001,dt*48)) pose[i]+=delta;
            }
            previousGoal[i]=goal[i];
            double error=pose[i]-goal[i],v=speed[i],temp=(v+omega*error)*dt;
            pose[i]=goal[i]+(error+temp)*decay;
            speed[i]=(v-omega*temp)*decay;
        }
        c.set(pose[0],pose[1],pose[2],pose[3],pose[4]); c.hfovDeg=pose[5]; c.roll=pose[6];
    }
    static boolean inBody(Camera c,Route r,double front) {
        RailPoint p=local(r.track(),front,c.x,c.y,c.z);
        return p.s<front+.55 && p.s>front-metro.sim.Vehicle.TRAIN_LENGTH-.55 &&
                Math.abs(p.lat-Route.PLAYER_TRACK)<1.65 && p.up>.82 && p.up<4.12;
    }
}
