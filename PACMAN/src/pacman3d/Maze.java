package pacman3d;

import com.jogamp.opengl.*;
import com.jogamp.opengl.util.gl2.GLUT;
import java.nio.ByteBuffer;

/**
 * Maze – laberinto con textura neón y sistema de puntos.
 *
 *  CAMBIOS para mejor iluminación:
 *    • Difuso de paredes cambiado a gris claro {0.7, 0.7, 0.75}
 *      para que las luces de colores (PacMan, fantasmas, pastillas)
 *      se reflejen correctamente y tiñan las paredes.
 *    • getNearestActivePowerPellet() – devuelve la pastilla de poder
 *      más cercana no comida (para la luz GL_LIGHT6).
 */
public class Maze {

    private static final String[] LAYOUT = {
        "############################",
        "#............##............#",
        "#.####.#####.##.#####.####.#",
        "#o####.#####.##.#####.####o#",
        "#.####.#####.##.#####.####.#",
        "#..........................#",
        "#.####.##.########.##.####.#",
        "#.####.##.########.##.####.#",
        "#......##....##....##......#",
        "######.#####.##.#####.######",
        "     #.#####.##.#####.#     ",
        "     #.##          ##.#     ",
        "     #.## ###--### ##.#     ",
        "######.## #      # ##.######",
        "      .   #      #   .      ",
        "######.## #      # ##.######",
        "     #.## ######## ##.#     ",
        "     #.##          ##.#     ",
        "     #.## ######## ##.#     ",
        "######.## ######## ##.######",
        "#............##............#",
        "#.####.#####.##.#####.####.#",
        "#.####.#####.##.#####.####.#",
        "#o..##...............##..o.#",
        "###.##.##.########.##.##.###",
        "###.##.##.########.##.##.###",
        "#......##....##....##......#",
        "#.##########.##.##########.#",
        "#.##########.##.##########.#",
        "#..........................#",
        "############################",
    };

    private static final float WALL_H   = 1.0f;
    private static final int   TUNNEL_Z = 14;

    private int wallTexId = 0;
    private boolean[][] eaten;
    private int score = 0;

    // ── Init ──────────────────────────────────────────────────────────
    public void init(GL2 gl) {
        final int TS = 128;
        byte[] tex = generateCircuitTexture(TS);
        int[] ids = new int[1];
        gl.glGenTextures(1, ids, 0);
        wallTexId = ids[0];
        gl.glBindTexture(GL2.GL_TEXTURE_2D, wallTexId);
        gl.glTexParameteri(GL2.GL_TEXTURE_2D, GL2.GL_TEXTURE_WRAP_S, GL2.GL_REPEAT);
        gl.glTexParameteri(GL2.GL_TEXTURE_2D, GL2.GL_TEXTURE_WRAP_T, GL2.GL_REPEAT);
        gl.glTexParameteri(GL2.GL_TEXTURE_2D, GL2.GL_TEXTURE_MIN_FILTER, GL2.GL_LINEAR_MIPMAP_LINEAR);
        gl.glTexParameteri(GL2.GL_TEXTURE_2D, GL2.GL_TEXTURE_MAG_FILTER, GL2.GL_LINEAR);
        gl.glTexImage2D(GL2.GL_TEXTURE_2D, 0, GL2.GL_RGB, TS, TS, 0,
                        GL2.GL_RGB, GL2.GL_UNSIGNED_BYTE, ByteBuffer.wrap(tex));
        gl.glGenerateMipmap(GL2.GL_TEXTURE_2D);
        gl.glBindTexture(GL2.GL_TEXTURE_2D, 0);
        eaten = new boolean[LAYOUT.length][28];
    }

    public void reset() {
        if (eaten != null)
            for (int z=0; z<eaten.length; z++)
                for (int x=0; x<eaten[z].length; x++)
                    eaten[z][x] = false;
        score = 0;
    }

