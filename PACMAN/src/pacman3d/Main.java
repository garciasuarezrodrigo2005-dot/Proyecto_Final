package pacman3d;

import com.jogamp.opengl.*;
import com.jogamp.opengl.awt.GLCanvas;
import com.jogamp.opengl.util.FPSAnimator;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class Main {
    public static void main(String[] args) {
        System.setProperty("sun.awt.noerasebackground", "true");
        SwingUtilities.invokeLater(() -> {
            GLProfile profile;
            try { profile = GLProfile.get(GLProfile.GL2); }
            catch (GLException e) { profile = GLProfile.getDefault(); }

            GLCapabilities caps = new GLCapabilities(profile);
            caps.setDoubleBuffered(true);
            caps.setHardwareAccelerated(true);
            caps.setDepthBits(24);
            caps.setStencilBits(0);
            caps.setAlphaBits(0);
            caps.setAccumRedBits(0); caps.setAccumGreenBits(0);
            caps.setAccumBlueBits(0); caps.setAccumAlphaBits(0);
            caps.setSampleBuffers(false);

            GLCanvas canvas = new GLCanvas(caps);
            GameRenderer renderer = new GameRenderer();
            canvas.addGLEventListener(renderer);
            canvas.addKeyListener(renderer);
            canvas.setFocusable(true);
            canvas.setIgnoreRepaint(true);

            JFrame frame = new JFrame("PacMan 3D  –  OpenGL / JOGL");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setPreferredSize(new Dimension(1280, 720));
            frame.getContentPane().setBackground(Color.BLACK);
            frame.getContentPane().add(canvas, BorderLayout.CENTER);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            canvas.requestFocusInWindow();

            FPSAnimator animator = new FPSAnimator(canvas, 60, true);
            animator.start();

            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent e) {
                    new Thread(() -> { animator.stop(); System.exit(0); }).start();
                }
            });
        });
    }
}
