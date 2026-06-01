package pacman3d;

import com.jogamp.opengl.*;
import com.jogamp.opengl.util.gl2.GLUT;
import java.util.ArrayList;
import java.util.List;

/**
 * GhostEntity – fantasma 3D clásico con MEJORAS VISUALES:
 *
 *  BILLBOARD HACIA LA CÁMARA (nuevo):
 *    El fantasma se rota automáticamente para que su cara (ojos)
 *    siempre apunte a la cámara.  Como el cuerpo es rotacionalmente
 *    simétrico (esfera+cilindro+falda) el billboard no afecta el
 *    silueta general, sólo coloca los ojos hacia el observador.
 *    Resultado: ojos visibles desde CUALQUIER ángulo de cámara.
 *
 *  OJOS MÁS ALTOS EN EL DOMO (nuevo):
 *    Los ojos se posicionan a 45° desde el eje superior del domo,
 *    no en el ecuador.  Así son visibles también cuando el camera
 *    está alto y mirando hacia abajo en ángulo.
 *
 *  FALDA MÁS ANCHA (nuevo):
 *    La falda extiende ligeramente fuera del radio del cuerpo, así
 *    el anillo ondulante es visible desde vista cenital.
 *
 *  TÚNEL LATERAL (nuevo):
 *    Igual que PacMan, los fantasmas que cruzan el borde X en la
 *    fila del túnel (z=14) aparecen por el otro lado.
 */
public class GhostEntity {

    // ── Visual ────────────────────────────────────────────────────────
    private final float r, g, b;
    private final float bobOffset;

    private static final float BODY_R     = 0.38f;
    private static final float BODY_H     = 0.35f;
    private static final float SKIRT_DROP = 0.20f;

    // ── Posición ──────────────────────────────────────────────────────
    private float posX, posZ;
    private final float startX, startZ;

    // ── Movimiento ────────────────────────────────────────────────────
    private final int   aiMode;
    private final float exitDelay;
    private float speed;
    private final float baseSpeed;
    private int   dirX = 0, dirZ = 0;
    private float targetX, targetZ;

    private enum Phase { IN_HOUSE, EXIT_X, EXIT_Z, ROAMING }
    private Phase phase = Phase.IN_HOUSE;
    private float phaseTimer = 0f;
    private float lastT = -1f;

    // ── Asustado ──────────────────────────────────────────────────────
    private boolean frightened      = false;
    private float   frightenedTimer = 0f;
    private static final float FRIGHT_TOTAL = 8.0f;
    private static final float FRIGHT_FLASH = 2.0f;

    // ──────────────────────────────────────────────────────────────────
    public GhostEntity(float startX, float startZ,
                       float r, float g, float b,
                       String name, int aiMode,
                       float exitDelay, float speed) {
        this.startX = startX; this.startZ = startZ;
        this.posX = startX;   this.posZ = startZ;
        this.r=r; this.g=g; this.b=b;
        this.aiMode = aiMode;
        this.exitDelay = exitDelay;
        this.speed = speed;
        this.baseSpeed = speed;
        this.bobOffset = (float)(Math.random() * Math.PI * 2);
        this.targetX = startX; this.targetZ = startZ;
    }

    public float[] getPosition() { return new float[]{posX, 0.55f, posZ}; }
    public float[] getColor()    { return new float[]{r, g, b}; }
    public boolean isFrightened(){ return frightened; }
    public boolean isInHouse()   { return phase == Phase.IN_HOUSE; }

    public void setFrightened() {
        frightened      = true;
        frightenedTimer = FRIGHT_TOTAL;
        speed = baseSpeed * 0.55f;
    }

    public void reset() {
        posX = startX; posZ = startZ;
        targetX = startX; targetZ = startZ;
        dirX = 0; dirZ = 0;
        phase = Phase.IN_HOUSE;
        phaseTimer = 0f;
        lastT = -1f;
        frightened = false;
        speed = baseSpeed;
    }

    public void sendToHouse() {
        posX = startX; posZ = startZ;
        targetX = startX; targetZ = startZ;
        dirX = 0; dirZ = 0;
        phase = Phase.IN_HOUSE;
        phaseTimer = Math.max(0f, exitDelay - 1.5f);
        frightened = false;
        speed = baseSpeed;
    }