    // ── Textura procedural ────────────────────────────────────────────
    private byte[] generateCircuitTexture(int size) {
        byte[] data = new byte[size * size * 3];
        int step = size / 4, lw = 2, nodeR = 4;
        for (int y=0; y<size; y++) for (int x=0; x<size; x++) {
            int idx = (y*size+x)*3;
            int cx = x%step, cy = y%step;
            boolean onH = (cy<lw || cy>=step-lw);
            boolean onV = (cx<lw || cx>=step-lw);
            int nx=(x/step)*step+(step/2), ny=(y/step)*step+(step/2);
            double dn=Math.sqrt((x-nx)*(x-nx)+(y-ny)*(y-ny));
            boolean onNode=(dn<nodeR);
            float r,g,b;
            if (onNode) {
                float gl2=(float)(1.0-dn/nodeR);
                r=0.5f+0.5f*gl2; g=0.9f+0.1f*gl2; b=1.0f;
            } else if (onH&&onV) {
                r=0.20f; g=0.70f; b=1.00f;
            } else if (onH||onV) {
                float e=onH?Math.min(cy,step-1-cy)/(float)lw:Math.min(cx,step-1-cx)/(float)lw;
                float t=Math.max(0,1f-e);
                r=0f; g=0.35f*t; b=0.80f*t+0.10f;
            } else {
                float haloH=Math.max(0f,1f-Math.min(cy,step-1-cy)/8f);
                float haloV=Math.max(0f,1f-Math.min(cx,step-1-cx)/8f);
                float halo=Math.max(haloH,haloV)*0.12f;
                r=0.005f; g=0.015f+halo*0.3f; b=0.080f+halo;
            }
            data[idx]=toByte(r); data[idx+1]=toByte(g); data[idx+2]=toByte(b);
        }
        return data;
    }
    private byte toByte(float v){return (byte)(int)(Math.min(1f,Math.max(0,v))*255);}

    // ── Consultas públicas ────────────────────────────────────────────
    public boolean isWall(int x, int z) {
        if (z<0||z>=LAYOUT.length) return true;
        if (z==TUNNEL_Z&&(x<0||x>=28)) return false;
        String row=LAYOUT[z];
        if (x<0||x>=row.length()) return true;
        char c=row.charAt(x);
        return c=='#'||c=='-';
    }

    public int getScore() { return score; }
    public void addBonus(int pts) { score+=pts; }

    public int tryEat(float px, float pz) {
        int tx=(int)Math.floor(px), tz=(int)Math.floor(pz);
        if (tz<0||tz>=LAYOUT.length) return 0;
        String row=LAYOUT[tz];
        if (tx<0||tx>=row.length()) return 0;
        if (eaten[tz][tx]) return 0;
        char c=row.charAt(tx);
        if (c!='.'&&c!='o') return 0;
        float dotCX=tx+0.5f, dotCZ=tz+0.5f;
        if (Math.abs(px-dotCX)<0.65f&&Math.abs(pz-dotCZ)<0.65f) {
            eaten[tz][tx]=true;
            if (c=='.') {score+=10; return 1;} else {score+=50; return 2;}
        }
        return 0;
    }

    /**
     * Devuelve [x, z] de la superpastilla activa más cercana a (px,pz).
     * Retorna null si no hay ninguna activa.
     */
    public float[] getNearestActivePowerPellet(float px, float pz) {
        float bestDist = Float.MAX_VALUE;
        float[] best = null;
        for (int z=0; z<LAYOUT.length; z++) {
            String row=LAYOUT[z];
            for (int x=0; x<row.length(); x++) {
                if (row.charAt(x)=='o' && !eaten[z][x]) {
                    float cx=x+0.5f, cz=z+0.5f;
                    float d=(px-cx)*(px-cx)+(pz-cz)*(pz-cz);
                    if (d<bestDist) { bestDist=d; best=new float[]{cx,cz}; }
                }
            }
        }
        return best;
    }

