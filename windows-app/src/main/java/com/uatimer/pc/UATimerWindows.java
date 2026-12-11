package com.uatimer.pc;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Random;

public final class UATimerWindows {
    private static final Color BG = new Color(8, 13, 22);
    private static final Color PANEL = new Color(17, 25, 38);
    private static final Color ACCENT = new Color(75, 224, 193);
    private final JFrame frame = new JFrame("UA Timer V3.0 — PC Edition");
    private final JLabel clock = new JLabel("0.000", SwingConstants.CENTER);
    private final JLabel status = new JLabel("READY", SwingConstants.CENTER);
    private final JLabel scrambleLabel = new JLabel("", SwingConstants.CENTER);
    private final JLabel hint = new JLabel("Tap Start Solve, then hold and release SPACE to start; press SPACE again to stop.", SwingConstants.CENTER);
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();
    private final JList<String> history = new JList<>(historyModel);
    private final javax.swing.Timer ticker;
    private final Random random = new Random();
    private final ArrayList<Long> times = new ArrayList<>();
    private int state = 0; // 0 waiting, 1 inspection, 2 ready, 3 running, 4 stopped
    private boolean spaceHeld;
    private long inspectionStart, solveStart, elapsed;
    private String scramble = "";

    private UATimerWindows() {
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(900, 600));
        frame.setSize(1120, 720);
        frame.getContentPane().setBackground(BG);
        frame.setLayout(new BorderLayout(16, 16));

        JLabel title = new JLabel("UA TIMER  ·  PC EDITION", SwingConstants.LEFT);
        title.setForeground(ACCENT); title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setBorder(new EmptyBorder(22, 26, 8, 26));
        frame.add(title, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridBagLayout());
        center.setBackground(BG);
        JPanel card = new JPanel();
        card.setBackground(PANEL); card.setBorder(new EmptyBorder(24, 32, 24, 32));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        clock.setAlignmentX(Component.CENTER_ALIGNMENT);
        clock.setForeground(Color.WHITE); clock.setFont(new Font("Segoe UI", Font.BOLD, 88));
        status.setAlignmentX(Component.CENTER_ALIGNMENT);
        status.setForeground(ACCENT); status.setFont(new Font("Segoe UI", Font.BOLD, 17));
        scrambleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        scrambleLabel.setForeground(Color.WHITE); scrambleLabel.setFont(new Font("Consolas", Font.BOLD, 20));
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        hint.setForeground(new Color(151,166,184)); hint.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        JButton start = button("Start Solve", () -> beginInspection());
        JButton next = button("New Scramble", () -> newScramble());
        JButton reset = button("Reset Results", () -> { times.clear(); historyModel.clear(); updateStatus(); });
        card.add(status); card.add(Box.createVerticalStrut(14)); card.add(clock);
        card.add(Box.createVerticalStrut(20)); card.add(scrambleLabel);
        card.add(Box.createVerticalStrut(18)); card.add(start);
        card.add(Box.createVerticalStrut(10)); card.add(next);
        card.add(Box.createVerticalStrut(10)); card.add(reset);
        card.add(Box.createVerticalStrut(18)); card.add(hint);
        JTabbedPane desktopTabs = new JTabbedPane();
        desktopTabs.addTab("Timer", card);
        desktopTabs.addTab("CFOP Algorithms", new AlgorithmLibraryPanel());
        desktopTabs.setBackground(BG);
        desktopTabs.setForeground(Color.WHITE);
        center.add(desktopTabs);
        frame.add(center, BorderLayout.CENTER);

        history.setBackground(PANEL); history.setForeground(Color.WHITE);
        history.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        JScrollPane historyPane = new JScrollPane(history);
        historyPane.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(45,60,78)), "Solve history"));
        historyPane.setPreferredSize(new Dimension(250, 0));
        frame.add(historyPane, BorderLayout.EAST);

        bindSpacebar();
        ticker = new javax.swing.Timer(10, e -> refreshClock());
        ticker.start();
        newScramble();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        frame.getRootPane().setFocusable(true);
        frame.getRootPane().requestFocusInWindow();
    }

    private JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.setAlignmentX(Component.CENTER_ALIGNMENT);
        b.setMaximumSize(new Dimension(300, 48));
        b.setBackground(new Color(23,34,50)); b.setForeground(Color.WHITE);
        b.setFocusPainted(false); b.setFont(new Font("Segoe UI", Font.BOLD, 15));
        b.addActionListener(e -> action.run());
        return b;
    }

    private final KeyEventDispatcher spaceDispatcher = event -> {
        if (event.getKeyCode() != KeyEvent.VK_SPACE) return false;
        if (event.getID() == KeyEvent.KEY_PRESSED) {
            if (!spaceHeld) {
                spaceHeld = true;
                triggerDown();
            }
            return true;
        }
        if (event.getID() == KeyEvent.KEY_RELEASED) {
            if (spaceHeld) {
                spaceHeld = false;
                triggerUp();
            }
            return true;
        }
        return true;
    };

    private void bindSpacebar() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(spaceDispatcher);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager()
                        .removeKeyEventDispatcher(spaceDispatcher);
            }
        });
    }

    private void triggerDown() {
        if (state == 3) { stopSolve(); return; }
        if (state == 1) { state = 2; updateStatus(); }
    }
    private void triggerUp() { if (state == 2) startSolve(); }

    private void beginInspection() {
        if (state == 3 || state == 1 || state == 2) return;
        inspectionStart = System.nanoTime();
        state = 1; updateStatus();
    }
    private void startSolve() {
        if (state != 1 && state != 2) return;
        solveStart = System.nanoTime(); state = 3; updateStatus();
    }
    private void stopSolve() {
        elapsed = (System.nanoTime() - solveStart) / 1_000_000L;
        times.add(0, elapsed);
        historyModel.add(0, String.format("%.3f s", elapsed / 1000.0));
        state = 4; updateStatus();
    }
    private void newScramble() {
        if (state == 3) return;
        String[] faces = {"R","L","U","D","F","B"}, suffix = {"","'","2"};
        StringBuilder b = new StringBuilder();
        String prev = "";
        for (int i=0;i<20;i++) {
            String face;
            do { face = faces[random.nextInt(faces.length)]; } while (face.equals(prev));
            prev = face;
            if (i>0) b.append(' ');
            b.append(face).append(suffix[random.nextInt(suffix.length)]);
        }
        scramble = b.toString(); scrambleLabel.setText("<html><div style='text-align:center;width:600px'>" + scramble + "</div></html>");
        state = 0; elapsed = 0; updateStatus();
    }
    private void refreshClock() {
        if (state == 3) clock.setText(String.format("%.3f", (System.nanoTime()-solveStart)/1_000_000_000.0));
        else if (state == 1) clock.setText(String.format("%.0f", Math.max(0, 15-(System.nanoTime()-inspectionStart)/1_000_000_000.0)));
        else if (state == 4) clock.setText(String.format("%.3f", elapsed/1000.0));
        else clock.setText("0.000");
    }
    private void updateStatus() {
        String[] labels = {"WAITING", "INSPECTION", "READY — RELEASE SPACE TO START", "RUNNING — PRESS SPACE TO STOP", "STOPPED"};
        status.setText(labels[state]);
        hint.setText(state == 0 ? "Press Start Solve, then use SPACE as your trigger pad." :
                "Hold SPACE to arm; release to start. Press SPACE again to stop.");
        refreshClock();
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(UATimerWindows::new);
    }
}