    // ═════════════════════════════════════════════════════════════════
    public void update(float t, Maze maze, float pacX, float pacZ,
                       int pacDirX, int pacDirZ) {
        if (lastT < 0f) { lastT = t; return; }
        float dt = Math.min(t - lastT, 0.05f);
        lastT = t;
        phaseTimer += dt;

        if (frightened) {
            frightenedTimer -= dt;
            if (frightenedTimer <= 0) {
                frightened = false;
                speed = baseSpeed;
            }
        }

        switch (phase) {
            case IN_HOUSE:
                if (phaseTimer >= exitDelay) {
                    phase = Phase.EXIT_X;
                    targetX = 14.5f; targetZ = posZ;
                }
                break;
            case EXIT_X:
                if (moveToward(targetX, targetZ, baseSpeed*2.5f, dt)) {
                    phase = Phase.EXIT_Z;
                    targetX = 14.5f; targetZ = 11.5f;
                }
                break;
            case EXIT_Z:
                if (moveToward(targetX, targetZ, baseSpeed*2.5f, dt)) {
                    phase = Phase.ROAMING;
                    posX = 14.5f; posZ = 11.5f;
                    dirX = -1; dirZ = 0;
                    pickNextTarget(maze, pacX, pacZ, pacDirX, pacDirZ);
                }
                break;
            case ROAMING:
                updateRoaming(dt, maze, pacX, pacZ, pacDirX, pacDirZ);
                break;
        }
    }

    private boolean moveToward(float tx, float tz, float spd, float dt) {
        float dx = tx-posX, dz = tz-posZ;
        float dist = (float)Math.sqrt(dx*dx + dz*dz);
        float step = spd * dt;
        if (step >= dist) { posX = tx; posZ = tz; return true; }
        posX += dx/dist*step; posZ += dz/dist*step;
        return false;
    }

    /**
     * Movimiento tile-a-tile con WARP DE TÚNEL.
     *
     * Si el fantasma cruza el borde X en la fila del túnel (z≈14.5),
     * tanto posX como targetX se desplazan ±28 unidades para mantener
     * el movimiento continuo en el otro lado del laberinto.
     */
    private void updateRoaming(float dt, Maze maze,
                                float pacX, float pacZ, int pdx, int pdz) {
        float dx = targetX-posX, dz = targetZ-posZ;
        float dist = (float)Math.sqrt(dx*dx + dz*dz);
        float step = speed * dt;

        if (step >= dist) {
            // Llegó al centro del tile destino
            posX = targetX; posZ = targetZ;

            // Warp al llegar (por si el target estaba fuera de límites)
            if (Math.abs(posZ - 14.5f) < 0.5f) {
                if (posX <  0f)  posX += 28f;
                if (posX > 28f)  posX -= 28f;
            }
            pickNextTarget(maze, pacX, pacZ, pdx, pdz);
        } else {
            posX += dx/dist*step;
            posZ += dz/dist*step;

            // Warp DURANTE el movimiento (al cruzar el borde X en túnel)
            if (Math.abs(posZ - 14.5f) < 0.5f) {
                if (posX < -0.4f) {
                    posX += 28f;
                    targetX += 28f;
                } else if (posX > 28.4f) {
                    posX -= 28f;
                    targetX -= 28f;
                }
            }
        }
    }

    private void pickNextTarget(Maze maze, float pacX, float pacZ,
                                 int pacDirX, int pacDirZ) {
        int cx = (int) Math.floor(posX);
        int cz = (int) Math.floor(posZ);

        int effAI = frightened ? 3 : aiMode;
        float goalX, goalZ;
        if      (effAI == 0) { goalX=pacX; goalZ=pacZ; }
        else if (effAI == 1) { goalX=pacX+pacDirX*3f; goalZ=pacZ+pacDirZ*3f; }
        else                 { goalX=(float)(Math.random()*28); goalZ=(float)(Math.random()*31); }

        int[][] dirs = {{1,0},{-1,0},{0,1},{0,-1}};
        List<int[]> valid = new ArrayList<>();
        for (int[] d : dirs) {
            if (d[0]==-dirX && d[1]==-dirZ) continue;
            if (!maze.isWall(cx+d[0], cz+d[1])) valid.add(d);
        }
        if (valid.isEmpty()) {
            dirX=-dirX; dirZ=-dirZ;
            targetX=cx+dirX+0.5f; targetZ=cz+dirZ+0.5f;
            return;
        }

        int[] chosen;
        if (effAI == 2 || effAI == 3) {
            chosen = valid.get((int)(Math.random()*valid.size()));
        } else {
            chosen = valid.get(0);
            float best = Float.MAX_VALUE;
            for (int[] d : valid) {
                float tx=cx+d[0]+0.5f, tz=cz+d[1]+0.5f;
                float dist=(tx-goalX)*(tx-goalX)+(tz-goalZ)*(tz-goalZ);
                if (dist < best) { best=dist; chosen=d; }
            }
        }
        dirX=chosen[0]; dirZ=chosen[1];
        targetX=cx+dirX+0.5f; targetZ=cz+dirZ+0.5f;
    }

