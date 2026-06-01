package pacman3d;

import com.jogamp.opengl.*;
import com.jogamp.opengl.glu.GLU;
import com.jogamp.opengl.util.gl2.GLUT;
import java.awt.event.*;

/**
 * GameRenderer – Sala de Arcade completa + vista pantalla completa.
 *
 *  NUEVO:
 *   • Sala de arcade con 8 máquinas decorativas de juegos clásicos:
 *     Space Invaders, Galaga, Asteroids, Donkey Kong, Street Fighter,
 *     Tetris, Frogger, Centipede.
 *   • Decoración: neones en techo y paredes, letrero "ARCADE" en pared
 *     trasera, luces de techo, piso con baldosas.
 *   • La iluminación de cada máquina colorea el ambiente.
 *   • Tecla F → vista pantalla completa del juego (modo jugar cómodo).
 *     La pantalla mantiene la relación de aspecto con barras negras.
 *
 *  CONTROLES:
 *    ← → ↑ ↓   mover PacMan
 *    A/D       rotar cámara del juego (FBO)
 *    W/S       inclinar cámara del juego
 *    Q/E       zoom cámara del juego
 *    Z / X     acercar / alejar cámara de la sala
 *    F         alternar:  sala 3D  ↔  juego pantalla completa
 *    R         resetear cámara juego
 *    P         reiniciar partida
 *    M         mute
 */
public class GameRenderer implements GLEventListener, KeyListener {

    private final GLU  glu  = new GLU();
    private final GLUT glut = new GLUT();

    private final Maze          maze   = new Maze();
    private final PacManEntity  pacman = new PacManEntity();
    private final GhostEntity[] ghosts;

    private final SoundManager sound = new SoundManager();
    private boolean wasFrightened    = false;
    private boolean deathSoundPlayed = false;

    // ── Cámara del juego (FBO) ────────────────────────────────────────
    private float camYaw   =  0f, camPitch = 55f, camDist = 26f;
    private static final float CX = 14f, CZ = 15.5f;
    private static final float LX = 10f, LY = 22f, LZ = 10f;

    // ── Cámara de la sala ─────────────────────────────────────────────
    private float cabZoom  = 1.0f;
    private static final float CAB_ANG = 22f;

    // ── Modo vista ────────────────────────────────────────────────────
    /** false = sala 3D,  true = juego pantalla completa */
    private boolean fullGameView = false;

    // ── Ventana ───────────────────────────────────────────────────────
    private int vpW = 1280, vpH = 720;
    private long startTime;
    private int  score = 0, deaths = 0;
    private float deathFlash = 0f;
    private final float[] cameraPos = new float[3];

    // ── FBO ───────────────────────────────────────────────────────────
    private int fboId = 0, gameTexId = 0, depthRbId = 0;
    private static final int FBO_W = 896, FBO_H = 672;

    // ── Dimensiones de la máquina principal ──────────────────────────
    private static final float CHW  = 1.50f, CH   = 4.50f, CD   = 1.80f;
    private static final float MHW  = 1.72f, MH   = 0.88f;
    private static final float SCRXW= 1.00f, SCRYB= 2.30f, SCRYT= 3.90f;
    private static final float SCRZ = -0.04f;
    private static final float CPY0 = 1.48f, CPY1 = 2.12f;
    private static final float CPFZ = 0.62f, CPFY = 1.28f;

    // ──────────────────────────────────────────────────────────────────
    public GameRenderer() {
        ghosts = new GhostEntity[]{
            new GhostEntity(13.5f,14.5f,1.00f,0.10f,0.10f,"Blinky",0, 1.0f,3.2f),
            new GhostEntity(15.5f,14.5f,1.00f,0.60f,0.80f,"Pinky", 1, 4.0f,3.0f),
            new GhostEntity(13.5f,15.5f,0.00f,1.00f,0.90f,"Inky",  2, 7.0f,2.8f),
            new GhostEntity(15.5f,15.5f,1.00f,0.60f,0.00f,"Clyde", 3,10.0f,2.9f),
        };
    }

    @Override
    public void init(GLAutoDrawable d) {
        GL2 gl = d.getGL().getGL2();
        startTime = System.currentTimeMillis();
        gl.glClearColor(0.02f,0.02f,0.03f,1f);
        gl.glEnable(GL2.GL_DEPTH_TEST); gl.glDepthFunc(GL2.GL_LEQUAL);
        gl.glEnable(GL2.GL_CULL_FACE);  gl.glCullFace(GL2.GL_BACK);
        gl.glEnable(GL2.GL_LIGHTING);
        for(int i=0;i<8;i++) gl.glEnable(GL2.GL_LIGHT0+i);
        gl.glEnable(GL2.GL_COLOR_MATERIAL);
        gl.glColorMaterial(GL2.GL_FRONT_AND_BACK,GL2.GL_AMBIENT_AND_DIFFUSE);
        gl.glEnable(GL2.GL_NORMALIZE); gl.glShadeModel(GL2.GL_SMOOTH);
        gl.glLightModelfv(GL2.GL_LIGHT_MODEL_AMBIENT,new float[]{0.04f,0.04f,0.10f,1f},0);
        gl.glLightModeli(GL2.GL_LIGHT_MODEL_LOCAL_VIEWER,GL2.GL_TRUE);
        gl.glEnable(GL2.GL_FOG);
        gl.glFogfv(GL2.GL_FOG_COLOR,new float[]{0.01f,0.01f,0.06f,1f},0);
        gl.glFogf(GL2.GL_FOG_DENSITY,0.022f);
        gl.glFogi(GL2.GL_FOG_MODE,GL2.GL_EXP2);
        gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        maze.init(gl);
        initFBO(gl);
        sound.load("siren","/sounds/pacman_siren.wav");
        sound.load("frightened","/sounds/pacman_frightened.wav");
        sound.load("chomp","/sounds/pacman_chomp.wav");
        sound.load("power","/sounds/pacman_power.wav");
        sound.load("eatghost","/sounds/pacman_eatghost.wav");
        sound.load("death","/sounds/pacman_death.wav");
        sound.setVolume("siren",-10f); sound.setVolume("frightened",-8f);
        sound.setVolume("chomp",-3f);
        sound.loopMusic("siren");
    }

    private void initFBO(GL2 gl) {
        try {
            int[] ids=new int[1];
            gl.glGenTextures(1,ids,0); gameTexId=ids[0];
            gl.glBindTexture(GL2.GL_TEXTURE_2D,gameTexId);
            gl.glTexParameteri(GL2.GL_TEXTURE_2D,GL2.GL_TEXTURE_MIN_FILTER,GL2.GL_LINEAR);
            gl.glTexParameteri(GL2.GL_TEXTURE_2D,GL2.GL_TEXTURE_MAG_FILTER,GL2.GL_LINEAR);
            gl.glTexParameteri(GL2.GL_TEXTURE_2D,GL2.GL_TEXTURE_WRAP_S,GL2.GL_CLAMP_TO_EDGE);
            gl.glTexParameteri(GL2.GL_TEXTURE_2D,GL2.GL_TEXTURE_WRAP_T,GL2.GL_CLAMP_TO_EDGE);
            gl.glTexImage2D(GL2.GL_TEXTURE_2D,0,GL2.GL_RGB,FBO_W,FBO_H,0,GL2.GL_RGB,GL2.GL_UNSIGNED_BYTE,null);
            gl.glBindTexture(GL2.GL_TEXTURE_2D,0);
            gl.glGenRenderbuffers(1,ids,0); depthRbId=ids[0];
            gl.glBindRenderbuffer(GL2.GL_RENDERBUFFER,depthRbId);
            gl.glRenderbufferStorage(GL2.GL_RENDERBUFFER,GL2.GL_DEPTH_COMPONENT24,FBO_W,FBO_H);
            gl.glBindRenderbuffer(GL2.GL_RENDERBUFFER,0);
            gl.glGenFramebuffers(1,ids,0); fboId=ids[0];
            gl.glBindFramebuffer(GL2.GL_FRAMEBUFFER,fboId);
            gl.glFramebufferTexture2D(GL2.GL_FRAMEBUFFER,GL2.GL_COLOR_ATTACHMENT0,GL2.GL_TEXTURE_2D,gameTexId,0);
            gl.glFramebufferRenderbuffer(GL2.GL_FRAMEBUFFER,GL2.GL_DEPTH_ATTACHMENT,GL2.GL_RENDERBUFFER,depthRbId);
            int st=gl.glCheckFramebufferStatus(GL2.GL_FRAMEBUFFER);
            gl.glBindFramebuffer(GL2.GL_FRAMEBUFFER,0);
            System.out.println("[FBO] "+(st==GL2.GL_FRAMEBUFFER_COMPLETE?"OK":"Error: "+st));
            if(st!=GL2.GL_FRAMEBUFFER_COMPLETE) fboId=0;
        } catch(Exception e){System.err.println("[FBO] "+e.getMessage());fboId=0;}
    }

