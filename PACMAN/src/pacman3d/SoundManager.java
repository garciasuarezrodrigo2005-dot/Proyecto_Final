package pacman3d;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * SoundManager – gestor de audio basado en javax.sound.sampled.
 *
 *  Sólo formato WAV (PCM, 16-bit, 22050 / 44100 Hz).
 *  Los archivos se cargan desde el classpath: /sounds/<archivo>.wav
 *
 *  Si un archivo no existe el SoundManager NO crashea: ignora ese
 *  sonido y continúa.  De esta forma el juego sigue funcionando
 *  aunque falte algún WAV.
 *
 *  Uso:
 *    SoundManager sm = new SoundManager();
 *    sm.load("siren",     "/sounds/pacman_siren.wav");
 *    sm.load("chomp",     "/sounds/pacman_chomp.wav");
 *    sm.loopMusic("siren");       // música de fondo
 *    sm.play("chomp");            // efecto puntual
 *    sm.setVolume("siren", -8f);  // -8 dB (más bajito)
 *    sm.setMuted(true);           // silenciar todo
 */
public class SoundManager {

    private final Map<String, Clip> clips = new HashMap<>();
    private Clip currentMusic = null;
    private boolean muted     = false;

    // ── Carga ─────────────────────────────────────────────────────────
    /**
     * Carga un WAV desde el classpath.  resourcePath debe empezar con "/"
     * y apuntar a un archivo dentro del JAR / src.
     */
    public void load(String name, String resourcePath) {
        try {
            InputStream raw = getClass().getResourceAsStream(resourcePath);
            if (raw == null) {
                System.err.println("[Sound] NO encontrado: " + resourcePath
                                   + "  (el juego seguirá sin este sonido)");
                return;
            }
            // BufferedInputStream necesario para que AudioSystem pueda hacer mark/reset
            BufferedInputStream in = new BufferedInputStream(raw);
            AudioInputStream ais = AudioSystem.getAudioInputStream(in);
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            clips.put(name, clip);
            System.out.println("[Sound] Cargado: " + name + "  (" + resourcePath + ")");
        } catch (UnsupportedAudioFileException e) {
            System.err.println("[Sound] Formato no soportado: " + resourcePath
                               + ".  Usa WAV PCM 16-bit, 22050/44100 Hz.");
        } catch (Exception e) {
            System.err.println("[Sound] Error cargando " + name + ": " + e.getMessage());
        }
    }

    // ── Reproducción puntual ──────────────────────────────────────────
    /** Reproduce un sonido una vez (desde el inicio). */
    public void play(String name) {
        if (muted) return;
        Clip clip = clips.get(name);
        if (clip == null) return;
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    // ── Música en loop ────────────────────────────────────────────────
    /**
     * Reproduce un clip en loop infinito como música de fondo.
     * Si ya había otra música sonando la detiene primero.
     * Si pides el mismo clip que ya está sonando, no hace nada.
     */
    public void loopMusic(String name) {
        Clip clip = clips.get(name);
        if (clip == null) return;
        if (currentMusic == clip && clip.isRunning()) return;
        if (currentMusic != null) currentMusic.stop();
        if (!muted) {
            clip.setFramePosition(0);
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        }
        currentMusic = clip;
    }

    public void stopMusic() {
        if (currentMusic != null) {
            currentMusic.stop();
            currentMusic = null;
        }
    }

    // ── Volumen y mute ────────────────────────────────────────────────
    /** Ajusta el volumen de un clip en decibelios (negativo = más bajito). */
    public void setVolume(String name, float db) {
        Clip clip = clips.get(name);
        if (clip == null) return;
        try {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float min = gain.getMinimum(), max = gain.getMaximum();
            gain.setValue(Math.max(min, Math.min(max, db)));
        } catch (Exception ignored) {}
    }

    public void setMuted(boolean m) {
        muted = m;
        if (muted) {
            for (Clip c : clips.values()) c.stop();
        } else if (currentMusic != null) {
            currentMusic.setFramePosition(0);
            currentMusic.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public boolean isMuted() { return muted; }

    // ── Limpieza ──────────────────────────────────────────────────────
    public void close() {
        for (Clip c : clips.values()) {
            c.stop();
            c.close();
        }
        clips.clear();
        currentMusic = null;
    }
}