    // ═════════════════════════════════════════════════════════════════
    //  RENDER con billboard hacia la cámara
    // ═════════════════════════════════════════════════════════════════

    /**
     * Renderiza el fantasma. cameraPos[] se usa para calcular el ángulo
     * de billboard: el fantasma rota sobre Y para que su +Z (dirección
     * de los ojos) apunte hacia la cámara.
     */
    public void render(GL2 gl, GLUT glut, float t, float[] cameraPos) {

        // Color según estado (normal vs asustado)
        float cr, cg, cb;
        if (frightened) {
            if (frightenedTimer > FRIGHT_FLASH) {
                cr=0.10f; cg=0.10f; cb=0.92f;
            } else {
                boolean flash = ((int)(frightenedTimer*5))%2 == 0;
                cr = flash ? 0.95f : 0.10f;
                cg = flash ? 0.95f : 0.10f;
                cb = 0.95f;
            }
        } else { cr=r; cg=g; cb=b; }

        float ep = 0.15f + 0.08f * (float)Math.sin(t*3.5f+bobOffset);
        setMaterial(gl,
            new float[]{cr*.20f, cg*.20f, cb*.20f, 1f},
            new float[]{cr,      cg,      cb,      1f},
            new float[]{0.80f,   0.80f,   0.90f,   1f},
            new float[]{cr*ep,   cg*ep,   cb*ep,   1f}, 64f);
        gl.glColor3f(cr, cg, cb);

        float bob = (phase == Phase.IN_HOUSE)
                    ? 0.06f*(float)Math.sin(t*2.8f+bobOffset) : 0f;

        // ── BILLBOARD: ángulo hacia la cámara en plano XZ ──────────────
        float dx = cameraPos[0] - posX;
        float dz = cameraPos[2] - posZ;
        float billboardAngle = (float) Math.toDegrees(Math.atan2(dx, dz));

        gl.glPushMatrix();
        gl.glTranslatef(posX, 0.55f + bob, posZ);
        gl.glRotatef(billboardAngle, 0, 1, 0);   // ← rota para mirar a cámara

        drawClassicBody(gl);
        drawWavySkirt(gl, t);
        drawBigEyes(gl, glut);

        gl.glPopMatrix();
        resetEmission(gl);
    }

    // ── Cuerpo clásico: hemisferio + cilindro ─────────────────────────
    private void drawClassicBody(GL2 gl) {
        final int SL = 28, ST = 14;

        // Hemisferio superior
        gl.glPushMatrix();
        gl.glTranslatef(0, BODY_H*0.5f, 0);
        for (int i=0; i<ST; i++) {
            double p1 = Math.PI*0.5*(double) i    /ST;
            double p2 = Math.PI*0.5*(double)(i+1) /ST;
            double sP1=Math.sin(p1), cP1=Math.cos(p1);
            double sP2=Math.sin(p2), cP2=Math.cos(p2);
            gl.glBegin(GL2.GL_QUAD_STRIP);
            for (int j=0; j<=SL; j++) {
                double th = 2*Math.PI*j/SL;
                double cT=Math.cos(th), sT=Math.sin(th);
                gl.glNormal3d(sP1*cT, cP1, sP1*sT);
                gl.glVertex3d(BODY_R*sP1*cT, BODY_R*cP1, BODY_R*sP1*sT);
                gl.glNormal3d(sP2*cT, cP2, sP2*sT);
                gl.glVertex3d(BODY_R*sP2*cT, BODY_R*cP2, BODY_R*sP2*sT);
            }
            gl.glEnd();
        }
        gl.glPopMatrix();

        // Cilindro central
        double hh = BODY_H * 0.5;
        gl.glBegin(GL2.GL_QUAD_STRIP);
        for (int i=0; i<=SL; i++) {
            double th = 2*Math.PI*i/SL;
            double cT=Math.cos(th), sT=Math.sin(th);
            gl.glNormal3d(cT, 0, sT);
            gl.glVertex3d(BODY_R*cT,  hh, BODY_R*sT);
            gl.glVertex3d(BODY_R*cT, -hh, BODY_R*sT);
        }
        gl.glEnd();
    }