    // ═════════════════════════════════════════════════════════════════
    @Override
    public void display(GLAutoDrawable d) {
        GL2 gl=d.getGL().getGL2();
        float t=(System.currentTimeMillis()-startTime)/1000f;

        // Paso 1: Juego → FBO siempre
        if(fboId!=0){
            gl.glBindFramebuffer(GL2.GL_FRAMEBUFFER,fboId);
            gl.glViewport(0,0,FBO_W,FBO_H);
            renderGameScene(gl,t);
            gl.glBindFramebuffer(GL2.GL_FRAMEBUFFER,0);
        }

        // Paso 2: Vista elegida
        gl.glViewport(0,0,vpW,vpH);
        gl.glClear(GL2.GL_COLOR_BUFFER_BIT|GL2.GL_DEPTH_BUFFER_BIT);

        if(fullGameView){
            renderFullGameView(gl);   // ← pantalla completa
        } else {
            if(fboId!=0) renderArcadeRoom(gl,t);  // ← sala 3D
            else renderGameScene(gl,t);
        }

        boolean anyF=false;
        for(GhostEntity g:ghosts) if(g.isFrightened()){anyF=true;break;}
        renderHUD(gl,anyF);
        gl.glFlush();
    }

    // ═════════════════════════════════════════════════════════════════
    //  VISTA PANTALLA COMPLETA (tecla F)
    //  Renderiza la textura FBO a pantalla completa, respetando la
    //  relación de aspecto del juego (barras negras si necesario).
    // ═════════════════════════════════════════════════════════════════
    private void renderFullGameView(GL2 gl) {
        gl.glDisable(GL2.GL_LIGHTING); gl.glDisable(GL2.GL_DEPTH_TEST);
        gl.glDisable(GL2.GL_FOG);

        gl.glMatrixMode(GL2.GL_PROJECTION); gl.glLoadIdentity();
        gl.glOrtho(0,vpW,0,vpH,-1,1);
        gl.glMatrixMode(GL2.GL_MODELVIEW); gl.glLoadIdentity();

        // Letterbox: mantener aspecto 4:3 del juego
        float ga=(float)FBO_W/FBO_H, sa=(float)vpW/vpH;
        int dw,dh,dx,dy;
        if(sa>ga){ dh=vpH; dw=(int)(vpH*ga); dx=(vpW-dw)/2; dy=0; }
        else      { dw=vpW; dh=(int)(vpW/ga); dx=0; dy=(vpH-dh)/2; }

        gl.glEnable(GL2.GL_TEXTURE_2D);
        gl.glBindTexture(GL2.GL_TEXTURE_2D,gameTexId);
        gl.glTexEnvf(GL2.GL_TEXTURE_ENV,GL2.GL_TEXTURE_ENV_MODE,GL2.GL_REPLACE);
        gl.glColor4f(1,1,1,1);
        gl.glBegin(GL2.GL_QUADS);
        gl.glTexCoord2f(0,0); gl.glVertex2i(dx,dy);
        gl.glTexCoord2f(1,0); gl.glVertex2i(dx+dw,dy);
        gl.glTexCoord2f(1,1); gl.glVertex2i(dx+dw,dy+dh);
        gl.glTexCoord2f(0,1); gl.glVertex2i(dx,dy+dh);
        gl.glEnd();
        gl.glDisable(GL2.GL_TEXTURE_2D);

        // Bordes negros
        gl.glColor3f(0,0,0);
        if(dx>0){
            gl.glBegin(GL2.GL_QUADS); gl.glVertex2i(0,0);gl.glVertex2i(dx,0);gl.glVertex2i(dx,vpH);gl.glVertex2i(0,vpH); gl.glEnd();
            gl.glBegin(GL2.GL_QUADS); gl.glVertex2i(dx+dw,0);gl.glVertex2i(vpW,0);gl.glVertex2i(vpW,vpH);gl.glVertex2i(dx+dw,vpH); gl.glEnd();
        }
        if(dy>0){
            gl.glBegin(GL2.GL_QUADS); gl.glVertex2i(0,0);gl.glVertex2i(vpW,0);gl.glVertex2i(vpW,dy);gl.glVertex2i(0,dy); gl.glEnd();
            gl.glBegin(GL2.GL_QUADS); gl.glVertex2i(0,dy+dh);gl.glVertex2i(vpW,dy+dh);gl.glVertex2i(vpW,vpH);gl.glVertex2i(0,vpH); gl.glEnd();
        }

        // Indicador de vista en esquina
        gl.glEnable(GL2.GL_LIGHTING);
    }

    // ═════════════════════════════════════════════════════════════════
    //  SALA ARCADE 3D COMPLETA
    // ═════════════════════════════════════════════════════════════════
    private void renderArcadeRoom(GL2 gl, float t) {
        // Cámara de la sala (zoom controlado con Z/X)
        gl.glMatrixMode(GL2.GL_PROJECTION); gl.glLoadIdentity();
        glu.gluPerspective(44.0,(double)vpW/vpH,0.3,140.0);
        gl.glMatrixMode(GL2.GL_MODELVIEW); gl.glLoadIdentity();

        float baseD = 11.0f * cabZoom;
        float eyeX  = -(float)(baseD*Math.sin(Math.toRadians(CAB_ANG)));
        float eyeY  = baseD * 0.48f;
        float eyeZ  = (float)(baseD*Math.cos(Math.toRadians(CAB_ANG)));
        glu.gluLookAt(eyeX,eyeY,eyeZ,  0,2.0,-1.0,  0,1,0);

        for(int i=1;i<8;i++) gl.glDisable(GL2.GL_LIGHT0+i);
        setupRoomLights(gl,t);
        gl.glDisable(GL2.GL_FOG);
        gl.glEnable(GL2.GL_LIGHTING);
        gl.glEnable(GL2.GL_DEPTH_TEST);

        drawArcadeHall(gl,t);         // sala + decoración
        drawMainMachine(gl,t);         // Pac-Man (principal)
        drawAllDecorativeMachines(gl); // otras 8 máquinas
    }

