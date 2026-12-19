package ui.connected;

import api.BackendHealth;
import api.HotelApi;
import javax.swing.*;
import java.awt.*;
import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Staff login and mandatory/optional password change screens. */
final class StaffAccessView {
    private final ConnectedWorkspace workspace;

    StaffAccessView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    private record DemoLoginBundle(HotelApi.Identity identity, HotelApi.SampleRecords samples) {}

    void loginView() {
        loginView(null);
    }

    void loginView(String notice) {
        workspace.api.logout();
        workspace.clearSessionState();
        workspace.clearBody();
        workspace.logout.setVisible(false);
        workspace.logout.setText("Sign out");
        workspace.logout.setToolTipText(null);
        workspace.refresh.setVisible(false);
        workspace.collapse.setVisible(false);
        workspace.accountLabel.setText("");
        workspace.accountLabel.setToolTipText(null);
        workspace.title.setText("Grand Azure | Staff access");
        boolean hasNotice = notice != null && !notice.isBlank();
        workspace.status.setText(hasNotice ? notice : "Sign in to continue.");

        JTextField username = new JTextField(24);
        JPasswordField password = new JPasswordField(24);
        JCheckBox show = new JCheckBox("Show password");
        char echo = password.getEchoChar();
        show.addActionListener(e -> password.setEchoChar(show.isSelected() ? (char) 0 : echo));
        JButton signIn = new JButton("Sign in");
        primary(signIn);

        JButton tryAdminDemo = new JButton("Try Admin Demo");
        tryAdminDemo.setToolTipText("Start a temporary interactive Admin demo workspace (no credentials required)");
        tryAdminDemo.getAccessibleContext().setAccessibleName("Try Admin Demo");
        JButton tryStaffDemo = new JButton("Try Staff Demo");
        tryStaffDemo.setToolTipText("Start a temporary interactive Staff demo workspace (no credentials required)");
        tryStaffDemo.getAccessibleContext().setAccessibleName("Try Staff Demo");

        JTextArea noticeBox = new JTextArea();
        noticeBox.setEditable(false);
        noticeBox.setFocusable(false);
        noticeBox.setLineWrap(true);
        noticeBox.setWrapStyleWord(true);
        noticeBox.setOpaque(false);
        noticeBox.setFont(UIManager.getFont("Label.font"));
        JPanel noticePanel = new JPanel(new BorderLayout());
        surface(noticePanel, 8);
        noticePanel.add(noticeBox, BorderLayout.CENTER);
        noticePanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        noticePanel.setMaximumSize(new Dimension(400, 110));
        if (hasNotice) {
            noticeBox.setText(notice);
            noticeBox.setForeground(tone("warning"));
            noticePanel.setVisible(true);
        } else {
            noticePanel.setVisible(false);
        }

        JPanel form = stack();
        form.setBorder(BorderFactory.createEmptyBorder(18, 28, 18, 28));
        JLabel welcome = heading("Welcome back", 28);
        JLabel sub = safeLabel("Authorized hotel employees only");
        for (JComponent c : new JComponent[] {
            welcome, sub
        }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            form.add(c);
            form.add(Box.createVerticalStrut(6));
        }

        JPanel healthBar = new JPanel(new BorderLayout(8, 0));
        surface(healthBar, 8);
        healthBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        healthBar.setMaximumSize(new Dimension(400, 48));
        JLabel healthLabel = safeLabel("Connecting...");
        healthLabel.setFont(healthLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        JButton retryHealth = new JButton("Retry");
        retryHealth.setVisible(false);
        retryHealth.setFocusable(true);
        retryHealth.getAccessibleContext().setAccessibleName("Retry connection");
        retryHealth.addActionListener(e -> workspace.health.retry());
        healthBar.add(healthLabel, BorderLayout.CENTER);
        healthBar.add(retryHealth, BorderLayout.EAST);
        form.add(healthBar);
        form.add(Box.createVerticalStrut(8));

        form.add(noticePanel);
        if (hasNotice) form.add(Box.createVerticalStrut(10));
        else form.add(Box.createVerticalStrut(12));

        JLabel u = safeLabel("Staff username"), pw = safeLabel("Password");
        u.setLabelFor(username);
        pw.setLabelFor(password);
        for (JComponent c : new JComponent[] {
            u, username, pw, password, show, signIn
        }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(400, c instanceof JTextField ? 36 : 38));
            form.add(c);
            form.add(Box.createVerticalStrut(c instanceof JTextField ? 10 : 6));
        }
        JLabel note = safeLabel("Temporary password? You can change it here after signing in.");
        note.setFont(note.getFont().deriveFont(11f));
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(note);
        form.add(Box.createVerticalStrut(12));

        JSeparator sep = new JSeparator();
        sep.setAlignmentX(Component.LEFT_ALIGNMENT);
        sep.setMaximumSize(new Dimension(400, 2));
        form.add(sep);
        form.add(Box.createVerticalStrut(10));

        JLabel demoTitle = safeLabel("Explore live demo workspace");
        demoTitle.setFont(demoTitle.getFont().deriveFont(Font.BOLD, 12.5f));
        demoTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(demoTitle);
        form.add(Box.createVerticalStrut(6));

        JPanel demoButtons = new JPanel(new GridLayout(1, 2, 8, 0));
        demoButtons.setAlignmentX(Component.LEFT_ALIGNMENT);
        demoButtons.setMaximumSize(new Dimension(400, 38));
        demoButtons.setPreferredSize(new Dimension(360, 38));
        demoButtons.add(tryAdminDemo);
        demoButtons.add(tryStaffDemo);
        form.add(demoButtons);
        form.add(Box.createVerticalStrut(6));

        JLabel demoHint = muted("No credentials required · temporary 2-hour isolated workspace");
        demoHint.setFont(demoHint.getFont().deriveFont(11f));
        demoHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(demoHint);

        alignStack(form);
        for (Component c : form.getComponents()) if (c instanceof JLabel l) {
            l.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 6));
            l.setMaximumSize(new Dimension(Integer.MAX_VALUE, l.getPreferredSize().height));
        }

        JPanel center = new JPanel(new GridBagLayout());
        GridBagConstraints formConstraints = new GridBagConstraints();
        formConstraints.gridx = 0;
        formConstraints.gridy = 0;
        formConstraints.weightx = 1;
        formConstraints.anchor = GridBagConstraints.CENTER;
        center.add(form, formConstraints);
        JScrollPane centerScroll = new JScrollPane(center,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        centerScroll.setBorder(null);
        centerScroll.getVerticalScrollBar().setUnitIncrement(18);
        JPanel split = new JPanel(new GridLayout(1, 2));
        split.add(new LoginPhoto());
        split.add(centerScroll);
        workspace.body.add(split, BorderLayout.CENTER);

        workspace.onLoginFailure = message -> {
            noticeBox.setText(message);
            noticeBox.setForeground(tone("danger"));
            noticePanel.setVisible(true);
            form.revalidate();
            form.repaint();
        };

        Runnable lockInputs = () -> {
            signIn.setEnabled(false);
            tryAdminDemo.setEnabled(false);
            tryStaffDemo.setEnabled(false);
        };
        Runnable syncAuthButtons = () -> {
            boolean enabled = !workspace.busy && workspace.isBackendReady();
            signIn.setEnabled(enabled);
            tryAdminDemo.setEnabled(enabled);
            tryStaffDemo.setEnabled(enabled);
        };
        java.util.function.Consumer<BackendHealth.Snapshot> applyHealth = snap -> {
            switch (snap.state()) {
                case CHECKING -> {
                    healthLabel.setText("Connecting...");
                    healthLabel.setForeground(tone("muted"));
                    retryHealth.setVisible(false);
                }
                case WAKING -> {
                    healthLabel.setText("Getting things ready. Please wait.");
                    healthLabel.setForeground(tone("warning"));
                    retryHealth.setVisible(false);
                }
                case READY -> {
                    healthLabel.setText("Ready to use.");
                    healthLabel.setForeground(tone("success"));
                    retryHealth.setVisible(false);
                }
                case UNAVAILABLE -> {
                    healthLabel.setText(snap.timedOut()
                            ? "This is taking longer than expected."
                            : "The service is temporarily unavailable. Please try again.");
                    healthLabel.setForeground(tone("danger"));
                    retryHealth.setVisible(true);
                }
            }
            syncAuthButtons.run();
            healthBar.revalidate();
            healthBar.repaint();
        };
        workspace.onHealthChange = applyHealth;
        applyHealth.accept(workspace.health.snapshot());

        signIn.addActionListener(e -> {
            if (workspace.busy || !workspace.isBackendReady()) return;
            String user = username.getText().strip();
            char[] secret = password.getPassword();
            password.setText("");
            if (user.isEmpty() || secret.length == 0) {
                java.util.Arrays.fill(secret, '\0');
                String msg = "Enter username and password.";
                workspace.status.setText(msg);
                workspace.onLoginFailure.accept(msg);
                return;
            }
            noticePanel.setVisible(false);
            lockInputs.run();
            workspace.work(() -> workspace.api.login(user, secret), workspace::beginPrivateWorkspace, false, syncAuthButtons);
        });

        java.util.function.Consumer<String> startDemoRole = role -> {
            if (workspace.busy || !workspace.isBackendReady()) return;
            password.setText("");
            noticePanel.setVisible(false);
            lockInputs.run();
            String label = "ADMIN".equals(role) ? "Admin" : "Staff";
            workspace.work(() -> {
                HotelApi.Identity acc = workspace.api.startDemo(role);
                HotelApi.SampleRecords samples = workspace.api.demoSamples();
                return new DemoLoginBundle(acc, samples);
            }, bundle -> {
                workspace.status.setText(label + " demo workspace started.");
                workspace.beginDemoWorkspace(bundle.identity(), bundle.samples());
            }, false, syncAuthButtons);
        };

        tryAdminDemo.addActionListener(e -> startDemoRole.accept("ADMIN"));
        tryStaffDemo.addActionListener(e -> startDemoRole.accept("STAFF"));

        workspace.getRootPane().setDefaultButton(signIn);
        workspace.body.revalidate();
        workspace.body.repaint();
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }

    void forcedPasswordView() {
        if (workspace.isDemo() || workspace.identity == null || !workspace.identity.mustChangePassword()) return;
        workspace.clearBody();
        workspace.current = "Change password";
        workspace.title.setText("Replace temporary password");
        workspace.accountLabel.setText("");
        workspace.accountLabel.setToolTipText(null);
        workspace.logout.setVisible(true);
        workspace.refresh.setVisible(false);
        workspace.collapse.setVisible(false);
        workspace.refreshAction = () -> {};
        workspace.getRootPane().setDefaultButton(null);
        workspace.body.add(passwordPage(true), BorderLayout.CENTER);
        workspace.status.setText("Replace your temporary password before accessing hotel operations.");
        workspace.body.revalidate();
        workspace.body.repaint();
    }

    JPanel passwordPage(boolean forced) {
        if (workspace.isDemo()) throw new IllegalArgumentException();
        JPanel outer = new JPanel(new GridBagLayout());
        JPanel box = stack();
        box.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        box.add(heading(forced ? "Replace your temporary password" : "Change your password", 24));
        box.add(Box.createVerticalStrut(12));
        box.add(safeLabel("Use at least 12 characters (maximum 72 UTF-8 bytes)."));
        box.add(safeLabel("After saving, sign in again with your new password."));
        box.add(Box.createVerticalStrut(14));
        JPasswordField currentSecret = new JPasswordField(24), next = new JPasswordField(24), again = new JPasswordField(24);
        String[] labels = {
            "Current password", "New password", "Confirm new password"
        };
        JPasswordField[] fields = {
            currentSecret, next, again
        };
        for (int i = 0; i<fields.length; i++) {
            JLabel label = safeLabel(labels[i]);
            label.setLabelFor(fields[i]);
            box.add(label);
            box.add(Box.createVerticalStrut(5));
            fields[i].setMaximumSize(new Dimension(420, 36));
            box.add(fields[i]);
            box.add(Box.createVerticalStrut(12));
        }
        JButton save = new JButton("Change password");
        primary(save);
        box.add(save);
        alignStack(box);
        outer.add(box);
        save.addActionListener(e -> {
            if (workspace.busy) return;
            char[] old = currentSecret.getPassword(), pw = next.getPassword(), repeat = again.getPassword();
            clearSecrets(fields);
            boolean valid = old.length> 0 && validNewPassword(pw) && java.util.Arrays.equals(pw, repeat) && !java.util.Arrays.equals(old, pw);
            wipe(repeat);
            if (!valid) {
                wipe(old, pw);
                workspace.status.setText("Enter current password and a different, matching new password (12+ characters). ");
                return;
            }
            save.setEnabled(false);
            workspace.work(() -> {
                workspace.api.changePassword(old, pw);
                return null;
            }, ignored -> {
                loginView();
                workspace.status.setText("Password changed. Sign in again with your new password.");
            }, true, () -> save.setEnabled(true));
        });
        if (forced) workspace.getRootPane().setDefaultButton(save);
        return outer;
    }
}