    // ── Falda ondulante (ligeramente más ancha que el cuerpo) ─────────
    private void drawWavySkirt(GL2 gl, float t) {
        final int BUMPS=4, SEGS=BUMPS*8;
        final float BY = -BODY_H * 0.5f;
        // Radio base ligeramente mayor que el cuerpo
        // → desde vista cenital el anillo de olas es visible
        final float SK_R = BODY_R * 1.04f;

        gl.glBegin(GL2.GL_TRIANGLE_FAN);
        gl.glNormal3f(0,-1,0);
        gl.glVertex3f(0, BY - SKIRT_DROP, 0);
        for (int i=0; i<=SEGS; i++) {
            double th = 2*Math.PI*i/SEGS;
            double wave = 0.06*Math.sin(BUMPS*th + t*5.0 + bobOffset);
            double rad  = SK_R + wave;
            double dropY= SKIRT_DROP*(0.8 + 0.2*Math.sin(BUMPS*th + t*5.0 + bobOffset));
            gl.glNormal3d(Math.cos(th)*0.4, -0.9, Math.sin(th)*0.4);
            gl.glVertex3d(rad*Math.cos(th), BY - dropY, rad*Math.sin(th));
        }
        gl.glEnd();
    }

    // ── Ojos GRANDES ubicados ALTOS sobre el domo (visibles arriba) ───
    /**
     * Posición de los ojos en el domo:
     *   ángulo φ = 45° desde el eje superior (entre el polo y el ecuador)
     *   ojos exactamente sobre la superficie de la esfera:
     *     y_offset (desde centro del domo) = 0.250
     *     z_offset                          = 0.250
     *     x_offset                          = ±0.14
     *     |posición| = √(0.14² + 0.25² + 0.25²) ≈ 0.38 = BODY_R  ✓
     *
     * Con el billboard activo, +Z apunta siempre a la cámara,
     * así que estos ojos quedan permanentemente al frente.
     */
    private void drawBigEyes(GL2 gl, GLUT glut) {
        boolean scared = frightened &&
            (frightenedTimer > FRIGHT_FLASH || ((int)(frightenedTimer*5))%2 == 0);

        // Posición en el domo (45° desde el polo norte)
        float ey = BODY_H*0.5f + 0.250f;   // y absoluta del centro del ojo
        float ez = 0.250f;                  // frente
        float[] xs = {-0.14f, 0.14f};

        for (float ex : xs) {
            // Esclerótica blanca grande
            float wr = 1f, wg = scared ? 0.2f : 1f, wb = scared ? 0.2f : 1f;
            setMaterial(gl,
                new float[]{.3f,.3f,.3f,1}, new float[]{wr,wg,wb,1},
                new float[]{1f,1f,1f,1},    new float[]{0.3f,0.3f,0.3f,1}, 32f);
            gl.glColor3f(wr, wg, wb);
            gl.glPushMatrix();
            gl.glTranslatef(ex, ey, ez);
            glut.glutSolidSphere(0.13f, 16, 16);
            gl.glPopMatrix();

            if (!scared) {
                // Pupila azul (proyectada un poco más hacia adelante)
                setMaterial(gl,
                    new float[]{0,0,.25f,1}, new float[]{0,0,.9f,1},
                    new float[]{.6f,.6f,1f,1}, new float[]{0,0,.4f,1}, 64f);
                gl.glColor3f(0f, 0f, 0.9f);
                gl.glPushMatrix();
                gl.glTranslatef(ex, ey, ez + 0.07f);
                glut.glutSolidSphere(0.075f, 12, 12);
                gl.glPopMatrix();
            }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────
    private void setMaterial(GL2 gl, float[]a, float[]d, float[]s, float[]e, float sh) {
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK, GL2.GL_AMBIENT,   a, 0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK, GL2.GL_DIFFUSE,   d, 0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK, GL2.GL_SPECULAR,  s, 0);
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK, GL2.GL_EMISSION,  e, 0);
        gl.glMaterialf (GL2.GL_FRONT_AND_BACK, GL2.GL_SHININESS, sh);
    }
    private void resetEmission(GL2 gl) {
        gl.glMaterialfv(GL2.GL_FRONT_AND_BACK, GL2.GL_EMISSION,
                        new float[]{0,0,0,1}, 0);
    }
}