    // ── Luces de la sala ──────────────────────────────────────────────
    private void setupRoomLights(GL2 gl, float t) {
        // LIGHT0: cálida desde arriba-derecha
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_POSITION,new float[]{6f,14f,8f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_AMBIENT, new float[]{0.10f,0.09f,0.07f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_DIFFUSE, new float[]{0.70f,0.65f,0.52f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_SPECULAR,new float[]{0.90f,0.85f,0.70f,1f},0);
        gl.glLightf(GL2.GL_LIGHT0,GL2.GL_CONSTANT_ATTENUATION,1f);
        gl.glLightf(GL2.GL_LIGHT0,GL2.GL_LINEAR_ATTENUATION,0f);
        gl.glLightf(GL2.GL_LIGHT0,GL2.GL_QUADRATIC_ATTENUATION,0f);

        // LIGHT1: relleno suave
        gl.glEnable(GL2.GL_LIGHT1);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_POSITION,new float[]{-7f,4f,9f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_AMBIENT, new float[]{0,0,0,1f},0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_DIFFUSE, new float[]{0.25f,0.25f,0.32f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_SPECULAR,new float[]{0.10f,0.10f,0.15f,1f},0);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_CONSTANT_ATTENUATION,1f);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_LINEAR_ATTENUATION,0f);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_QUADRATIC_ATTENUATION,0f);

        // LIGHT2: marquesina Pac-Man (cálida amarilla)
        gl.glEnable(GL2.GL_LIGHT2);
        gl.glLightfv(GL2.GL_LIGHT2,GL2.GL_POSITION,new float[]{0f,CH+MH*.5f,0.2f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT2,GL2.GL_DIFFUSE, new float[]{0.90f,0.70f,0.15f,1f},0);
        gl.glLightf(GL2.GL_LIGHT2,GL2.GL_CONSTANT_ATTENUATION,0.10f);
        gl.glLightf(GL2.GL_LIGHT2,GL2.GL_LINEAR_ATTENUATION,0.06f);
        gl.glLightf(GL2.GL_LIGHT2,GL2.GL_QUADRATIC_ATTENUATION,0.012f);

        // LIGHT3: pantalla Pac-Man (azul pulsante)
        gl.glEnable(GL2.GL_LIGHT3);
        float sc=0.6f+0.2f*(float)Math.sin(t*1.5f);
        gl.glLightfv(GL2.GL_LIGHT3,GL2.GL_POSITION,new float[]{0f,(SCRYB+SCRYT)*.5f,1.5f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT3,GL2.GL_DIFFUSE, new float[]{0.04f*sc,0.10f*sc,0.45f*sc,1f},0);
        gl.glLightf(GL2.GL_LIGHT3,GL2.GL_CONSTANT_ATTENUATION,0.15f);
        gl.glLightf(GL2.GL_LIGHT3,GL2.GL_LINEAR_ATTENUATION,0.10f);
        gl.glLightf(GL2.GL_LIGHT3,GL2.GL_QUADRATIC_ATTENUATION,0.022f);

        // LIGHT4: glow pared izquierda (verde / Space Invaders)
        gl.glEnable(GL2.GL_LIGHT4);
        gl.glLightfv(GL2.GL_LIGHT4,GL2.GL_POSITION,new float[]{-9f,4f,-5f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT4,GL2.GL_DIFFUSE, new float[]{0.0f,0.30f,0.12f,1f},0);
        gl.glLightf(GL2.GL_LIGHT4,GL2.GL_CONSTANT_ATTENUATION,0.20f);
        gl.glLightf(GL2.GL_LIGHT4,GL2.GL_LINEAR_ATTENUATION,0.08f);
        gl.glLightf(GL2.GL_LIGHT4,GL2.GL_QUADRATIC_ATTENUATION,0.010f);

        // LIGHT5: glow pared derecha (rojo / Donkey Kong)
        gl.glEnable(GL2.GL_LIGHT5);
        gl.glLightfv(GL2.GL_LIGHT5,GL2.GL_POSITION,new float[]{9f,4f,-5f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT5,GL2.GL_DIFFUSE, new float[]{0.30f,0.08f,0.00f,1f},0);
        gl.glLightf(GL2.GL_LIGHT5,GL2.GL_CONSTANT_ATTENUATION,0.20f);
        gl.glLightf(GL2.GL_LIGHT5,GL2.GL_LINEAR_ATTENUATION,0.08f);
        gl.glLightf(GL2.GL_LIGHT5,GL2.GL_QUADRATIC_ATTENUATION,0.010f);

        // LIGHT6: neon trasero (magenta)
        gl.glEnable(GL2.GL_LIGHT6);
        float np=0.7f+0.3f*(float)Math.sin(t*0.8f);
        gl.glLightfv(GL2.GL_LIGHT6,GL2.GL_POSITION,new float[]{0f,6f,-13f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT6,GL2.GL_DIFFUSE, new float[]{np*0.3f,0f,np*0.25f,1f},0);
        gl.glLightf(GL2.GL_LIGHT6,GL2.GL_CONSTANT_ATTENUATION,0.15f);
        gl.glLightf(GL2.GL_LIGHT6,GL2.GL_LINEAR_ATTENUATION,0.06f);
        gl.glLightf(GL2.GL_LIGHT6,GL2.GL_QUADRATIC_ATTENUATION,0.008f);
    }

    // ═════════════════════════════════════════════════════════════════
    //  SALA: PAREDES, TECHO, DECORACIÓN NEÓN
    // ═════════════════════════════════════════════════════════════════
    private void drawArcadeHall(GL2 gl, float t) {
        final float RW=13f, RD=16f, RH=9f;  // ancho, prof, alto

        // ── Piso (baldosas oscuras 2×2) ────────────────────────────────
        gl.glDisable(GL2.GL_LIGHTING);
        for(int xi=-7;xi<7;xi++) for(int zi=-9;zi<5;zi++){
            boolean c=((xi+zi)%2==0);
            gl.glColor3f(c?0.07f:0.05f, c?0.07f:0.05f, c?0.10f:0.07f);
            gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,1,0);
            gl.glVertex3f(xi*2,-0.56f,zi*2); gl.glVertex3f(xi*2+2,-0.56f,zi*2);
            gl.glVertex3f(xi*2+2,-0.56f,zi*2+2); gl.glVertex3f(xi*2,-0.56f,zi*2+2);
            gl.glEnd();
        }
        // Líneas del piso
        gl.glEnable(GL2.GL_BLEND); gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        gl.glColor4f(0.18f,0.18f,0.22f,0.35f); gl.glLineWidth(0.7f);
        gl.glBegin(GL2.GL_LINES);
        for(float i=-RW;i<=RW;i+=2){
            gl.glVertex3f(i,-0.55f,-RD); gl.glVertex3f(i,-0.55f,RW*.4f);
            gl.glVertex3f(-RW,-0.55f,i); gl.glVertex3f(RW,-0.55f,i);
        }
        gl.glEnd();
        gl.glDisable(GL2.GL_BLEND);
        gl.glEnable(GL2.GL_LIGHTING);

        // ── Paredes ────────────────────────────────────────────────────
        gl.glColor3f(0.04f,0.04f,0.06f);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_AMBIENT, new float[]{0.02f,0.02f,0.03f,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE, new float[]{0.04f,0.04f,0.06f,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_SPECULAR,new float[]{0.10f,0.10f,0.14f,1},0);
        gl.glMaterialf (GL2.GL_FRONT_AND_BACK,GL2.GL_SHININESS,8f);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{0,0,0,1},0);
        // Pared trasera
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,0,1);
        gl.glVertex3f(-RW,-0.56f,-RD); gl.glVertex3f(RW,-0.56f,-RD);
        gl.glVertex3f(RW,RH,-RD); gl.glVertex3f(-RW,RH,-RD); gl.glEnd();
        // Pared izquierda
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(1,0,0);
        gl.glVertex3f(-RW,-0.56f,-RD); gl.glVertex3f(-RW,-0.56f,RW*.4f);
        gl.glVertex3f(-RW,RH,RW*.4f); gl.glVertex3f(-RW,RH,-RD); gl.glEnd();
        // Pared derecha
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(-1,0,0);
        gl.glVertex3f(RW,-0.56f,RW*.4f); gl.glVertex3f(RW,-0.56f,-RD);
        gl.glVertex3f(RW,RH,-RD); gl.glVertex3f(RW,RH,RW*.4f); gl.glEnd();
        // Techo
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,-1,0);
        gl.glVertex3f(-RW,RH,-RD); gl.glVertex3f(RW,RH,-RD);
        gl.glVertex3f(RW,RH,RW*.4f); gl.glVertex3f(-RW,RH,RW*.4f); gl.glEnd();

        // ── Neones en los bordes del techo ─────────────────────────────
        // Cyan delante y detrás
        emitBox(gl,0.0f,0.75f,0.85f, -RW,RH-0.12f,-RD, RW,RH,RH-0.08f);
        emitBox(gl,0.0f,0.75f,0.85f, -RW,RH-0.12f,RW*.3f, RW,RH,RW*.4f);
        // Magenta en los lados
        emitBox(gl,0.80f,0.0f,0.70f, -RW,RH-0.12f,-RD, -RW+0.12f,RH,RW*.4f);
        emitBox(gl,0.80f,0.0f,0.70f,  RW-0.12f,RH-0.12f,-RD, RW,RH,RW*.4f);

        // ── Focos de techo (rectángulos emisivos blancos) ─────────────
        for(float fx=-8;fx<=8;fx+=4){
            for(float fz=-12;fz<4;fz+=5){
                emitBox(gl,0.90f,0.88f,0.80f, fx-0.4f,RH-0.05f,fz-0.6f, fx+0.4f,RH,fz+0.6f);
            }
        }

        // ── Letrero "ARCADE" en pared trasera ─────────────────────────
        gl.glDisable(GL2.GL_LIGHTING);
        gl.glLineWidth(4.5f);
        final float TS2=0.030f;
        int tw2=0; for(char c:"ARCADE".toCharArray()) tw2+=glut.glutStrokeWidth(GLUT.STROKE_ROMAN,c);
        float txOff2=-(tw2*TS2)/2;
        // Sombra
        gl.glColor3f(0.25f,0.0f,0.20f);
        gl.glPushMatrix(); gl.glTranslatef(txOff2+0.08f,6.30f,-RD+0.05f);
        gl.glScalef(TS2,TS2,TS2);
        for(char c:"ARCADE".toCharArray()) glut.glutStrokeCharacter(GLUT.STROKE_ROMAN,c);
        gl.glPopMatrix();
        // Magenta brillante
        gl.glColor3f(1.00f,0.12f,0.85f);
        gl.glPushMatrix(); gl.glTranslatef(txOff2,6.40f,-RD+0.06f);
        gl.glScalef(TS2,TS2,TS2);
        for(char c:"ARCADE".toCharArray()) glut.glutStrokeCharacter(GLUT.STROKE_ROMAN,c);
        gl.glPopMatrix();
        gl.glLineWidth(1f);
        gl.glEnable(GL2.GL_LIGHTING);

        // ── Franjas de neón horizontales en paredes ────────────────────
        // Izquierda: verde
        emitBox(gl,0.0f,0.70f,0.25f, -RW,3.8f,-RD, -RW+0.10f,4.0f,RW*.3f);
        // Derecha: rojo-naranja
        emitBox(gl,0.80f,0.20f,0.0f,  RW-0.10f,3.8f,-RD, RW,4.0f,RW*.3f);
        // Franja baja pared trasera
        emitBox(gl,0.15f,0.15f,0.80f, -RW,0.80f,-RD, RW,1.0f,-RD+0.10f);
    }

    /** Caja con material emisivo (brilla sin depender de luces). */
    private void emitBox(GL2 gl,float er,float eg,float eb,
                          float x0,float y0,float z0,float x1,float y1,float z1){
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{er,eg,eb,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE, new float[]{er,eg,eb,1},0);
        gl.glColor3f(er,eg,eb);
        box(gl,x0,y0,z0,x1,y1,z1);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{0,0,0,1},0);
    }

    // ═════════════════════════════════════════════════════════════════
    //  MÁQUINAS DECORATIVAS
    //  Layout de la sala:
    //    Pared izquierda (x≈-9.2): Space Invaders, Galaga, Asteroids
    //    Pared derecha   (x≈ 9.2): Donkey Kong, Street Fighter, Tetris
    //    Pared trasera   (z≈-12):  Frogger, Centipede
    // ═════════════════════════════════════════════════════════════════
    private void drawAllDecorativeMachines(GL2 gl) {
        // Pared IZQUIERDA – máquinas giradas 90° (frente hacia centro)
        decMachine(gl, -9.2f,-1.5f,  90f, 0.05f,0.72f,0.12f, "SPACE INV.", 0.00f,0.08f,0.00f);
        decMachine(gl, -9.2f,-5.5f,  90f, 0.10f,0.30f,0.90f, "GALAGA",     0.00f,0.00f,0.08f);
        decMachine(gl, -9.2f,-9.5f,  90f, 0.75f,0.75f,0.80f, "ASTEROIDS",  0.06f,0.06f,0.08f);
        // Pared DERECHA – máquinas giradas -90° (frente hacia centro)
        decMachine(gl,  9.2f,-1.5f, -90f, 0.85f,0.25f,0.05f, "DK",         0.08f,0.02f,0.00f);
        decMachine(gl,  9.2f,-5.5f, -90f, 0.70f,0.05f,0.05f, "S.FIGHTER",  0.08f,0.00f,0.00f);
        decMachine(gl,  9.2f,-9.5f, -90f, 0.50f,0.05f,0.75f, "TETRIS",     0.04f,0.00f,0.07f);
        // Pared TRASERA – máquinas de frente
        decMachine(gl, -3.8f,-11.5f,  0f, 0.90f,0.50f,0.05f, "FROGGER",    0.08f,0.04f,0.00f);
        decMachine(gl,  3.8f,-11.5f,  0f, 0.05f,0.60f,0.60f, "CENTIPEDE",  0.00f,0.05f,0.05f);
    }

    /**
     * Dibuja una máquina arcade simplificada.
     * r,g,b = color del cuerpo; sr,sg,sb = color de la pantalla.
     */
    private void decMachine(GL2 gl,float x,float z,float rotY,
                             float r,float g,float b,
                             String title,float sr,float sg,float sb){
        gl.glPushMatrix();
        gl.glTranslatef(x,0,z);
        gl.glRotatef(rotY,0,1,0);

        // Cuerpo
        mCab(gl,r,g,b,60f);
        box(gl,-CHW-0.04f,0,-CD,-CHW,CH,0);
        box(gl, CHW,0,-CD, CHW+0.04f,CH,0);
        box(gl,-CHW,0,-CD-0.04f,CHW,CH,-CD);
        box(gl,-CHW,CH-0.04f,-CD,CHW,CH,0);
        // Frente
        box(gl,-CHW,SCRYT+0.08f,-0.05f,CHW,CH-0.05f,0.01f);
        float BW=0.13f;
        box(gl,-CHW,CPY1,-0.05f,-SCRXW-BW,SCRYT+0.10f,0.01f);
        box(gl, SCRXW+BW,CPY1,-0.05f,CHW,SCRYT+0.10f,0.01f);
        box(gl,-CHW,0,-0.05f,CHW,CPFY-0.05f,0.01f);
        // Marquesina
        float mr=Math.min(1f,r*1.15f),mg=Math.min(1f,g*1.15f),mb=Math.min(1f,b*1.15f);
        mCab(gl,mr,mg,mb,80f);
        box(gl,-MHW,CH,-0.55f,MHW,CH+MH,0.12f);
        // Franja oscura marquesina
        mCab(gl,r*0.55f,g*0.55f,b*0.55f,30f);
        box(gl,-MHW+0.05f,CH+MH-0.20f,0.06f,MHW-0.05f,CH+MH-0.02f,0.14f);
        // Bisel
        mCab(gl,0.06f,0.06f,0.08f,40f);
        box(gl,-SCRXW-BW,SCRYT,-0.12f, SCRXW+BW,SCRYT+BW,0.02f);
        box(gl,-SCRXW-BW,SCRYB-BW,-0.12f, SCRXW+BW,SCRYB,0.02f);
        box(gl,-SCRXW-BW,SCRYB-BW,-0.12f,-SCRXW,SCRYT+BW,0.02f);
        box(gl, SCRXW,SCRYB-BW,-0.12f, SCRXW+BW,SCRYT+BW,0.02f);
        // Base
        mCab(gl,0.06f,0.06f,0.08f,20f);
        box(gl,-CHW-0.28f,-0.55f,-CD-0.16f,CHW+0.28f,0,0.16f);

        // Pantalla de color (con emisión suave)
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{sr*0.6f,sg*0.6f,sb*0.6f,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE, new float[]{sr,sg,sb,1},0);
        gl.glColor3f(sr,sg,sb);
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,0,1);
        gl.glVertex3f(-SCRXW,SCRYB,-0.05f); gl.glVertex3f(SCRXW,SCRYB,-0.05f);
        gl.glVertex3f( SCRXW,SCRYT,-0.05f); gl.glVertex3f(-SCRXW,SCRYT,-0.05f);
        gl.glEnd();
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION,new float[]{0,0,0,1},0);