    // ── Render paredes con textura ────────────────────────────────────
    public void render(GL2 gl, GLUT glut, float t) {
        gl.glEnable(GL2.GL_TEXTURE_2D);
        gl.glBindTexture(GL2.GL_TEXTURE_2D, wallTexId);
        gl.glTexEnvf(GL2.GL_TEXTURE_ENV, GL2.GL_TEXTURE_ENV_MODE, GL2.GL_MODULATE);
        for (int z=0; z<LAYOUT.length; z++) {
            String row=LAYOUT[z];
            for (int x=0; x<row.length(); x++) {
                char c=row.charAt(x);
                if (c=='#') renderWall(gl,x,z,t);
                else if (c=='-') renderGhostDoor(gl,x,z,t);
            }
        }
        gl.glDisable(GL2.GL_TEXTURE_2D);
    }

    private void renderWall(GL2 gl, int x, int z, float t) {
        float glow=0.75f+0.18f*(float)Math.sin(t*1.8f+x*0.31f+z*0.23f);
        // DIFUSO GRIS CLARO para reflejar correctamente luces de color
        float[] amb  = {0.04f, 0.04f, 0.18f, 1f};
        float[] diff = {0.72f, 0.72f, 0.80f, 1f};  // ← claro para recibir luces de color
        float[] spec = {0.70f, 0.85f, 1.00f, 1f};
        float[] emit = {0.00f, 0.00f, glow*0.12f, 1f};
        setMaterial(gl, amb, diff, spec, emit, 90f);
        gl.glColor3f(0.3f, 0.3f, 1.0f);             // hint de color azul
        gl.glPushMatrix();
        gl.glTranslatef(x+0.5f, WALL_H*0.5f, z+0.5f);
        drawTexturedBox(gl, 1f, WALL_H, 1f);
        gl.glPopMatrix();
        resetEmission(gl);
    }

    private void renderGhostDoor(GL2 gl, int x, int z, float t) {
        gl.glDisable(GL2.GL_TEXTURE_2D);
        float pulse=0.7f+0.3f*(float)Math.sin(t*4f);
        setMaterial(gl, new float[]{0,0,0,1},
            new float[]{pulse,0.4f*pulse,pulse,1f},
            new float[]{1,1,1,1},
            new float[]{0.2f*pulse,0f,0.2f*pulse,1f}, 64f);
        gl.glPushMatrix(); gl.glTranslatef(x+0.5f,0.12f,z+0.5f);
        drawTexturedBox(gl,1f,0.20f,1f);
        gl.glPopMatrix(); resetEmission(gl);
        gl.glEnable(GL2.GL_TEXTURE_2D);
        gl.glBindTexture(GL2.GL_TEXTURE_2D,wallTexId);
    }

    // ── Puntos / superpastillas ───────────────────────────────────────
    public void renderDots(GL2 gl, GLUT glut, float t) {
        for (int z=0; z<LAYOUT.length; z++) {
            String row=LAYOUT[z];
            for (int x=0; x<row.length(); x++) {
                if (eaten[z][x]) continue;
                char c=row.charAt(x);
                if (c=='.') renderSmallDot(gl,glut,x,z);
                else if (c=='o') renderPowerPellet(gl,glut,x,z,t);
            }
        }
    }

    private void renderSmallDot(GL2 gl, GLUT glut, int x, int z) {
        setMaterial(gl,
            new float[]{0.4f,0.4f,0.4f,1f}, new float[]{0.9f,0.9f,0.9f,1f},
            new float[]{1f,1f,1f,1f}, new float[]{0.90f,0.90f,0.90f,1f}, 32f);
        gl.glColor3f(0.95f,0.95f,0.95f);
        gl.glPushMatrix(); gl.glTranslatef(x+0.5f,0.12f,z+0.5f);
        glut.glutSolidSphere(0.08f,8,8);
        gl.glPopMatrix(); resetEmission(gl);
    }

