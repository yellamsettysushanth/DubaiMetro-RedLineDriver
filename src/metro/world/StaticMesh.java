package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;
import metro.render.Renderer3D;

import java.util.ArrayList;
import java.util.List;

/** A world object whose polygons never change (track, buildings, stations). */
public class StaticMesh extends WorldObject {
    protected final List<Poly> polys = new ArrayList<>();
    /** Polygons that must keep their order (surface first, details on top). */
    protected final List<List<Poly>> groups = new ArrayList<>();

    /** Builds the bounding sphere from the polygons' vertices. */
    protected void computeBounds(List<double[]> extraPoints) {
        double minX = 1e18, minY = 1e18, minZ = 1e18, maxX = -1e18, maxY = -1e18, maxZ = -1e18;
        for (double[] p : extraPoints) {
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
            minZ = Math.min(minZ, p[2]); maxZ = Math.max(maxZ, p[2]);
        }
        double x = (minX + maxX) / 2, y = (minY + maxY) / 2, z = (minZ + maxZ) / 2;
        double r = Math.sqrt((maxX - minX) * (maxX - minX) + (maxY - minY) * (maxY - minY) + (maxZ - minZ) * (maxZ - minZ)) / 2;
        setBounds(x, y, z, r + 1);
    }

    public MeshBuilder builder() { return new MeshBuilder(polys); }

    public int polyCount() {
        int n = polys.size();
        for (List<Poly> gr : groups) n += gr.size();
        return n;
    }

    /** Starts a new ordered group and returns a builder that adds to it. */
    public MeshBuilder groupBuilder() {
        List<Poly> gr = new ArrayList<>();
        groups.add(gr);
        return new MeshBuilder(gr);
    }

    private Poly[] faces;
    private Bounds root;

    /** Small spatial groups avoid transforming rail fixings or far roof plant outside the view. */
    private final class Bounds {
        final double x,y,z,radius,range;
        final int start,end;
        final Bounds left,right;
        Bounds(int start,int end) {
            this.start=start; this.end=end;
            double minX=Double.POSITIVE_INFINITY,minY=minX,minZ=minX,maxX=-minX,maxY=-minX,maxZ=-minX,far=0;
            for(int i=start;i<end;i++) {
                Poly p=faces[i]; far=Math.max(far,p.visibilityRange());
                for(int v=0;v<p.vertexCount();v++) {
                    double a=p.vx(v),b=p.vy(v),c=p.vz(v);
                    minX=Math.min(minX,a);minY=Math.min(minY,b);minZ=Math.min(minZ,c);
                    maxX=Math.max(maxX,a);maxY=Math.max(maxY,b);maxZ=Math.max(maxZ,c);
                }
            }
            x=(maxX+minX)*.5;y=(maxY+minY)*.5;z=(maxZ+minZ)*.5;range=far;
            double a=maxX-minX,b=maxY-minY,c=maxZ-minZ;
            radius=Math.sqrt(a*a+b*b+c*c)*.5+.02;
            if(end-start>67) {
                int axis=a>b && a>c ? 0 : b>c ? 1 : 2;
                java.util.Arrays.sort(faces,start,end,java.util.Comparator.comparingDouble(p->p.centre(axis)));
                int middle=(start+end)>>>1;
                left=new Bounds(start,middle);right=new Bounds(middle,end);
            } else { left=null;right=null; }
        }
        void draw(Renderer3D r) {
            if(!r.visible(x,y,z,radius,range)) return;
            if(left==null) { for(int i=start;i<end;i++) r.submit(faces[i]); }
            else { left.draw(r); right.draw(r); }
        }
    }
    public void finish() {
        List<Poly> all=new ArrayList<>(polys);
        groups.removeIf(List::isEmpty);
        for(List<Poly> group:groups) all.addAll(group);
        faces=all.toArray(new Poly[0]);
        if(faces.length>0) { root=new Bounds(0,faces.length); setBounds(root.x,root.y,root.z,root.radius); }
    }
    @Override protected void render(Renderer3D r,SceneState state) {
        if(root!=null) root.draw(r);
    }
}