        // Título en marquesina
        gl.glDisable(GL2.GL_LIGHTING);
        final float TS=0.0042f;
        int tw=0; for(char c:title.toCharArray()) tw+=glut.glutStrokeWidth(GLUT.STROKE_ROMAN,c);
        float ox=-(tw*TS)/2;
        gl.glColor3f(Math.min(1f,r+0.5f),Math.min(1f,g+0.5f),Math.min(1f,b+0.5f));
        gl.glLineWidth(2f);
        gl.glPushMatrix(); gl.glTranslatef(ox,CH+0.22f,0.13f); gl.glScalef(TS,TS,TS);
        for(char c:title.toCharArray()) glut.glutStrokeCharacter(GLUT.STROKE_ROMAN,c);
        gl.glPopMatrix();
        gl.glLineWidth(1f);
        gl.glEnable(GL2.GL_LIGHTING);

        gl.glPopMatrix();
    }

    // ═════════════════════════════════════════════════════════════════
    //  MÁQUINA PRINCIPAL PAC-MAN
    // ═════════════════════════════════════════════════════════════════
    private void drawMainMachine(GL2 gl, float t) {
        drawCabinetBody(gl);
        drawCabinetScreen(gl);
        drawCabinetDetails(gl,t);
    }

    private void drawCabinetBody(GL2 gl) {
        mCab(gl,1.00f,0.80f,0.00f,80f);
        box(gl,-CHW-0.05f,0,-CD,-CHW,CH,0);
        box(gl, CHW,0,-CD, CHW+0.05f,CH,0);
        box(gl,-CHW,0,-CD-0.05f,CHW,CH,-CD);
        box(gl,-CHW,CH-0.05f,-CD,CHW,CH,0.01f);
        float BW=0.13f;
        box(gl,-CHW,SCRYT+0.10f,-0.06f,CHW,CH-0.06f,0.01f);
        box(gl,-CHW,CPY1,-0.06f,-SCRXW-BW,SCRYT+0.12f,0.01f);
        box(gl, SCRXW+BW,CPY1,-0.06f,CHW,SCRYT+0.12f,0.01f);
        box(gl,-CHW,0,-0.06f,CHW,CPFY-0.06f,0.01f);
        mCab(gl,1.00f,0.83f,0.02f,90f);
        box(gl,-MHW,CH,-0.58f,MHW,CH+MH,0.15f);
        mCab(gl,0.55f,0.04f,0.00f,50f);
        box(gl,-MHW+0.06f,CH+MH-0.22f,0.06f,MHW-0.06f,CH+MH-0.02f,0.17f);
        mCab(gl,0.06f,0.06f,0.08f,50f);
        float bw=0.13f;
        box(gl,-SCRXW-bw,SCRYT,-0.13f,SCRXW+bw,SCRYT+bw+0.02f,0.02f);
        box(gl,-SCRXW-bw,SCRYB-bw-0.02f,-0.13f,SCRXW+bw,SCRYB,0.02f);
        box(gl,-SCRXW-bw,SCRYB-bw,-0.13f,-SCRXW,SCRYT+bw,0.02f);
        box(gl, SCRXW,SCRYB-bw,-0.13f, SCRXW+bw,SCRYT+bw,0.02f);
        mCab(gl,0.08f,0.08f,0.10f,24f);
        box(gl,-CHW-0.32f,-0.56f,-CD-0.18f,CHW+0.32f,0f,0.18f);
        mCab(gl,0.55f,0.42f,0.00f,24f);
        box(gl,-CHW-0.04f,0,-0.04f,-CHW,CH,0.04f);
        box(gl, CHW,0,-0.04f,CHW+0.04f,CH,0.04f);
    }

    private void drawCabinetScreen(GL2 gl) {
        if(gameTexId==0) return;
        gl.glDisable(GL2.GL_LIGHTING);
        gl.glEnable(GL2.GL_TEXTURE_2D);
        gl.glBindTexture(GL2.GL_TEXTURE_2D,gameTexId);
        gl.glTexEnvf(GL2.GL_TEXTURE_ENV,GL2.GL_TEXTURE_ENV_MODE,GL2.GL_REPLACE);
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,0,1);
        gl.glTexCoord2f(0,0);gl.glVertex3f(-SCRXW,SCRYB,SCRZ);
        gl.glTexCoord2f(1,0);gl.glVertex3f( SCRXW,SCRYB,SCRZ);
        gl.glTexCoord2f(1,1);gl.glVertex3f( SCRXW,SCRYT,SCRZ);
        gl.glTexCoord2f(0,1);gl.glVertex3f(-SCRXW,SCRYT,SCRZ);
        gl.glEnd();
        gl.glDisable(GL2.GL_TEXTURE_2D);
        gl.glEnable(GL2.GL_LIGHTING);
        gl.glEnable(GL2.GL_BLEND); gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        gl.glDisable(GL2.GL_LIGHTING);
        gl.glColor4f(0.03f,0.06f,0.18f,0.22f);
        gl.glBegin(GL2.GL_QUADS);
        gl.glVertex3f(-SCRXW-0.13f,SCRYB-0.13f,0.01f);gl.glVertex3f(SCRXW+0.13f,SCRYB-0.13f,0.01f);
        gl.glVertex3f( SCRXW+0.13f,SCRYT+0.13f,0.01f);gl.glVertex3f(-SCRXW-0.13f,SCRYT+0.13f,0.01f);
        gl.glEnd();
        gl.glDisable(GL2.GL_BLEND); gl.glEnable(GL2.GL_LIGHTING);
    }

    private void drawCabinetDetails(GL2 gl, float t) {
        mCab(gl,0.11f,0.11f,0.15f,42f);
        float ny=CPFZ,nz=-(CPFY-CPY0),nl=(float)Math.sqrt(ny*ny+nz*nz);
        gl.glBegin(GL2.GL_QUADS); gl.glNormal3f(0,ny/nl,nz/nl);
        gl.glVertex3f(-CHW+0.10f,CPY0,0); gl.glVertex3f(CHW-0.10f,CPY0,0);
        gl.glVertex3f(CHW-0.10f,CPFY,CPFZ); gl.glVertex3f(-CHW+0.10f,CPFY,CPFZ);
        gl.glEnd();
        float panY=(CPY0+CPFY)*0.5f,panZ=CPFZ*0.50f;
        // Joystick
        float jx=-0.85f,jy=panY+0.05f,jz=panZ+0.02f;
        mCab(gl,0.10f,0.10f,0.13f,32f);
        box(gl,jx-0.22f,panY,panZ-0.18f,jx+0.22f,panY+0.06f,panZ+0.18f);
        mCab(gl,0.12f,0.12f,0.16f,64f);
        gl.glPushMatrix(); gl.glTranslatef(jx,jy,jz);
        glut.glutSolidCylinder(0.045f,0.28f,12,3); gl.glPopMatrix();
        matBtn(gl,0.10f,0.40f,1.00f);
        gl.glPushMatrix(); gl.glTranslatef(jx,jy+0.30f,jz);
        glut.glutSolidSphere(0.13f,16,16); gl.glPopMatrix();
        // Botones 2×2
        matBtn(gl,0.90f,0.08f,0.08f);
        float[][]bOff={{-0.16f,0.10f},{0.16f,0.10f},{-0.16f,-0.12f},{0.16f,-0.12f}};
        for(float[]bO:bOff){
            gl.glPushMatrix(); gl.glTranslatef(0.50f+bO[0],panY+0.06f+bO[1],panZ+0.05f);
            glut.glutSolidSphere(0.095f,12,12); gl.glPopMatrix();
        }
        matBtn(gl,0.15f,0.85f,0.15f);
        gl.glPushMatrix(); gl.glTranslatef(0.95f,panY+0.06f,panZ+0.02f);
        glut.glutSolidSphere(0.090f,12,12); gl.glPopMatrix();
        // Ranura moneda
        mCab(gl,0.06f,0.06f,0.07f,16f);
        box(gl,-0.20f,0.38f,-0.07f,0.20f,0.62f,0.01f);
        mCab(gl,0.85f,0.85f,0.90f,64f);
        box(gl,-0.13f,0.46f,0.00f,0.13f,0.54f,0.02f);
        // Título marquesina
        gl.glDisable(GL2.GL_LIGHTING);
        gl.glLineWidth(3.5f);
        final float TS=0.0054f;
        int totalW=0;
        for(char c:"PAC-MAN".toCharArray()) totalW+=glut.glutStrokeWidth(GLUT.STROKE_ROMAN,c);
        float tX=-(totalW*TS)/2;
        gl.glColor3f(0.35f,0.05f,0.00f);
        gl.glPushMatrix(); gl.glTranslatef(tX+0.025f,CH+0.22f,0.14f); gl.glScalef(TS,TS,TS);
        for(char c:"PAC-MAN".toCharArray()) glut.glutStrokeCharacter(GLUT.STROKE_ROMAN,c);
        gl.glPopMatrix();
        gl.glColor3f(1.00f,0.94f,0.00f);
        gl.glPushMatrix(); gl.glTranslatef(tX,CH+0.25f,0.15f); gl.glScalef(TS,TS,TS);
        for(char c:"PAC-MAN".toCharArray()) glut.glutStrokeCharacter(GLUT.STROKE_ROMAN,c);
        gl.glPopMatrix();
        gl.glLineWidth(1f); gl.glEnable(GL2.GL_LIGHTING);
    }

    // ═════════════════════════════════════════════════════════════════
    //  JUEGO (al FBO)
    // ═════════════════════════════════════════════════════════════════
    private void renderGameScene(GL2 gl, float t) {
        float dt=1f/60f; if(deathFlash>0) deathFlash-=dt;
        gl.glClearColor(0.01f,0.01f,0.09f,1f);
        gl.glClear(GL2.GL_COLOR_BUFFER_BIT|GL2.GL_DEPTH_BUFFER_BIT);
        gl.glMatrixMode(GL2.GL_PROJECTION); gl.glLoadIdentity();
        glu.gluPerspective(60,(fboId!=0?(double)FBO_W/FBO_H:(double)vpW/vpH),0.1,300);
        gl.glMatrixMode(GL2.GL_MODELVIEW); gl.glLoadIdentity();
        double p=Math.toRadians(camPitch),y=Math.toRadians(camYaw);
        cameraPos[0]=CX+camDist*(float)(Math.cos(p)*Math.sin(y));
        cameraPos[1]=    camDist*(float) Math.sin(p);
        cameraPos[2]=CZ+camDist*(float)(Math.cos(p)*Math.cos(y));
        glu.gluLookAt(cameraPos[0],cameraPos[1],cameraPos[2],CX,0,CZ,0,1,0);
        gl.glEnable(GL2.GL_FOG);
        for(int i=0;i<7;i++) gl.glEnable(GL2.GL_LIGHT0+i);
        setupGameLights(gl,t);
        int ate=pacman.consumeLastAte();
        if(ate==1) sound.play("chomp");
        else if(ate==2){sound.play("power");for(GhostEntity g:ghosts)g.setFrightened();sound.loopMusic("frightened");}
        score=maze.getScore();
        float[] pp=pacman.getPosition(); int[] pd=pacman.getDirection();
        for(GhostEntity g:ghosts) g.update(t,maze,pp[0],pp[2],pd[0],pd[1]);
        boolean anyF=false;
        for(GhostEntity g:ghosts) if(g.isFrightened()){anyF=true;break;}
        if(wasFrightened&&!anyF&&deathFlash<=0) sound.loopMusic("siren");
        wasFrightened=anyF;
        checkCollisions(pp);
        if(deathFlash>0&&!deathSoundPlayed){sound.stopMusic();sound.play("death");deathSoundPlayed=true;}
        if(deathFlash<=0&&deathSoundPlayed){sound.loopMusic(anyF?"frightened":"siren");deathSoundPlayed=false;}
        renderShadows(gl,pp); drawFloor(gl);
        maze.render(gl,glut,t); maze.renderDots(gl,glut,t);
        pacman.render(gl,glut,t,maze);
        for(GhostEntity g:ghosts) g.render(gl,glut,t,cameraPos);
        gl.glDisable(GL2.GL_LIGHTING); gl.glEnable(GL2.GL_BLEND);
        gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE); gl.glDepthMask(false);
        maze.renderPelletGlow(gl,glut,t);
        gl.glDepthMask(true); gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        gl.glDisable(GL2.GL_BLEND); gl.glEnable(GL2.GL_LIGHTING);
        if(deathFlash>0) drawDeathFlash(gl,deathFlash,fboId!=0?FBO_W:vpW,fboId!=0?FBO_H:vpH);
    }

    private void checkCollisions(float[] pp){
        if(deathFlash>0.5f) return;
        for(GhostEntity g:ghosts){
            if(g.isInHouse()) continue;
            float[] gp=g.getPosition();
            float dx=gp[0]-pp[0],dz=gp[2]-pp[2];
            if(dx*dx+dz*dz<0.55f*0.55f){
                if(g.isFrightened()){g.sendToHouse();maze.addBonus(200);sound.play("eatghost");}
                else{deathFlash=1.2f;deaths++;pacman.reset();for(GhostEntity gh:ghosts)gh.reset();return;}
            }
        }
    }

    private void setupGameLights(GL2 gl,float t){
        float[] pp=pacman.getPosition(); float pulse=0.15f*(float)Math.sin(t*6f);
        boolean anyF=false; for(GhostEntity g:ghosts) if(g.isFrightened()){anyF=true;break;}
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_POSITION,new float[]{LX,LY,LZ,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_AMBIENT, new float[]{0.04f,0.04f,0.12f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_DIFFUSE, new float[]{0.25f,0.25f,0.45f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT0,GL2.GL_SPECULAR,new float[]{0.60f,0.60f,0.90f,1f},0);
        float[] pd1=anyF?new float[]{0.2f,0.4f,1.6f,1f}:new float[]{1.8f,1.5f,0f,1f};
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_POSITION,new float[]{pp[0],0.9f,pp[2],1f},0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_AMBIENT, new float[]{0.15f+pulse,0.12f,0f,1f},0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_DIFFUSE, pd1,0);
        gl.glLightfv(GL2.GL_LIGHT1,GL2.GL_SPECULAR,new float[]{1f,1f,0.5f,1f},0);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_CONSTANT_ATTENUATION,0.07f);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_LINEAR_ATTENUATION,0.07f);
        gl.glLightf(GL2.GL_LIGHT1,GL2.GL_QUADRATIC_ATTENUATION,0.015f);
        int li=2;
        for(GhostEntity g:ghosts){
            float[] gp=g.getPosition(),col=g.isFrightened()?new float[]{0.2f,0.2f,1f}:g.getColor();
            gl.glLightfv(GL2.GL_LIGHT0+li,GL2.GL_POSITION,new float[]{gp[0],0.8f,gp[2],1f},0);
            gl.glLightfv(GL2.GL_LIGHT0+li,GL2.GL_DIFFUSE, new float[]{col[0]*1.5f,col[1]*1.5f,col[2]*1.5f,1f},0);
            gl.glLightfv(GL2.GL_LIGHT0+li,GL2.GL_SPECULAR,new float[]{col[0],col[1],col[2],1f},0);
            gl.glLightfv(GL2.GL_LIGHT0+li,GL2.GL_AMBIENT, new float[]{0,0,0,1f},0);
            gl.glLightf(GL2.GL_LIGHT0+li,GL2.GL_CONSTANT_ATTENUATION,0.20f);
            gl.glLightf(GL2.GL_LIGHT0+li,GL2.GL_LINEAR_ATTENUATION,0.14f);
            gl.glLightf(GL2.GL_LIGHT0+li,GL2.GL_QUADRATIC_ATTENUATION,0.035f);
            if(g.isInHouse())gl.glDisable(GL2.GL_LIGHT0+li);else gl.glEnable(GL2.GL_LIGHT0+li);
            li++;
        }
        float[] np=maze.getNearestActivePowerPellet(pp[0],pp[2]);
        if(np!=null){
            float pp2=0.8f+0.5f*(float)Math.sin(t*5f); gl.glEnable(GL2.GL_LIGHT6);
            gl.glLightfv(GL2.GL_LIGHT6,GL2.GL_POSITION,new float[]{np[0],0.3f,np[1],1f},0);
            gl.glLightfv(GL2.GL_LIGHT6,GL2.GL_DIFFUSE, new float[]{pp2*.6f,pp2*.6f,pp2*1.6f,1f},0);
            gl.glLightfv(GL2.GL_LIGHT6,GL2.GL_AMBIENT, new float[]{0,0,0.06f*pp2,1f},0);
            gl.glLightf(GL2.GL_LIGHT6,GL2.GL_CONSTANT_ATTENUATION,0.10f);
            gl.glLightf(GL2.GL_LIGHT6,GL2.GL_LINEAR_ATTENUATION,0.10f);
            gl.glLightf(GL2.GL_LIGHT6,GL2.GL_QUADRATIC_ATTENUATION,0.022f);
        }else gl.glDisable(GL2.GL_LIGHT6);
    }

    private void renderShadows(GL2 gl,float[] pp){
        gl.glDisable(GL2.GL_LIGHTING);
        gl.glEnable(GL2.GL_BLEND); gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        gl.glDepthMask(false);
        gl.glColor4f(0,0,0,0.65f); cShadow(gl,pp[0],pp[2],0.45f,0.30f);
        for(GhostEntity g:ghosts){if(g.isInHouse())continue;float[]gp=g.getPosition();gl.glColor4f(0,0,0,0.55f);cShadow(gl,gp[0],gp[2],0.42f,0.30f);}
        gl.glDepthMask(true);
        float[] sm={LY,0f,0f,0f,-LX,0f,-LZ,-1f,0f,0f,LY,0f,0f,0f,0f,LY};
        gl.glDisable(GL2.GL_DEPTH_TEST); gl.glColor4f(0,0,0,0.70f);
        gl.glPushMatrix(); gl.glMultMatrixf(sm,0); gl.glTranslatef(0,.03f,0);
        gl.glPushMatrix(); gl.glTranslatef(pp[0],pp[1],pp[2]); gl.glScalef(1,.01f,1); glut.glutSolidSphere(0.46f,20,10); gl.glPopMatrix();
        for(GhostEntity g:ghosts){if(g.isInHouse())continue;float[]gp=g.getPosition();gl.glPushMatrix();gl.glTranslatef(gp[0],gp[1],gp[2]);gl.glScalef(1,.01f,1);glut.glutSolidSphere(0.42f,16,8);gl.glPopMatrix();}
        gl.glPopMatrix();
        gl.glEnable(GL2.GL_DEPTH_TEST); gl.glDisable(GL2.GL_BLEND); gl.glEnable(GL2.GL_LIGHTING);
    }
    private void cShadow(GL2 gl,float cx,float cz,float rx,float rz){
        final int S=20; gl.glBegin(GL2.GL_TRIANGLE_FAN); gl.glVertex3f(cx,.005f,cz);
        for(int i=0;i<=S;i++){double a=2*Math.PI*i/S;gl.glVertex3f(cx+(float)(rx*Math.cos(a)),.005f,cz+(float)(rz*Math.sin(a)));}gl.glEnd();
    }
    private void drawFloor(GL2 gl){
        gl.glDisable(GL2.GL_LIGHTING);
        for(int x=0;x<28;x++) for(int z=0;z<31;z++){
            if(!maze.isWall(x,z)){
                if((x+z)%2==0)gl.glColor3f(.030f,.030f,.070f);else gl.glColor3f(.020f,.020f,.050f);
                gl.glBegin(GL2.GL_QUADS);gl.glNormal3f(0,1,0);
                gl.glVertex3f(x,0,z);gl.glVertex3f(x+1,0,z);gl.glVertex3f(x+1,0,z+1);gl.glVertex3f(x,0,z+1);gl.glEnd();
            }
        }
        gl.glEnable(GL2.GL_LIGHTING);
    }
    private void drawDeathFlash(GL2 gl,float rem,int w,int h){
        float a=Math.min(1f,rem*.6f);
        gl.glDisable(GL2.GL_LIGHTING);gl.glDisable(GL2.GL_DEPTH_TEST);gl.glDisable(GL2.GL_FOG);
        gl.glEnable(GL2.GL_BLEND);gl.glBlendFunc(GL2.GL_SRC_ALPHA,GL2.GL_ONE_MINUS_SRC_ALPHA);
        gl.glMatrixMode(GL2.GL_PROJECTION);gl.glPushMatrix();gl.glLoadIdentity();gl.glOrtho(0,w,0,h,-1,1);
        gl.glMatrixMode(GL2.GL_MODELVIEW);gl.glPushMatrix();gl.glLoadIdentity();
        gl.glColor4f(.9f,0,0,a*.35f);
        gl.glBegin(GL2.GL_QUADS);gl.glVertex2i(0,0);gl.glVertex2i(w,0);gl.glVertex2i(w,h);gl.glVertex2i(0,h);gl.glEnd();
        gl.glColor4f(1,1,1,a);gl.glRasterPos2i(w/2-80,h/2);
        for(char c:"PACMAN ATRAPADO!".toCharArray()) glut.glutBitmapCharacter(GLUT.BITMAP_TIMES_ROMAN_24,c);
        gl.glMatrixMode(GL2.GL_PROJECTION);gl.glPopMatrix();gl.glMatrixMode(GL2.GL_MODELVIEW);gl.glPopMatrix();
        gl.glDisable(GL2.GL_BLEND);gl.glEnable(GL2.GL_FOG);gl.glEnable(GL2.GL_DEPTH_TEST);gl.glEnable(GL2.GL_LIGHTING);
    }

    // ── HUD ───────────────────────────────────────────────────────────
    private void renderHUD(GL2 gl,boolean frightened){
        gl.glDisable(GL2.GL_LIGHTING);gl.glDisable(GL2.GL_DEPTH_TEST);gl.glDisable(GL2.GL_FOG);
        gl.glMatrixMode(GL2.GL_PROJECTION);gl.glPushMatrix();gl.glLoadIdentity();
        gl.glOrtho(0,vpW,0,vpH,-1,1);
        gl.glMatrixMode(GL2.GL_MODELVIEW);gl.glPushMatrix();gl.glLoadIdentity();
        gl.glColor3f(1f,1f,0f); bmp(gl,"SCORE: "+score,18,vpH-28);
        gl.glColor3f(1f,.35f,.35f); bmp(gl,"MUERTES: "+deaths,18,vpH-52);
        if(frightened){gl.glColor3f(.5f,.5f,1f);bmp(gl,"FRIGHTENED!",18,vpH-76);}
        if(sound.isMuted()){gl.glColor3f(.9f,.9f,.4f);bmp(gl,"[M]MUTE",vpW-90,vpH-28);}
        // Indicador de modo
        if(fullGameView){
            gl.glColor3f(0.4f,1f,0.4f);
            bmp(gl,"[F] Volver a sala",vpW-230,vpH-28);
        } else {
            gl.glColor3f(0.8f,0.8f,0.3f);
            bmp(gl,"[F] Pantalla completa  Z/X=Zoom",vpW-380,vpH-28);
        }
        if(!fullGameView){
            gl.glColor3f(.40f,.40f,.50f);
            bmp(gl,"WASD=Cam  QE=Zoom juego  Z/X=Zoom sala  Flechas=Mover  P=Reset  M=Mute",18,10);
        }
        gl.glMatrixMode(GL2.GL_PROJECTION);gl.glPopMatrix();
        gl.glMatrixMode(GL2.GL_MODELVIEW);gl.glPopMatrix();
        gl.glEnable(GL2.GL_DEPTH_TEST);gl.glEnable(GL2.GL_LIGHTING);gl.glEnable(GL2.GL_FOG);
    }
    private void bmp(GL2 gl,String s,int x,int y){
        gl.glRasterPos2i(x,y);
        for(char c:s.toCharArray()) glut.glutBitmapCharacter(GLUT.BITMAP_HELVETICA_18,c);
    }

    // ── Helpers geometría y material ─────────────────────────────────
    private void box(GL2 gl,float x0,float y0,float z0,float x1,float y1,float z1){
        gl.glBegin(GL2.GL_QUADS);
        gl.glNormal3f(0,0,1); gl.glVertex3f(x0,y0,z1);gl.glVertex3f(x1,y0,z1);gl.glVertex3f(x1,y1,z1);gl.glVertex3f(x0,y1,z1);
        gl.glNormal3f(0,0,-1);gl.glVertex3f(x1,y0,z0);gl.glVertex3f(x0,y0,z0);gl.glVertex3f(x0,y1,z0);gl.glVertex3f(x1,y1,z0);
        gl.glNormal3f(-1,0,0);gl.glVertex3f(x0,y0,z0);gl.glVertex3f(x0,y0,z1);gl.glVertex3f(x0,y1,z1);gl.glVertex3f(x0,y1,z0);
        gl.glNormal3f(1,0,0); gl.glVertex3f(x1,y0,z1);gl.glVertex3f(x1,y0,z0);gl.glVertex3f(x1,y1,z0);gl.glVertex3f(x1,y1,z1);
        gl.glNormal3f(0,1,0); gl.glVertex3f(x0,y1,z1);gl.glVertex3f(x1,y1,z1);gl.glVertex3f(x1,y1,z0);gl.glVertex3f(x0,y1,z0);
        gl.glNormal3f(0,-1,0);gl.glVertex3f(x0,y0,z0);gl.glVertex3f(x1,y0,z0);gl.glVertex3f(x1,y0,z1);gl.glVertex3f(x0,y0,z1);
        gl.glEnd();
    }
    private void mCab(GL2 gl,float r,float g,float b,float sh){
        gl.glColor3f(r,g,b);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_AMBIENT,  new float[]{r*.25f,g*.25f,b*.25f,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE,  new float[]{r,g,b,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_SPECULAR, new float[]{Math.min(1,r*.7f+.3f),Math.min(1,g*.7f+.3f),Math.min(1,b*.7f+.3f),1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION, new float[]{0,0,0,1},0);
        gl.glMaterialf (GL2.GL_FRONT_AND_BACK,GL2.GL_SHININESS,sh);
    }
    private void matBtn(GL2 gl,float r,float g,float b){
        gl.glColor3f(r,g,b);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_AMBIENT,  new float[]{r*.2f,g*.2f,b*.2f,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_DIFFUSE,  new float[]{r,g,b,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_SPECULAR, new float[]{1,1,1,1},0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK,GL2.GL_EMISSION, new float[]{r*.3f,g*.3f,b*.3f,1},0);
        gl.glMaterialf (GL2.GL_FRONT_AND_BACK,GL2.GL_SHININESS,128f);
    }

    // ─────────────────────────────────────────────────────────────────
    @Override public void reshape(GLAutoDrawable d,int x,int y,int w,int h){
        if(h==0)h=1; vpW=w; vpH=h; d.getGL().getGL2().glViewport(0,0,w,h);
    }
    @Override public void dispose(GLAutoDrawable d){
        GL2 gl=d.getGL().getGL2();
        if(fboId!=0){int[]i={fboId};gl.glDeleteFramebuffers(1,i,0);}
        if(gameTexId!=0){int[]i={gameTexId};gl.glDeleteTextures(1,i,0);}
        if(depthRbId!=0){int[]i={depthRbId};gl.glDeleteRenderbuffers(1,i,0);}
        sound.close();
    }
    @Override public void keyPressed(KeyEvent e){
        switch(e.getKeyCode()){
            case KeyEvent.VK_LEFT:  pacman.setDirection(-1,0); break;
            case KeyEvent.VK_RIGHT: pacman.setDirection(1,0);  break;
            case KeyEvent.VK_UP:    pacman.setDirection(0,-1); break;
            case KeyEvent.VK_DOWN:  pacman.setDirection(0,1);  break;
            case KeyEvent.VK_A: camYaw-=4f; break;
            case KeyEvent.VK_D: camYaw+=4f; break;
            case KeyEvent.VK_W: camPitch=Math.min(89f,camPitch+4f); break;
            case KeyEvent.VK_S: camPitch=Math.max(5f,camPitch-4f);  break;
            case KeyEvent.VK_Q: camDist=Math.min(55f,camDist+1.5f); break;
            case KeyEvent.VK_E: camDist=Math.max(8f,camDist-1.5f);  break;
            case KeyEvent.VK_R: camYaw=0;camPitch=55f;camDist=26f;  break;
            case KeyEvent.VK_Z: cabZoom=Math.max(0.12f,cabZoom-0.08f); break;
            case KeyEvent.VK_X: cabZoom=Math.min(3.00f,cabZoom+0.08f); break;
            case KeyEvent.VK_F: fullGameView=!fullGameView; break;
            case KeyEvent.VK_P:
                pacman.reset();for(GhostEntity g:ghosts)g.reset();
                maze.reset();score=0;deaths=0;deathFlash=0;
                deathSoundPlayed=false;sound.loopMusic("siren"); break;
            case KeyEvent.VK_M: sound.setMuted(!sound.isMuted()); break;
        }
    }
    @Override public void keyReleased(KeyEvent e){}
    @Override public void keyTyped(KeyEvent e){}
}
