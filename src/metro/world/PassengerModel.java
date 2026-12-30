package metro.world;

import metro.math.Vec3;
import metro.render.MeshBuilder;
import metro.render.Poly;

/** A small forward-kinematic skeleton in metres. Positive local z faces the destination. */
final class PassengerModel {
    private final MeshBuilder mesh;
    private final Vec3 origin;
    private final double sin,cos,height,bounce,breath;
    private final int clothes,skin,variant;
    private final boolean near;
    private PassengerModel(MeshBuilder mesh,Vec3 base,double heading,double height,double phase,double motion,
                           int clothes,int skin,int variant,boolean near) {
        this.mesh=mesh; origin=base; this.height=height; this.clothes=clothes; this.skin=skin;
        sin=Math.sin(heading); cos=Math.cos(heading); this.variant=variant; this.near=near;
        bounce=.013*(1-Math.cos(phase*2))*motion; breath=.003*Math.sin(phase*.58+variant);
    }
    static void draw(MeshBuilder mesh,Vec3 base,double yaw,double height,double phase,double motion,
                     int clothes,int skin,int variant,boolean near) {
        PassengerModel person=new PassengerModel(mesh,base,yaw,height,phase,motion,clothes,skin,variant,near);
        person.body(phase,motion);
    }
    private Vec3 joint(double x,double y,double z) {
        return new Vec3(origin.x+height*(cos*x+sin*z),origin.y+height*y,origin.z+height*(-sin*x+cos*z));
    }
    /** Elliptical horizontal sections retain shoulder width and a narrower front profile. */
    private void section(double y0,double y1,double width0,double depth0,double width1,double depth1,double z,int colour) {
        int n=near?8:5;
        double[][] cap=new double[n][];
        Vec3 centre=joint(0,(y0+y1)*.5,z);
        for(int i=0;i<n;i++) {
            double a=i*2*Math.PI/n,b=(i+1)*2*Math.PI/n;
            Vec3 p=joint(width0*Math.cos(a),y0,z+depth0*Math.sin(a)),q=joint(width0*Math.cos(b),y0,z+depth0*Math.sin(b));
            Vec3 r=joint(width1*Math.cos(b),y1,z+depth1*Math.sin(b)),s=joint(width1*Math.cos(a),y1,z+depth1*Math.sin(a));
            mesh.quad(p,q,r,s,colour,Poly.CULL,centre); cap[i]=new double[]{s.x,s.y,s.z};
        }
        mesh.poly(cap,colour,Poly.CULL,centre);
    }
    private void body(double phase,double motion) {
        boolean kandura=clothes==0xF4F4F0,abaya=clothes==0x1C1C1E,robe=kandura||abaya;
        int trouser=variant%3==0?0x42515A:0x303D4A;
        int hair=abaya ? clothes : kandura ? 0xEBE6D8 : variant%4==0 ? 0x534136 : 0x302924;
        double hips=.50+bounce,shoulder=.802+bounce+breath;
        mesh.contact(joint(0,.005,0),Math.atan2(sin,cos),height*.14,height*.19,.36);
        mesh.flags(Poly.LIT);
        section(robe?.09+bounce:hips-.035,hips+.06,robe?.141:.099,robe?.104:.081,.095,.073,0,robe?clothes:trouser);
        section(hips+.035,shoulder-.032,.094,.072,.142,.087,.005,clothes);
        section(shoulder-.032,shoulder+.009,.142,.087,.077,.063,.008,clothes);
        section(shoulder+.005,shoulder+.055,.043,.043,.042,.044,.008,skin);
        section(shoulder+.037,shoulder+.11,.042,.044,.066,.064,.015,skin);
        section(shoulder+.11,shoulder+.166,.066,.064,.060,.059,.014,skin);
        section(shoulder+.151,shoulder+.193,abaya||kandura?.073:.064,.066,.041,.047,.009,hair);
        if(kandura) section(shoulder+.155,shoulder+.17,.073,.067,.071,.067,.009,0x383432);
        if(near) {
            // Ear, eye and nose placement follows the same head transform as the hair and cap.
            for(int side:new int[]{-1,1}) {
                mesh.tube(joint(side*.059,shoulder+.093,.009),joint(side*.06,shoulder+.124,.009),
                        .012,.014,5,skin,0);
                mesh.tube(joint(side*.023,shoulder+.115,.072),joint(side*.03,shoulder+.115,.071),
                        .004,.004,4,0x493A33,0);
            }
            mesh.tube(joint(0,shoulder+.112,.07),joint(0,shoulder+.087,.082),.007,.012,4,skin,0);
            mesh.tube(joint(-.014,shoulder+.071,.07),joint(.014,shoulder+.071,.07),.003,.003,4,0x955E50,0);
            if(abaya || kandura || variant%4==1) {
                mesh.tube(joint(0,shoulder+.135,-.027),joint(0,shoulder+.01,-.056),
                        height*.052,height*.06,7,hair,0);
            }
        }
        if(near && !robe && variant%3==0) {
            Vec3 below=joint(0,shoulder-.085,.08);
            mesh.quad(joint(-.026,shoulder-.006,.064),joint(.026,shoulder-.006,.064),below,joint(-.018,shoulder-.037,.075),
                    0xE2E3DB,0,null);
            mesh.tube(below,joint(.002,shoulder-.19,.078),.012,.015,4,0x4E6073,0);
        }
        for(int side:new int[]{-1,1}) {
            double stride=side*Math.sin(phase)*motion;
            double kneeLift=Math.max(0,-side*Math.cos(phase))*motion;
            Vec3 hip=joint(side*.054,hips,0),knee=joint(side*.055,.277+bounce+.038*kneeLift,.067*stride+.031*kneeLift);
            Vec3 ankle=joint(side*.058,.055+.065*kneeLift,.128*stride);
            if(!robe) {
                mesh.tube(hip,knee,height*.047,height*.037,near?6:4,trouser,0);
                mesh.tube(knee,ankle,height*.037,height*.025,near?6:4,trouser,0);
            }
            mesh.tube(ankle,joint(side*.058,.030+.065*kneeLift,.128*stride+.055),height*.028,height*.029,5,0x333236,0);
            Vec3 arm=joint(side*.123,shoulder-.024,.002);
            Vec3 elbow=joint(side*.153,shoulder-.159,-stride*.05-.018);
            Vec3 hand=joint(side*(.14+.004*Math.sin(phase)),shoulder-.274,-stride*.099+.036);
            mesh.tube(arm,elbow,height*.039,height*.03,near?6:4,clothes,0);
            boolean sleeves=robe || variant%3==0;
            mesh.tube(elbow,hand,height*.03,height*.021,near?6:4,sleeves?clothes:skin,0);
            mesh.tube(hand,hand.add(new Vec3(0,-.067,0)),height*.022,height*.015,5,skin,0);
        }
        mesh.reset();
    }
}