    private void renderPowerPellet(GL2 gl, GLUT glut, int x, int z, float t) {
        float pulse=0.18f+0.07f*(float)Math.sin(t*5f+x);
        setMaterial(gl,
            new float[]{0.2f,0.2f,0.6f,1f}, new float[]{0.7f,0.7f,1.0f,1f},
            new float[]{1f,1f,1f,1f}, new float[]{0.80f,0.80f,1.20f,1f}, 128f);
        gl.glColor3f(0.80f,0.80f,1.00f);
        gl.glPushMatrix(); gl.glTranslatef(x+0.5f,0.22f,z+0.5f);
        glut.glutSolidSphere(pulse,16,16);
        gl.glPopMatrix(); resetEmission(gl);
    }

    public void renderPelletGlow(GL2 gl, GLUT glut, float t) {
        for (int z=0; z<LAYOUT.length; z++) {
            String row=LAYOUT[z];
            for (int x=0; x<row.length(); x++) {
                if (row.charAt(x)=='o'&&!eaten[z][x]) {
                    float p=0.08f*(float)Math.sin(t*5f+x+z);
                    for (int l=3; l>=1; l--) {
                        gl.glColor4f(0.5f,0.5f,1.0f,0.06f*l+p);
                        gl.glPushMatrix(); gl.glTranslatef(x+0.5f,0.22f,z+0.5f);
                        glut.glutSolidSphere(0.35f+l*0.30f,12,12);
                        gl.glPopMatrix();
                    }
                }
            }
        }
    }

    // ── Caja texturizada ──────────────────────────────────────────────
    private void drawTexturedBox(GL2 gl, float w, float h, float d) {
        float hw=w*.5f,hh=h*.5f,hd=d*.5f;
        gl.glBegin(GL2.GL_QUADS);
        gl.glNormal3f(0,0,1);
        gl.glTexCoord2f(0,0);gl.glVertex3f(-hw,-hh,hd); gl.glTexCoord2f(1,0);gl.glVertex3f(hw,-hh,hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(hw,hh,hd); gl.glTexCoord2f(0,1);gl.glVertex3f(-hw,hh,hd);
        gl.glNormal3f(0,0,-1);
        gl.glTexCoord2f(0,0);gl.glVertex3f(hw,-hh,-hd); gl.glTexCoord2f(1,0);gl.glVertex3f(-hw,-hh,-hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(-hw,hh,-hd); gl.glTexCoord2f(0,1);gl.glVertex3f(hw,hh,-hd);
        gl.glNormal3f(-1,0,0);
        gl.glTexCoord2f(0,0);gl.glVertex3f(-hw,-hh,-hd); gl.glTexCoord2f(1,0);gl.glVertex3f(-hw,-hh,hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(-hw,hh,hd); gl.glTexCoord2f(0,1);gl.glVertex3f(-hw,hh,-hd);
        gl.glNormal3f(1,0,0);
        gl.glTexCoord2f(0,0);gl.glVertex3f(hw,-hh,hd); gl.glTexCoord2f(1,0);gl.glVertex3f(hw,-hh,-hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(hw,hh,-hd); gl.glTexCoord2f(0,1);gl.glVertex3f(hw,hh,hd);
        gl.glNormal3f(0,1,0);
        gl.glTexCoord2f(0,0);gl.glVertex3f(-hw,hh,hd); gl.glTexCoord2f(1,0);gl.glVertex3f(hw,hh,hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(hw,hh,-hd); gl.glTexCoord2f(0,1);gl.glVertex3f(-hw,hh,-hd);
        gl.glNormal3f(0,-1,0);
        gl.glTexCoord2f(0,0);gl.glVertex3f(-hw,-hh,-hd); gl.glTexCoord2f(1,0);gl.glVertex3f(hw,-hh,-hd);
        gl.glTexCoord2f(1,1);gl.glVertex3f(hw,-hh,hd); gl.glTexCoord2f(0,1);gl.glVertex3f(-hw,-hh,hd);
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
