package pacman3d;

import com.jogamp.opengl.*;
import com.jogamp.opengl.util.gl2.GLUT;

public class PacManEntity {

    private static final float START_X = 14.5f;
    private static final float START_Z = 23.5f;

    private float posX = START_X, posZ = START_Z;
    private float velX = 0f, velZ = 0f;
    private int   dirX = 0, dirZ = 0;
    private float facingAngle = 0f;
    private float lastT = -1f;
    private int   lastAte = 0;

    private static final float SPEED  = 4.5f;
    private static final float MARGIN = 0.38f;

    public void setDirection(int dx, int dz) {
        dirX=dx; dirZ=dz;
        velX=dx*SPEED; velZ=dz*SPEED;
        if      (dx>0) facingAngle=  0f;
        else if (dx<0) facingAngle=180f;
        else if (dz>0) facingAngle=270f;
        else if (dz<0) facingAngle= 90f;
    }

    public float[] getPosition()  { return new float[]{posX,0.55f,posZ}; }
    public int[]   getDirection() { return new int[]{dirX,dirZ}; }
    public int consumeLastAte()   { int v=lastAte; lastAte=0; return v; }

    public void reset() {
        posX=START_X; posZ=START_Z;
        velX=0f; velZ=0f;
        dirX=0; dirZ=0;
        facingAngle=0f; lastAte=0;
    }

    private boolean canMoveTo(float nx, float nz, Maze maze) {
        return !maze.isWall(flr(nx-MARGIN),flr(nz-MARGIN))
            && !maze.isWall(flr(nx+MARGIN),flr(nz-MARGIN))
            && !maze.isWall(flr(nx-MARGIN),flr(nz+MARGIN))
            && !maze.isWall(flr(nx+MARGIN),flr(nz+MARGIN));
    }
    private static int flr(float v){return (int)Math.floor(v);}

    private void update(float t, Maze maze) {
        if (lastT<0f){lastT=t; return;}
        float dt=Math.min(t-lastT,0.05f); lastT=t;
        if (velX!=0f||velZ!=0f) {
            float nx=posX+velX*dt, nz=posZ+velZ*dt;
            if (nx<-0.6f) nx=27.6f;
            if (nx>28.6f) nx=0.4f;
            if (canMoveTo(nx,nz,maze))      {posX=nx;posZ=nz;}
            else if (canMoveTo(nx,posZ,maze)){posX=nx;}
            else if (canMoveTo(posX,nz,maze)){posZ=nz;}
        }
        int ate=maze.tryEat(posX,posZ);
        if (ate>0) lastAte=ate;
    }

    public void render(GL2 gl, GLUT glut, float t, Maze maze) {
        update(t,maze);
        float mouthDeg=18f+17f*(float)Math.abs(Math.sin(t*9f));
        float ep=0.22f+0.08f*(float)Math.sin(t*6f);
        setMaterial(gl,
            new float[]{0.50f,0.40f,0.00f,1f}, new float[]{1.00f,0.90f,0.05f,1f},
            new float[]{1.00f,1.00f,0.60f,1f}, new float[]{ep,ep*0.8f,0f,1f}, 128f);
        gl.glPushMatrix();
        gl.glTranslatef(posX,0.55f,posZ);
        gl.glRotatef(facingAngle,0,1,0);
        gl.glColor3f(1f,0.90f,0.02f);
        drawPacManSphere(gl,0.42f,mouthDeg);
        setMaterial(gl,new float[]{0,0,0,1},new float[]{0,0,0,1},
            new float[]{.3f,.3f,.3f,1},new float[]{.05f,.05f,.05f,1},32f);
        gl.glColor3f(0,0,0);
        gl.glPushMatrix(); gl.glTranslatef(0.12f,0.26f,0.42f*0.72f);
        glut.glutSolidSphere(0.07f,10,10);
        gl.glPopMatrix();
        gl.glPopMatrix(); resetEmission(gl);
    }

    private void drawPacManSphere(GL2 gl, float r, float mouthDeg) {
        final int STACKS=20,SLICES=32;
        double mR=Math.toRadians(mouthDeg),tA=mR,tB=2*Math.PI-mR;
        for (int i=0;i<STACKS;i++) {
            double phi1=Math.PI*(-0.5+(double)i/STACKS);
            double phi2=Math.PI*(-0.5+(double)(i+1)/STACKS);
            double cP1=Math.cos(phi1),sP1=Math.sin(phi1);
            double cP2=Math.cos(phi2),sP2=Math.sin(phi2);
            gl.glBegin(GL2.GL_QUAD_STRIP);
            for (int j=0;j<=SLICES;j++) {
                double th=tA+(tB-tA)*j/SLICES,cT=Math.cos(th),sT=Math.sin(th);
                gl.glNormal3d(cP1*cT,sP1,cP1*sT); gl.glVertex3d(r*cP1*cT,r*sP1,r*cP1*sT);
                gl.glNormal3d(cP2*cT,sP2,cP2*sT); gl.glVertex3d(r*cP2*cT,r*sP2,r*cP2*sT);
            }
            gl.glEnd();
        }
        gl.glBegin(GL2.GL_TRIANGLE_FAN);
        gl.glNormal3d(-Math.sin(mR),0,Math.cos(mR)); gl.glVertex3d(0,0,0);
        for (int i=0;i<=STACKS;i++){double phi=Math.PI*((double)i/STACKS)-Math.PI/2.0;
            gl.glVertex3d(r*Math.cos(phi)*Math.cos(mR),r*Math.sin(phi),r*Math.cos(phi)*Math.sin(mR));}
        gl.glEnd();
        gl.glBegin(GL2.GL_TRIANGLE_FAN);
        gl.glNormal3d(Math.sin(mR),0,Math.cos(mR)); gl.glVertex3d(0,0,0);
        for (int i=STACKS;i>=0;i--){double phi=Math.PI*((double)i/STACKS)-Math.PI/2.0;
            gl.glVertex3d(r*Math.cos(phi)*Math.cos(tB),r*Math.sin(phi),r*Math.cos(phi)*Math.sin(tB));}
        gl.glEnd();
    }

    private void setMaterial(GL2 gl,float[]a,float[]d,float[]s,float[]e,float sh){
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_AMBIENT,a,0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE,d,0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_SPECULAR,s,0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,e,0);
        gl.glMaterialf(GL2.GL_FRONT_AND_BACK,GL2.GL_SHININESS,sh);
    }
    private void resetEmission(GL2 gl){
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{0,0,0,1},0);
    }
}
