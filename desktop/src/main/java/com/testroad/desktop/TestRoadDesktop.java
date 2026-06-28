package com.testroad.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

public class TestRoadDesktop {
    private static final String APP_NAME = System.getProperty("testroad.appName", "TerminalResource");
    private static final String MODE_NORMAL = "normal";
    private static final String MODE_BLITZ = "blitz";
    private static final int BLITZ_QUESTION_COUNT = 30;
    private static final int BLITZ_SECONDS_PER_QUESTION = 60;
    private static final int REMINDER_INTERVAL_MS = 6 * 60 * 60 * 1000;
    private static final String DEFAULT_SERVER_URL = "http://localhost:8080";
    private static final String[] GROUP_OPTIONS = {"7-ОД-1Р", "8-ОД-1Р"};
    private static final String[] COURSE_OPTIONS = {"1"};
    private final JFrame frame = new JFrame(APP_NAME);
    private final Random random = new Random();
    private final File stateFile = new File(System.getProperty("user.home"), ".testroad-desktop.properties");
    private final Properties state = new Properties();
    private List<TestBase> tests = new ArrayList<>();
    private TestSession session;
    private boolean darkMode;
    private Palette palette;
    private javax.swing.Timer resizeTimer;
    private javax.swing.Timer questionTimer;
    private javax.swing.Timer reminderTimer;
    private TrayIcon reminderTrayIcon;
    private Font displayFont;
    private Font regularFont;

    public static void main(String[] args) {
        if (args.length > 0 && "--check".equals(args[0])) {
            checkBundle();
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                new TestRoadDesktop().start();
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null, e.toString(), "Ошибка запуска", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static void checkBundle() {
        try (InputStream input = TestRoadDesktop.class.getResourceAsStream("/tests.json")) {
            if (input == null) {
                throw new FileNotFoundException("tests.json");
            }
            String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Map<?, ?> root = (Map<?, ?>) new Json(json).parse();
            List<?> rawTests = (List<?>) root.get("tests");
            int questions = 0;
            for (Object rawTest : rawTests) {
                Map<?, ?> test = (Map<?, ?>) rawTest;
                questions += ((List<?>) test.get("questions")).size();
            }
            System.out.println("OK: " + rawTests.size() + " tests, " + questions + " questions");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void start() throws Exception {
        loadState();
        loadFonts();
        darkMode = Boolean.parseBoolean(state.getProperty("dark", "false"));
        applyPalette();
        tests = loadTests();

        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(920, 720);
        frame.setMinimumSize(new Dimension(540, 460));
        frame.setLocationByPlatform(true);
        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (!frame.isVisible()) {
                    return;
                }
                if (resizeTimer != null && resizeTimer.isRunning()) {
                    resizeTimer.restart();
                    return;
                }
                resizeTimer = new javax.swing.Timer(180, event -> renderCurrent());
                resizeTimer.setRepeats(false);
                resizeTimer.start();
            }
        });
        showHome();
        frame.setVisible(true);
        stopStudyReminders();
    }

    private void renderCurrent() {
        if (session == null) {
            showHome();
        } else if (session.index >= session.questions.size()) {
            showResult();
        } else {
            showQuestion();
        }
    }

    private void startStudyReminders() {
        if (reminderTimer != null) {
            return;
        }
        reminderTimer = new javax.swing.Timer(REMINDER_INTERVAL_MS, e -> showStudyReminder());
        reminderTimer.setInitialDelay(REMINDER_INTERVAL_MS);
        reminderTimer.start();
    }

    private void showStudyReminder() {
        if (!SystemTray.isSupported()) {
            return;
        }
        try {
            if (reminderTrayIcon == null) {
                reminderTrayIcon = new TrayIcon(createTrayImage(), APP_NAME);
                reminderTrayIcon.setImageAutoSize(true);
                SystemTray.getSystemTray().add(reminderTrayIcon);
            }
            reminderTrayIcon.displayMessage(APP_NAME, "Самое время подготовиться к экзамену.", TrayIcon.MessageType.INFO);
        } catch (Exception ignored) {
        }
    }

    private void stopStudyReminders() {
        if (reminderTimer != null) {
            reminderTimer.stop();
            reminderTimer = null;
        }
    }

    private Image createTrayImage() {
        int size = 16;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(35, 108, 90));
        g.fillRoundRect(1, 1, size - 2, size - 2, 4, 4);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g.drawString("T", 5, 12);
        g.dispose();
        return image;
    }

    private void showHome() {
        cancelQuestionTimer();
        session = null;
        JPanel root = rootPanel();

        JPanel top = row();
        JButton history = iconButton("≡");
        history.setPreferredSize(new Dimension(scaled(40), scaled(36)));
        history.addActionListener(e -> showHistoryDrawer());
        top.add(history, BorderLayout.WEST);

        JLabel title = label(APP_NAME, 32, Font.BOLD, palette.ink);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        top.add(title, BorderLayout.CENTER);
        JButton theme = iconButton(themeIcon());
        theme.setPreferredSize(new Dimension(scaled(40), scaled(36)));
        theme.addActionListener(e -> toggleTheme());
        top.add(theme, BorderLayout.EAST);
        root.add(top);

        JLabel subtitle = label("Выберите базу и режим прохождения.", 16, Font.PLAIN, palette.muted);
        subtitle.setHorizontalAlignment(SwingConstants.CENTER);
        subtitle.setBorder(insets(10, 0, 26, 0));
        root.add(subtitle);

        JPanel offline = compactPanel();
        offline.setLayout(new BorderLayout(scaled(14), 0));
        JLabel offlineStatus = label("Offline demo: тесты и история хранятся локально. Сервер, аккаунты и ключи не требуются.", 14, Font.BOLD, palette.correct);
        offlineStatus.setVerticalAlignment(SwingConstants.CENTER);
        offline.add(offlineStatus, BorderLayout.CENTER);
        root.add(wrap(offline, 0, 0, 18, 0));

        JPanel testGrid = new JPanel(new GridLayout(0, 2, scaled(12), scaled(12)));
        testGrid.setOpaque(false);
        testGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (TestBase test : tests) {
            JButton button = homeTestButton(test.title + "  •  " + test.questions.size() + " вопросов");
            button.addActionListener(e -> showModeDialog(test));
            testGrid.add(button);
        }
        root.add(wrap(testGrid, 0, 0, 18, 0));

        show(root);
    }

    private String profileName() {
        String value = state.getProperty("profile.name", "").trim();
        return isLegacyOfflineName(value) ? "" : value;
    }

    private String profileDisplayName() {
        String value = profileName();
        return value.isBlank() ? "Без имени" : value;
    }

    private boolean hasOnlineAccount() {
        return false;
    }

    private void showActivationRequired() {
        cancelQuestionTimer();
        session = null;
        JPanel root = rootPanel();
        JLabel title = label(APP_NAME, 32, Font.BOLD, palette.ink);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(title);

        JLabel message = htmlLabel("Для доступа к тестам нужен активированный аккаунт.<br>Введите одноразовый ключ активации при регистрации или войдите в уже активированный аккаунт.", 16, palette.muted);
        message.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(wrap(message, 14, 0, 18, 0));

        JButton activate = primaryButton("Войти или активировать");
        activate.addActionListener(e -> showAccountDialog(true));
        root.add(wrap(activate, 0, 0, 10, 0));

        JLabel foot = label("Без ключа активации функции приложения недоступны.", 13, Font.PLAIN, palette.muted);
        foot.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(wrap(foot, 8, 0, 0, 0));

        show(root);
    }

    private String serverUrl() {
        String value = state.getProperty("server.url", "").trim();
        return isLegacyServerUrl(value) ? DEFAULT_SERVER_URL : value;
    }

    private String normalizeCourse(String value) {
        return "1";
    }

    private String phoneFieldValue() {
        String saved = state.getProperty("account.contact", "").trim();
        return saved.isBlank() ? "+7 " : saved;
    }

    private String accountStatusText() {
        if (!hasOnlineAccount()) {
            return "Офлайн-профиль. История хранится на этом ПК.";
        }
        String group = state.getProperty("profile.group", "").trim();
        String course = state.getProperty("profile.course", "").trim();
        course = normalizeCourse(course);
        String suffix = "";
        if (!group.isBlank() || !course.isBlank()) {
            suffix = " · " + group + (course.isBlank() ? "" : ", " + course + " курс");
        }
        return "Онлайн-аккаунт: " + profileDisplayName() + suffix;
    }

    private void ensureOnlineAccount() {
        if (!hasOnlineAccount()) {
            showAccountDialog(true);
        }
    }

    private void showAccountDialog(boolean firstLaunch) {
        JDialog dialog = new JDialog(frame, "Аккаунт", true);
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(palette.bg);
        panel.setBorder(insets(18, 18, 18, 18));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;

        addDialogRow(panel, c, label("Для регистрации нужен одноразовый ключ. Для входа в существующий аккаунт ключ не нужен.", 13, Font.PLAIN, palette.muted));
        JTextField contact = dialogField(phoneFieldValue());
        JPasswordField password = new JPasswordField();
        styleDialogField(password);
        JTextField activationKey = dialogField("");
        JPanel passwordRow = new JPanel(new BorderLayout(scaled(8), 0));
        passwordRow.setOpaque(false);
        passwordRow.add(password, BorderLayout.CENTER);
        JButton eye = secondaryButton("👁");
        eye.setPreferredSize(new Dimension(scaled(54), scaled(42)));
        char defaultEcho = password.getEchoChar();
        final boolean[] passwordVisible = {false};
        eye.addActionListener(e -> {
            passwordVisible[0] = !passwordVisible[0];
            password.setEchoChar(passwordVisible[0] ? (char) 0 : defaultEcho);
        });
        passwordRow.add(eye, BorderLayout.EAST);
        JTextField fullName = dialogField(profileName());
        JComboBox<String> group = dialogCombo(GROUP_OPTIONS, state.getProperty("profile.group", ""));
        JComboBox<String> course = dialogCombo(COURSE_OPTIONS, normalizeCourse(state.getProperty("profile.course", "")));
        addLabeledField(panel, c, "Номер телефона", contact);
        addLabeledField(panel, c, "Пароль", passwordRow);
        addLabeledField(panel, c, "Ключ активации", activationKey);
        addLabeledField(panel, c, "ФИО", fullName);
        addLabeledField(panel, c, "Группа", group);
        addLabeledField(panel, c, "Курс", course);

        JPanel actions = new JPanel(new GridLayout(1, firstLaunch ? 2 : 3, scaled(8), 0));
        actions.setOpaque(false);
        JButton register = primaryButton("Создать");
        JButton login = secondaryButton("Войти");
        JButton close = secondaryButton("Закрыть");
        actions.add(register);
        actions.add(login);
        if (!firstLaunch) {
            actions.add(close);
        }
        addDialogRow(panel, c, actions);

        register.addActionListener(e -> submitAccount(dialog, true, contact, password, activationKey, fullName, group, course));
        login.addActionListener(e -> submitAccount(dialog, false, contact, password, activationKey, fullName, group, course));
        close.addActionListener(e -> {
            saveState();
            dialog.dispose();
            showHome();
        });

        dialog.setDefaultCloseOperation(firstLaunch ? WindowConstants.DO_NOTHING_ON_CLOSE : WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(panel);
        dialog.pack();
        dialog.setSize(Math.max(scaled(480), dialog.getWidth()), dialog.getHeight());
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showAccountInfoDialog() {
        JDialog dialog = new JDialog(frame, "Аккаунт", true);
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(palette.bg);
        panel.setBorder(insets(18, 18, 18, 18));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;

        addDialogRow(panel, c, label("Аккаунт", 22, Font.BOLD, palette.ink));
        addDialogRow(panel, c, label("Вы вошли в аккаунт. Результаты прохождений отправляются на сервер.", 13, Font.PLAIN, palette.muted));
        addDialogRow(panel, c, accountInfoPanel("Пользователь", profileDisplayName()));
        addDialogRow(panel, c, accountInfoPanel("Контакт", state.getProperty("account.contact", "")));
        addDialogRow(panel, c, accountInfoPanel("Ключ", state.getProperty("activation.key", "")));
        addDialogRow(panel, c, accountInfoPanel("Группа", state.getProperty("profile.group", "")));
        addDialogRow(panel, c, accountInfoPanel("Курс", normalizeCourse(state.getProperty("profile.course", "")) + " курс"));

        JPanel actions = new JPanel(new GridLayout(1, 3, scaled(8), 0));
        actions.setOpaque(false);
        JButton switchAccount = primaryButton("Сменить");
        JButton logout = secondaryButton("Выйти");
        JButton close = secondaryButton("Закрыть");
        actions.add(switchAccount);
        actions.add(logout);
        actions.add(close);
        addDialogRow(panel, c, actions);

        switchAccount.addActionListener(e -> {
            dialog.dispose();
            showAccountDialog(false);
        });
        logout.addActionListener(e -> {
            clearAccount();
            dialog.dispose();
            showHome();
            SwingUtilities.invokeLater(() -> showAccountDialog(true));
        });
        close.addActionListener(e -> dialog.dispose());

        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(panel);
        dialog.pack();
        dialog.setSize(Math.max(scaled(500), dialog.getWidth()), dialog.getHeight());
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private JPanel accountInfoPanel(String labelText, String valueText) {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel title = label(labelText, 12, Font.BOLD, palette.muted);
        JLabel value = label(firstNonEmpty(valueText, "Не указано"), 15, Font.PLAIN, palette.ink);
        panel.add(title);
        panel.add(value);
        return panel;
    }

    private void clearAccount() {
        state.remove("account.contact");
        state.remove("account.token");
        state.remove("account.id");
        state.remove("activation.key");
        saveState();
        stopStudyReminders();
    }

    private JTextField dialogField(String value) {
        JTextField field = new JTextField(value == null ? "" : value);
        styleDialogField(field);
        return field;
    }

    private void styleDialogField(JTextField field) {
        field.setFont(uiFont(Font.PLAIN, 14));
        field.setForeground(palette.ink);
        field.setCaretColor(palette.ink);
        field.setBackground(palette.card);
        field.setBorder(insets(8, 10, 8, 10));
    }

    private JComboBox<String> dialogCombo(String[] options, String selected) {
        JComboBox<String> combo = new JComboBox<>(options);
        combo.setFont(uiFont(Font.PLAIN, 14));
        combo.setBackground(palette.card);
        combo.setForeground(palette.ink);
        if (selected != null) {
            combo.setSelectedItem(selected.trim());
        }
        return combo;
    }

    private void addDialogRow(JPanel panel, GridBagConstraints c, Component component) {
        c.gridy++;
        c.insets = new Insets(0, 0, scaled(10), 0);
        panel.add(component, c);
    }

    private void addLabeledField(JPanel panel, GridBagConstraints c, String title, Component field) {
        JLabel label = label(title, 13, Font.BOLD, palette.muted);
        addDialogRow(panel, c, label);
        addDialogRow(panel, c, field);
    }

    private void submitAccount(JDialog dialog, boolean register, JTextField contact, JPasswordField password, JTextField activationKey,
                               JTextField fullName, JComboBox<String> group, JComboBox<String> course) {
        String contactValue = contact.getText().trim();
        String passwordValue = new String(password.getPassword());
        String activationKeyValue = normalizeActivationKey(activationKey.getText());
        String fullNameValue = fullName.getText().trim();
        String groupValue = String.valueOf(group.getSelectedItem()).trim();
        String courseValue = normalizeCourse(String.valueOf(course.getSelectedItem()));

        if (contactValue.isBlank() || passwordValue.isBlank()) {
            JOptionPane.showMessageDialog(frame, "Укажите номер телефона и пароль.", "Аккаунт", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String contactError = validateContact(contactValue);
        if (!contactError.isBlank()) {
            JOptionPane.showMessageDialog(frame, contactError, "Аккаунт", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (register && (activationKeyValue.isBlank() || fullNameValue.isBlank() || groupValue.isBlank() || courseValue.isBlank())) {
            JOptionPane.showMessageDialog(frame, "Для регистрации заполните ключ, ФИО, группу и курс.", "Аккаунт", JOptionPane.WARNING_MESSAGE);
            return;
        }

        saveState();
        new Thread(() -> {
            try {
                String body = "{"
                        + "\"contact\":" + json(contactValue)
                        + ",\"password\":" + json(passwordValue)
                        + (register
                        ? ",\"fullName\":" + json(fullNameValue)
                        + ",\"group\":" + json(groupValue)
                        + ",\"course\":" + json(courseValue)
                        + ",\"activationKey\":" + json(activationKeyValue)
                        : "")
                        + "}";
                Map<?, ?> response = (Map<?, ?>) new Json(postJson(register ? "/api/register" : "/api/login", body)).parse();
                saveAccount(response, contactValue, fullNameValue, groupValue, courseValue);
                SwingUtilities.invokeLater(() -> {
                    dialog.dispose();
                    JOptionPane.showMessageDialog(frame, register ? "Аккаунт создан." : "Вход выполнен.", "Аккаунт", JOptionPane.INFORMATION_MESSAGE);
                    startStudyReminders();
                    showHome();
                    syncUnsyncedHistory();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, accountErrorMessage(ex), "Аккаунт", JOptionPane.ERROR_MESSAGE));
            }
        }).start();
    }

    private void saveAccount(Map<?, ?> response, String contact, String fullName, String group, String course) {
        Object rawUser = response.get("user");
        Map<?, ?> user = rawUser instanceof Map<?, ?> ? (Map<?, ?>) rawUser : Collections.emptyMap();
        state.setProperty("account.contact", contact);
        state.setProperty("account.token", firstNonEmpty(str(response.get("token")), str(response.get("accessToken"))));
        state.setProperty("account.id", firstNonEmpty(str(response.get("userId")), str(user.get("id")), str(user.get("userId"))));
        state.setProperty("profile.name", firstNonEmpty(str(user.get("fullName")), str(user.get("name")), fullName, profileName(), contact));
        state.setProperty("profile.group", firstNonEmpty(str(user.get("group")), group));
        state.setProperty("profile.course", normalizeCourse(firstNonEmpty(str(user.get("course")), course)));
        state.setProperty("activation.key", str(user.get("activationKey")));
        saveState();
    }

    private void showHistoryDrawer() {
        JDialog dialog = new JDialog(frame, false);
        dialog.setUndecorated(true);

        JPanel panel = rootPanel();
        panel.setBorder(insets(18, 18, 14, 18));
        JPanel top = row();
        top.add(label("История", 24, Font.BOLD, palette.ink), BorderLayout.CENTER);
        JButton close = secondaryButton("×");
        close.setPreferredSize(new Dimension(scaled(42), scaled(36)));
        close.addActionListener(e -> dialog.dispose());
        top.add(close, BorderLayout.EAST);
        panel.add(top);

        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(palette.bg);
        addHistory(list, dialog);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        scroll.setBackground(palette.bg);
        scroll.getViewport().setBackground(palette.bg);
        panel.add(wrap(scroll, 12, 0, 12, 0));

        JLabel name = label(profileDisplayName(), 15, Font.BOLD, palette.ink);
        name.setBorder(insets(8, 0, 0, 0));
        panel.add(name);

        dialog.setContentPane(panel);
        int width = Math.min(scaled(360), Math.max(scaled(310), frame.getWidth() / 2));
        int height = Math.max(scaled(440), frame.getHeight());
        dialog.setSize(width, height);
        Point location = frame.getLocationOnScreen();
        dialog.setLocation(location.x - width, location.y);
        dialog.setVisible(true);

        javax.swing.Timer timer = new javax.swing.Timer(16, null);
        final int[] step = {0};
        timer.addActionListener(e -> {
            step[0]++;
            float t = Math.min(1f, step[0] / 14f);
            int x = location.x - Math.round(width * (1f - t));
            dialog.setLocation(x, location.y);
            if (t >= 1f) {
                timer.stop();
            }
        });
        timer.start();
    }

    private void addHistory(JPanel root, JDialog drawer) {
        JLabel title = label("История завершенных тестов", 21, Font.BOLD, palette.ink);
        title.setBorder(insets(18, 0, 8, 0));
        root.add(title);

        List<String> rows = historyRows();
        if (rows.isEmpty()) {
            JPanel card = card();
            card.add(label("Пока нет завершенных попыток.", 15, Font.PLAIN, palette.muted));
            root.add(card);
            return;
        }

        JLabel summary = label(historySummary(rows), 14, Font.PLAIN, palette.muted);
        summary.setBorder(insets(0, 0, 10, 0));
        root.add(summary);

        for (String row : rows.subList(0, Math.min(10, rows.size()))) {
            JPanel card = card();
            String[] parts = row.split("\\|", -1);
            card.add(label(parts.length > 0 ? parts[0] : row, 16, Font.BOLD, palette.ink));
            if (parts.length > 1) {
                String dateLine = parts.length > 6 && !parts[6].isBlank() ? parts[6] + " · " + parts[1] : parts[1];
                JLabel date = label(dateLine, 13, Font.PLAIN, palette.muted);
                date.setBorder(insets(4, 0, 0, 0));
                card.add(date);
            }
            card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            card.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (drawer != null) {
                        drawer.dispose();
                    }
                    showHistoryReport(row);
                }
            });
            root.add(wrap(card, 0, 0, 8, 0));
        }
    }

    private String historySummary(List<String> rows) {
        int best = 0;
        for (String row : rows) {
            best = Math.max(best, extractPercent(row));
        }
        return "Попыток: " + rows.size() + " · лучший результат: " + best + "%";
    }

    private int extractPercent(String row) {
        int close = row.indexOf("%)");
        if (close < 0) {
            return 0;
        }
        int open = row.lastIndexOf("(", close);
        if (open < 0) {
            return 0;
        }
        try {
            return Integer.parseInt(row.substring(open + 1, close));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void showHistoryReport(String row) {
        JPanel root = rootPanel();
        String[] parts = row.split("\\|", -1);

        JButton back = secondaryButton("Назад");
        back.addActionListener(e -> showHome());
        root.add(wrap(back, 0, 0, 18, 0));

        JLabel title = label(parts.length > 0 ? parts[0] : "Попытка", 28, Font.BOLD, palette.ink);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(title);

        if (parts.length > 1) {
            String dateText = parts.length > 6 && !parts[6].isBlank() ? "Режим: " + parts[6] + " · " + parts[1] : parts[1];
            JLabel date = label(dateText, 16, Font.PLAIN, palette.muted);
            date.setHorizontalAlignment(SwingConstants.CENTER);
            date.setBorder(insets(8, 0, 18, 0));
            root.add(date);
        }

        if (parts.length < 3 || parts[2].isBlank()) {
            JPanel empty = card();
            empty.add(label("Для этой старой записи подробный отчет не сохранен.", 15, Font.PLAIN, palette.muted));
            root.add(empty);
            show(root);
            return;
        }

        JLabel detailsTitle = label("Разбор ответов", 22, Font.BOLD, palette.ink);
        detailsTitle.setBorder(insets(12, 0, 10, 0));
        root.add(detailsTitle);

        String report;
        try {
            report = new String(Base64.getDecoder().decode(parts[2]), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            report = "Не удалось открыть подробный отчет.";
        }

        String[] blocks = report.split("\\n---\\n");
        for (String block : blocks) {
            if (block.isBlank()) {
                continue;
            }
            JPanel item = card();
            JTextArea text = textArea(block.trim(), 14, Font.PLAIN, palette.ink, palette.card);
            item.add(text);
            root.add(wrap(item, 0, 0, 8, 0));
        }
        show(root);
    }

    private void toggleTheme() {
        darkMode = !darkMode;
        state.setProperty("dark", Boolean.toString(darkMode));
        saveState();
        applyPalette();
        if (session == null) {
            showHome();
        } else {
            showQuestion();
        }
    }

    private void showModeDialog(TestBase test) {
        JDialog dialog = new JDialog(frame, test.title, true);
        JPanel panel = new JPanel();
        panel.setBackground(palette.bg);
        panel.setBorder(insets(18, 18, 18, 18));
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        JLabel title = label(test.title, 24, Font.BOLD, palette.ink);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(title);

        JLabel subtitle = label(test.questions.size() + " вопросов в базе", 14, Font.PLAIN, palette.muted);
        subtitle.setBorder(insets(6, 0, 16, 0));
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(subtitle);

        JButton normal = primaryButton("Обычный - все вопросы, без ограничения времени");
        JButton blitz = secondaryButton("Блиц - 30 вопросов, 1 минута на вопрос");
        normal.setAlignmentX(Component.LEFT_ALIGNMENT);
        blitz.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(normal);
        panel.add(wrap(blitz, 10, 0, 0, 0));

        normal.addActionListener(e -> {
            dialog.dispose();
            startTest(test, MODE_NORMAL);
        });
        blitz.addActionListener(e -> {
            dialog.dispose();
            startTest(test, MODE_BLITZ);
        });

        dialog.setContentPane(panel);
        dialog.pack();
        dialog.setSize(Math.max(scaled(520), dialog.getWidth()), dialog.getHeight());
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void startTest(TestBase test) {
        startTest(test, MODE_NORMAL);
    }

    private void startTest(TestBase test, String mode) {
        cancelQuestionTimer();
        session = new TestSession(test, mode);
        showQuestion();
    }

    private void startMistakeReview() {
        if (session == null) {
            showHome();
            return;
        }
        List<Question> mistakes = wrongQuestions();
        if (mistakes.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Ошибок нет", "Повтор ошибок", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        session = new TestSession(session.base, mistakes, session.base.title + " - ошибки", false);
        showQuestion();
    }

    private List<Question> wrongQuestions() {
        List<Question> mistakes = new ArrayList<>();
        if (session == null) {
            return mistakes;
        }
        for (int i = 0; i < session.questions.size(); i++) {
            if (session.selectedAnswers[i] != session.questions.get(i).correctIndex) {
                mistakes.add(session.questions.get(i));
            }
        }
        return mistakes;
    }

    private List<Integer> wrongAnsweredIndexes() {
        List<Integer> indexes = new ArrayList<>();
        if (session == null) {
            return indexes;
        }
        for (int i = 0; i < session.questions.size(); i++) {
            int selected = session.selectedAnswers[i];
            if (selected >= 0 && selected != session.questions.get(i).correctIndex) {
                indexes.add(i);
            }
        }
        return indexes;
    }

    private void showQuestion() {
        if (session == null) {
            showHome();
            return;
        }
        cancelQuestionTimer();
        if (session.index >= session.questions.size()) {
            showResult();
            return;
        }

        session.answerLocked = false;
        Question q = session.questions.get(session.index);
        JPanel root = rootPanel();

        JPanel top = row();
        JButton back = secondaryButton("<");
        back.setPreferredSize(new Dimension(scaled(48), scaled(38)));
        back.addActionListener(e -> confirmExitToHome());
        top.add(back, BorderLayout.WEST);

        JLabel header = label(session.title + "  " + (session.index + 1) + "/" + session.questions.size(), 20, Font.BOLD, palette.ink);
        header.setHorizontalAlignment(SwingConstants.CENTER);
        top.add(header, BorderLayout.CENTER);

        JButton theme = iconButton(themeIcon());
        theme.setPreferredSize(new Dimension(scaled(40), scaled(36)));
        theme.addActionListener(e -> toggleTheme());
        top.add(theme, BorderLayout.EAST);
        root.add(top);

        ThinProgress progress = new ThinProgress(session.index, session.questions.size(), palette);
        root.add(wrap(progress, 10, 0, 16, 0));

        JPanel stats = new JPanel(new BorderLayout());
        stats.setOpaque(false);
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        int wrongCount = wrongAnsweredIndexes().size();
        JButton mistakes = transparentButton("Неверно: " + wrongCount, wrongCount > 0 ? palette.wrong : palette.muted, 15);
        mistakes.addActionListener(e -> showCurrentMistakesDialog());
        stats.add(mistakes, BorderLayout.WEST);
        if (session.isBlitz()) {
            if (session.timerQuestionIndex != session.index) {
                session.secondsLeft = BLITZ_SECONDS_PER_QUESTION;
                session.timerQuestionIndex = session.index;
            }
            JLabel timer = label("60 сек", 15, Font.BOLD, palette.wrong);
            timer.setHorizontalAlignment(SwingConstants.CENTER);
            stats.add(timer, BorderLayout.CENTER);
            session.timerLabel = timer;
        }
        JLabel score = label("Верно: " + session.correct, 15, Font.BOLD, palette.accent);
        stats.add(score, BorderLayout.EAST);
        root.add(stats);

        if (!q.section.isEmpty()) {
            JLabel section = label(q.section, 14, Font.BOLD, palette.accent);
            section.setBorder(insets(18, 0, 6, 0));
            root.add(section);
        }

        JPanel questionCard = card();
        questionCard.add(questionText(q.text));
        root.add(wrap(questionCard, 0, 0, 12, 0));

        JPanel answers = new JPanel();
        answers.setOpaque(false);
        answers.setLayout(new BoxLayout(answers, BoxLayout.Y_AXIS));
        List<JButton> buttons = new ArrayList<>();
        for (int i = 0; i < q.options.size(); i++) {
            int selected = i;
            JButton answer = answerButton(letter(i) + ") " + q.options.get(i));
            answer.addActionListener(e -> answer(selected, q, buttons));
            buttons.add(answer);
            answers.add(wrap(answer, 0, 0, 10, 0));
        }
        root.add(answers);

        show(root);
        startQuestionTimer();
    }

    private void answer(int selected, Question q, List<JButton> buttons) {
        if (session == null || session.answerLocked) {
            return;
        }
        cancelQuestionTimer();
        session.answerLocked = true;
        session.selectedAnswers[session.index] = selected;
        for (JButton button : buttons) {
            button.setEnabled(false);
        }

        JButton selectedButton = buttons.get(selected);
        selectedButton.setForeground(Color.WHITE);
        if (selected == q.correctIndex) {
            selectedButton.setBackground(palette.correct);
            session.correct++;
            javax.swing.Timer timer = new javax.swing.Timer(450, e -> nextQuestion());
            timer.setRepeats(false);
            timer.start();
            return;
        }

        selectedButton.setBackground(palette.wrong);
        showWrongDialog(
                "Вы выбрали: " + letter(selected) + ") " + q.options.get(selected) +
                        "\n\n" + wrongReason(q, selected) +
                        "\n\nПравильный вариант: " + letter(q.correctIndex) + ") " + q.options.get(q.correctIndex));
        nextQuestion();
    }

    private void startQuestionTimer() {
        if (session == null || !session.isBlitz()) {
            return;
        }
        updateTimerText();
        questionTimer = new javax.swing.Timer(1000, e -> {
            if (session == null || !session.isBlitz() || session.answerLocked || session.index >= session.questions.size()) {
                cancelQuestionTimer();
                return;
            }
            session.secondsLeft--;
            updateTimerText();
            if (session.secondsLeft <= 0) {
                session.answerLocked = true;
                cancelQuestionTimer();
                Toolkit.getDefaultToolkit().beep();
                nextQuestion();
            }
        });
        questionTimer.start();
    }

    private void updateTimerText() {
        if (session != null && session.timerLabel != null) {
            session.timerLabel.setText(session.secondsLeft + " сек");
        }
    }

    private void cancelQuestionTimer() {
        if (questionTimer != null) {
            questionTimer.stop();
            questionTimer = null;
        }
        if (session != null) {
            session.timerLabel = null;
        }
    }

    private void showCurrentMistakesDialog() {
        List<Integer> indexes = wrongAnsweredIndexes();
        if (indexes.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Ошибок пока нет", "Ошибки", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JDialog dialog = new JDialog(frame, "Ошибки в этой попытке", false);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(scaled(12), scaled(12)));
        root.setBackground(palette.bg);
        root.setBorder(insets(18, 18, 18, 18));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = label("Ошибки в этой попытке", 24, Font.BOLD, palette.ink);
        head.add(title);
        JLabel subtitle = label("Можно перечитать уже допущенные ошибки, не дожидаясь конца теста.", 14, Font.PLAIN, palette.muted);
        subtitle.setBorder(insets(6, 0, 6, 0));
        head.add(subtitle);
        root.add(head, BorderLayout.NORTH);

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        for (int index : indexes) {
            addMistakePreviewCard(list, index);
        }
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(palette.bg);
        root.add(scroll, BorderLayout.CENTER);

        JButton close = secondaryButton("Закрыть");
        close.addActionListener(e -> dialog.dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.add(close);
        root.add(actions, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        int width = Math.max(520, Math.min(780, Math.min(screenWidth - 160, frame.getWidth() - 80)));
        int height = Math.min(620, Toolkit.getDefaultToolkit().getScreenSize().height - 160);
        dialog.setSize(width, height);
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void addMistakePreviewCard(JPanel root, int index) {
        Question q = session.questions.get(index);
        int selected = session.selectedAnswers[index];
        String selectedText = selected >= 0 && selected < q.options.size()
                ? letter(selected) + ") " + q.options.get(selected)
                : "нет ответа";
        String correctText = letter(q.correctIndex) + ") " + q.options.get(q.correctIndex);

        JPanel item = card();
        JLabel status = label((index + 1) + ". Неверно", 16, Font.BOLD, palette.wrong);
        item.add(status);

        JTextArea question = textArea(q.text, 15, Font.BOLD, palette.ink, palette.card);
        question.setBorder(insets(6, 0, 6, 0));
        item.add(question);

        item.add(textArea("Ваш ответ: " + selectedText, 14, Font.PLAIN, palette.wrong, palette.card));

        JTextArea rightAnswer = textArea("Правильный ответ: " + correctText, 14, Font.PLAIN, palette.correct, palette.card);
        rightAnswer.setBorder(insets(4, 0, 0, 0));
        item.add(rightAnswer);

        JTextArea reason = textArea("Почему: " + wrongReason(q, selected), 14, Font.PLAIN, palette.muted, palette.card);
        reason.setBorder(insets(4, 0, 0, 0));
        item.add(reason);

        root.add(wrap(item, 0, 0, 8, 0));
    }

    private String wrongReason(Question q, int selected) {
        if (selected >= 0 && selected < q.wrongExplanations.size()) {
            return q.wrongExplanations.get(selected);
        }
        return q.explanation;
    }

    private void showWrongDialog(String message) {
        JDialog dialog = new JDialog(frame, "Ответ неверный", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(scaled(12), scaled(12)));
        root.setBackground(palette.bg);
        root.setBorder(insets(18, 18, 18, 18));

        JLabel title = label("Ответ неверный", 22, Font.BOLD, palette.wrong);
        root.add(title, BorderLayout.NORTH);

        JTextArea body = textArea(message, 15, Font.PLAIN, palette.ink, palette.card);
        body.setBorder(insets(12, 12, 12, 12));
        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(palette.card);
        root.add(scroll, BorderLayout.CENTER);

        JButton next = primaryButton("Дальше");
        next.addActionListener(e -> dialog.dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.add(next);
        root.add(actions, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        int maxWidth = Math.min(760, screenWidth - 160);
        int width = Math.max(460, Math.min(maxWidth, frame.getWidth() - 120));
        int height = Math.min(520, Toolkit.getDefaultToolkit().getScreenSize().height - 180);
        dialog.setSize(width, height);
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void nextQuestion() {
        if (session == null) {
            showHome();
            return;
        }
        session.index++;
        showQuestion();
    }

    private void confirmExitToHome() {
        if (!shouldConfirmExitToHome()) {
            showHome();
            return;
        }
        int choice = JOptionPane.showConfirmDialog(
                frame,
                "Текущая попытка не завершена. Если выйти, прогресс этой попытки не сохранится.",
                "Выйти на главную?",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            showHome();
        }
    }

    private boolean shouldConfirmExitToHome() {
        return session != null && session.index < session.questions.size();
    }

    private void showResult() {
        cancelQuestionTimer();
        JPanel root = rootPanel();
        int total = session.questions.size();
        int percent = Math.round((session.correct * 100f) / Math.max(1, total));
        if (session.saveToHistory && !session.savedHistory) {
            saveHistory(session.title, session.correct, total, percent);
            session.savedHistory = true;
        }
        List<Question> mistakes = wrongQuestions();

        JLabel title = label("Готово", 34, Font.BOLD, palette.ink);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(title);

        ScoreRing result = new ScoreRing(percent, session.correct, total, palette, displayFont, regularFont, scaled(178));
        root.add(wrap(result, 14, 0, 24, 0));

        JButton again = primaryButton("Пройти " + session.base.title + " заново");
        again.addActionListener(e -> startTest(session.base, session.modeId));
        root.add(wrap(again, 0, 0, 12, 0));

        if (!mistakes.isEmpty()) {
            JButton review = secondaryButton("Повторить ошибки (" + mistakes.size() + ")");
            review.addActionListener(e -> startMistakeReview());
            root.add(wrap(review, 0, 0, 12, 0));
        }

        JButton home = secondaryButton("Выбрать другую базу");
        home.addActionListener(e -> showHome());
        root.add(home);

        addResultDetails(root);
        show(root);
    }

    private void addResultDetails(JPanel root) {
        JLabel detailsTitle = label("Разбор ответов", 22, Font.BOLD, palette.ink);
        detailsTitle.setBorder(insets(28, 0, 10, 0));
        root.add(detailsTitle);

        for (int i = 0; i < session.questions.size(); i++) {
            Question q = session.questions.get(i);
            int selected = session.selectedAnswers[i];
            boolean ok = selected == q.correctIndex;

            JPanel item = card();
            JLabel status = label((i + 1) + ". " + (ok ? "Верно" : "Неверно"), 16, Font.BOLD, ok ? palette.correct : palette.wrong);
            item.add(status);

            JTextArea question = textArea(q.text, 15, Font.BOLD, palette.ink, palette.card);
            question.setBorder(insets(6, 0, 6, 0));
            item.add(question);

            String selectedText = selected >= 0 && selected < q.options.size()
                    ? letter(selected) + ") " + q.options.get(selected)
                    : "нет ответа";
            String correctText = letter(q.correctIndex) + ") " + q.options.get(q.correctIndex);

            JTextArea yourAnswer = textArea("Ваш ответ: " + selectedText, 14, Font.PLAIN, ok ? palette.correct : palette.wrong, palette.card);
            item.add(yourAnswer);

            if (!ok) {
                JTextArea rightAnswer = textArea("Правильный ответ: " + correctText, 14, Font.PLAIN, palette.correct, palette.card);
                rightAnswer.setBorder(insets(4, 0, 0, 0));
                item.add(rightAnswer);
            }

            root.add(wrap(item, 0, 0, 8, 0));
        }
    }

    private List<TestBase> loadTests() throws Exception {
        String json;
        try (InputStream input = TestRoadDesktop.class.getResourceAsStream("/tests.json")) {
            if (input == null) {
                throw new FileNotFoundException("tests.json");
            }
            json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        Map<?, ?> root = (Map<?, ?>) new Json(json).parse();
        return parseTests(root);
    }

    private List<TestBase> parseTests(Map<?, ?> root) {
        Object testsValue = root.get("tests");
        if (!(testsValue instanceof List<?> rawTests) || rawTests.isEmpty()) {
            throw new IllegalArgumentException("ожидалась база тестов");
        }
        List<TestBase> result = new ArrayList<>();
        for (Object rawTest : rawTests) {
            Map<?, ?> testMap = (Map<?, ?>) rawTest;
            TestBase base = new TestBase(str(testMap.get("id")), str(testMap.get("title")));
            List<?> rawQuestions = (List<?>) testMap.get("questions");
            for (Object rawQuestion : rawQuestions) {
                Map<?, ?> qMap = (Map<?, ?>) rawQuestion;
                Question q = new Question();
                q.section = str(qMap.get("section"));
                q.text = str(qMap.get("text"));
                q.correctIndex = ((Number) qMap.get("correctIndex")).intValue();
                q.explanation = str(qMap.get("explanation"));

                for (Object option : (List<?>) qMap.get("options")) {
                    q.options.add(str(option));
                }
                Object explanations = qMap.get("wrongExplanations");
                if (explanations instanceof List<?>) {
                    for (Object explanation : (List<?>) explanations) {
                        q.wrongExplanations.add(str(explanation));
                    }
                }
                base.questions.add(q);
            }
            result.add(base);
        }
        return result;
    }

    private void loadState() {
        if (!stateFile.exists()) {
            return;
        }
        try (InputStream input = Files.newInputStream(stateFile.toPath())) {
            state.load(input);
        } catch (IOException ignored) {
        }
    }

    private void saveState() {
        try (OutputStream output = Files.newOutputStream(stateFile.toPath())) {
            state.store(output, "TestRoad Desktop");
        } catch (IOException ignored) {
        }
    }

    private List<String> historyRows() {
        String raw = state.getProperty("history", "");
        if (raw.isBlank()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(raw.split("\\n")));
    }

    private void saveHistory(String title, int correct, int total, int percent) {
        String date = new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date());
        List<String> rows = historyRows();
        String report = Base64.getEncoder().encodeToString(buildHistoryReport().getBytes(StandardCharsets.UTF_8));
        String id = "attempt-" + System.currentTimeMillis();
        String modeId = session != null ? session.modeId : MODE_NORMAL;
        String modeTitle = session != null ? session.modeTitle : modeTitleFor(MODE_NORMAL);
        String row = title + " - " + correct + "/" + total + " (" + percent + "%)|" + date + "|" + report + "|" + id + "|false|" + modeId + "|" + modeTitle;
        rows.add(0, row);
        if (rows.size() > 30) {
            rows = rows.subList(0, 30);
        }
        state.setProperty("history", String.join("\n", rows));
        saveState();
        syncHistoryRowAsync(row);
    }

    private String buildHistoryReport() {
        if (session == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < session.questions.size(); i++) {
            Question q = session.questions.get(i);
            int selected = session.selectedAnswers[i];
            boolean ok = selected == q.correctIndex;
            String selectedText = selected >= 0 && selected < q.options.size()
                    ? letter(selected) + ") " + q.options.get(selected)
                    : "нет ответа";
            String correctText = letter(q.correctIndex) + ") " + q.options.get(q.correctIndex);

            if (out.length() > 0) {
                out.append("\n---\n");
            }
            out.append(i + 1).append(". ").append(ok ? "Верно" : "Неверно").append("\n");
            out.append(q.text).append("\n\n");
            out.append("Ваш ответ: ").append(selectedText).append("\n");
            if (!ok) {
                out.append("Правильный ответ: ").append(correctText).append("\n");
            }
        }
        return out.toString();
    }

    private void syncUnsyncedHistory() {
        if (!hasOnlineAccount()) {
            return;
        }
        new Thread(() -> {
            List<String> rows = historyRows();
            boolean changed = false;
            for (int i = 0; i < rows.size(); i++) {
                String row = rows.get(i);
                String[] parts = row.split("\\|", -1);
                if (parts.length >= 5 && "true".equals(parts[4])) {
                    continue;
                }
                try {
                    postHistoryRow(row);
                    rows.set(i, markRowSynced(row));
                    changed = true;
                } catch (Exception ignored) {
                    // Retry later; local history remains authoritative.
                }
            }
            if (changed) {
                state.setProperty("history", String.join("\n", rows));
                saveState();
            }
        }).start();
    }

    private void syncHistoryRowAsync(String row) {
        if (!hasOnlineAccount()) {
            return;
        }
        new Thread(() -> {
            try {
                postHistoryRow(row);
                markStoredRowSynced(row);
            } catch (Exception ignored) {
                // The attempt remains marked as unsynced and will be retried.
            }
        }).start();
    }

    private void postHistoryRow(String row) throws Exception {
        String[] parts = row.split("\\|", -1);
        String report = "";
        if (parts.length > 2 && !parts[2].isBlank()) {
            try {
                report = new String(Base64.getDecoder().decode(parts[2]), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
            }
        }
        String id = parts.length > 3 && !parts[3].isBlank() ? parts[3] : "attempt-" + Math.abs(row.hashCode());
        String modeId = parts.length > 5 ? parts[5] : "";
        String modeTitle = parts.length > 6 ? parts[6] : "";
        String body = "{"
                + "\"accountId\":" + json(state.getProperty("account.id", ""))
                + ",\"contact\":" + json(state.getProperty("account.contact", ""))
                + ",\"fullName\":" + json(profileDisplayName())
                + ",\"group\":" + json(state.getProperty("profile.group", ""))
                + ",\"course\":" + json(state.getProperty("profile.course", ""))
                + ",\"attempt\":{"
                + "\"id\":" + json(id)
                + ",\"summary\":" + json(parts.length > 0 ? parts[0] : row)
                + ",\"date\":" + json(parts.length > 1 ? parts[1] : "")
                + ",\"mode\":" + json(modeId)
                + ",\"modeTitle\":" + json(modeTitle)
                + ",\"report\":" + json(report)
                + "}}";
        postJson("/api/results", body);
    }

    private void markStoredRowSynced(String row) {
        List<String> rows = historyRows();
        boolean changed = false;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).equals(row)) {
                rows.set(i, markRowSynced(row));
                changed = true;
                break;
            }
        }
        if (changed) {
            state.setProperty("history", String.join("\n", rows));
            saveState();
        }
    }

    private String markRowSynced(String row) {
        String[] parts = row.split("\\|", -1);
        if (parts.length >= 5) {
            parts[4] = "true";
            return String.join("|", parts);
        }
        return row + "|attempt-" + Math.abs(row.hashCode()) + "|true";
    }

    private String getJson(String path) throws Exception {
        return requestJson("GET", path, null);
    }

    private String postJson(String path, String body) throws Exception {
        return requestJson("POST", path, body);
    }

    private String requestJson(String method, String path, String body) throws Exception {
        URL url = new URL(serverUrl().replaceAll("/+$", "") + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        String token = state.getProperty("account.token", "");
        if (!token.isBlank()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = connection.getResponseCode();
        InputStream input = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
        String response = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + " " + response);
        }
        return response;
    }

    private void applyPalette() {
        palette = darkMode ? Palette.dark() : Palette.light();
        frame.setBackground(palette.bg);
        frame.getRootPane().setBackground(palette.bg);
        frame.getContentPane().setBackground(palette.bg);
    }

    private void show(JPanel root) {
        int contentWidth = contentWidth();
        root.setPreferredSize(new Dimension(contentWidth, root.getPreferredSize().height));
        root.setMaximumSize(new Dimension(contentWidth, Integer.MAX_VALUE));

        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(palette.bg);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.weighty = 1;
        constraints.anchor = GridBagConstraints.NORTH;
        constraints.fill = GridBagConstraints.VERTICAL;
        outer.add(root, constraints);

        FadeScrollPane scroll = new FadeScrollPane(outer);
        scroll.setBorder(null);
        scroll.setBackground(palette.bg);
        scroll.getViewport().setBackground(palette.bg);
        scroll.setAlpha(0.9f);
        frame.setContentPane(scroll);
        frame.revalidate();
        frame.repaint();
        fadeIn(scroll);
    }

    private void fadeIn(FadeScrollPane scroll) {
        final int frames = 15;
        javax.swing.Timer timer = new javax.swing.Timer(16, null);
        timer.addActionListener(e -> {
            float alpha = Math.min(1f, scroll.getAlpha() + (1f / frames));
            scroll.setAlpha(alpha);
            if (alpha >= 1f) {
                timer.stop();
            }
        });
        timer.start();
    }

    private void loadFonts() {
        displayFont = loadFont("MiSansTCVF.ttf");
        regularFont = loadFont("Roboto-Regular.ttf");
        if (displayFont == null) {
            displayFont = UIManager.getFont("Label.font");
        }
        if (regularFont == null) {
            regularFont = UIManager.getFont("Label.font");
        }
    }

    private Font loadFont(String resourceName) {
        try (InputStream input = TestRoadDesktop.class.getResourceAsStream("/" + resourceName)) {
            if (input == null) {
                return null;
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (FontFormatException | IOException e) {
            return null;
        }
    }

    private Font uiFont(int style, int size) {
        Font source = style == Font.PLAIN ? regularFont : displayFont;
        if (source == null) {
            source = UIManager.getFont("Label.font");
        }
        return source.deriveFont(style, (float) scaled(size));
    }

    private JPanel rootPanel() {
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(palette.bg);
        root.setBorder(insets(26, 28, 26, 28));
        return root;
    }

    private JPanel row() {
        JPanel row = new JPanel(new BorderLayout(scaled(12), 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    private JPanel card() {
        JPanel card = new RoundedPanel(scaled(18));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(palette.card);
        card.setBorder(insets(16, 16, 16, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        return card;
    }

    private JPanel compactPanel() {
        JPanel panel = new RoundedPanel(scaled(14));
        panel.setBackground(palette.card);
        panel.setBorder(insets(12, 16, 12, 16));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, scaled(76)));
        return panel;
    }

    private JLabel label(String value, int size, int style, Color color) {
        JLabel label = new JLabel(value);
        label.setForeground(color);
        label.setFont(uiFont(style, size));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JLabel htmlLabel(String value, int size, Color color) {
        JLabel label = label("<html><div style='text-align:center'>" + value + "</div></html>", size, Font.PLAIN, color);
        return label;
    }

    private JTextArea questionText(String value) {
        int width = Math.max(280, contentWidth() - scaled(96));
        JTextArea area = textArea(value, 22, Font.BOLD, palette.ink, palette.card);
        area.setSize(new Dimension(width, Short.MAX_VALUE));
        Dimension preferred = area.getPreferredSize();
        preferred.width = width;
        area.setPreferredSize(preferred);
        area.setMinimumSize(new Dimension(scaled(240), preferred.height));
        area.setMaximumSize(new Dimension(width, preferred.height));
        return area;
    }

    private JTextArea textArea(String value, int size, int style, Color color, Color background) {
        JTextArea area = new JTextArea(value);
        area.setWrapStyleWord(true);
        area.setLineWrap(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(true);
        area.setBackground(background);
        area.setForeground(color);
        area.setFont(uiFont(style, size));
        area.setBorder(null);
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        return area;
    }

    private JButton primaryButton(String value) {
        JButton button = new RoundedButton(value, scaled(18));
        button.setFont(uiFont(Font.BOLD, 15));
        button.setForeground(Color.WHITE);
        button.setBackground(palette.accent);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(insets(8, 14, 8, 14));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        return button;
    }

    private JButton secondaryButton(String value) {
        JButton button = primaryButton(value);
        button.setForeground(palette.ink);
        button.setBackground(palette.secondary);
        return button;
    }

    private JButton compactButton(String value) {
        JButton button = secondaryButton(value);
        Dimension size = new Dimension(scaled(148), scaled(38));
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.setMaximumSize(size);
        button.setBorder(insets(6, 12, 6, 12));
        return button;
    }

    private JButton homeTestButton(String value) {
        JButton button = primaryButton(value);
        Dimension size = new Dimension(scaled(260), scaled(76));
        button.setPreferredSize(size);
        button.setMinimumSize(new Dimension(scaled(220), scaled(64)));
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, scaled(82)));
        return button;
    }

    private JButton iconButton(String value) {
        JButton button = new JButton(value);
        button.setFont(uiFont(Font.BOLD, 20));
        button.setForeground(palette.ink);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(insets(2, 4, 2, 4));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        return button;
    }

    private JButton transparentButton(String value, Color color, int size) {
        JButton button = new JButton(value);
        button.setFont(uiFont(Font.BOLD, size));
        button.setForeground(color);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(insets(2, 8, 2, 8));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        return button;
    }

    private String themeIcon() {
        return darkMode ? "☀" : "☾";
    }

    private JButton answerButton(String value) {
        JButton button = secondaryButton(wrapHtml(value, answerTextWidth()));
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setVerticalAlignment(SwingConstants.CENTER);
        button.setFont(uiFont(Font.PLAIN, 15));
        return button;
    }

    private Component wrap(Component component, int top, int left, int bottom, int right) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.setBorder(insets(top, left, bottom, right));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(component, BorderLayout.CENTER);
        return panel;
    }

    private EmptyBorder insets(int top, int left, int bottom, int right) {
        return new EmptyBorder(scaled(top), scaled(left), scaled(bottom), scaled(right));
    }

    private int scaled(int value) {
        return Math.max(1, Math.round(value * uiScale()));
    }

    private float uiScale() {
        int width = Math.max(frame.getWidth(), 720);
        int height = Math.max(frame.getHeight(), 540);
        float scale = Math.min(width / 920f, height / 720f);
        return Math.max(0.82f, Math.min(1.22f, scale));
    }

    private int answerTextWidth() {
        return Math.max(260, contentWidth() - scaled(46));
    }

    private int contentWidth() {
        int windowWidth = frame.getWidth() > 0 ? frame.getWidth() : 920;
        return Math.max(420, Math.min(860, windowWidth - scaled(96)));
    }

    private String wrapHtml(String value, int width) {
        return "<html><body style='width:" + width + "px'>" + escapeHtml(value) + "</body></html>";
    }

    private String escapeHtml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String letter(int index) {
        return String.valueOf((char) ('A' + index));
    }

    private static String modeTitleFor(String modeId) {
        return MODE_BLITZ.equals(modeId) ? "Блиц" : "Обычный";
    }

    private static String normalizeServerUrl(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (isLegacyServerUrl(trimmed)) {
            return DEFAULT_SERVER_URL;
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://" + trimmed;
        }
        return trimmed.replaceAll("/+$", "");
    }

    private static String normalizeActivationKey(String value) {
        return value == null ? "" : value.trim().replace(" ", "").toUpperCase(Locale.ROOT);
    }

    private static String accountErrorMessage(Exception error) {
        String raw = error.getMessage() == null ? "" : error.getMessage();
        if (raw.contains("activation_key_required")) {
            return "Введите ключ активации.";
        }
        if (raw.contains("activation_key_not_found")) {
            return "Ключ активации не найден.";
        }
        if (raw.contains("activation_key_used")) {
            return "Этот ключ уже активирован.";
        }
        if (raw.contains("activation_key_expired")) {
            return "Срок действия ключа истек.";
        }
        if (raw.contains("activation_key_group_mismatch")) {
            return "Ключ не подходит для выбранной группы.";
        }
        if (raw.contains("activation_required")) {
            return "Аккаунт не активирован. Зарегистрируйтесь с ключом активации.";
        }
        if (raw.contains("user_exists")) {
            return "Такой аккаунт уже есть. Используйте вход.";
        }
        if (raw.contains("bad_credentials")) {
            return "Неверный логин или пароль.";
        }
        if (raw.contains("bad_contact_format")) {
            return "Проверьте номер телефона.";
        }
        return "Сервер недоступен: " + shortError(error);
    }

    private static boolean isLegacyServerUrl(String value) {
        String trimmed = value == null ? "" : value.trim().replaceAll("/+$", "");
        return trimmed.isBlank()
                || "http://localhost:8080".equals(trimmed);
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    private static boolean isLegacyOfflineName(String value) {
        return "Офлайн пользователь".equalsIgnoreCase(value)
                || "Оффлайн пользователь".equalsIgnoreCase(value);
    }

    private static String validateContact(String value) {
        String trimmed = value == null ? "" : value.trim();
        String compact = trimmed.replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if (!compact.startsWith("+7")) {
            return "Телефон должен начинаться с +7";
        }
        if (compact.length() != 12) {
            return "Телефон должен быть в формате +7 XXX XXX XX XX";
        }
        for (int i = 1; i < compact.length(); i++) {
            if (!Character.isDigit(compact.charAt(i))) {
                return "Телефон должен содержать только цифры после +";
            }
        }
        return "";
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String shortError(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return message.length() > 120 ? message.substring(0, 120) + "..." : message;
    }

    private static String json(String value) {
        StringBuilder out = new StringBuilder("\"");
        String source = value == null ? "" : value;
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            switch (ch) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(ch);
            }
        }
        return out.append('"').toString();
    }

    private final class TestSession {
        final TestBase base;
        final String title;
        final String modeId;
        final String modeTitle;
        final List<Question> questions;
        final boolean saveToHistory;
        int index;
        int correct;
        int secondsLeft = BLITZ_SECONDS_PER_QUESTION;
        int timerQuestionIndex = -1;
        boolean answerLocked;
        boolean savedHistory;
        int[] selectedAnswers;
        JLabel timerLabel;

        TestSession(TestBase base) {
            this(base, MODE_NORMAL);
        }

        TestSession(TestBase base, String modeId) {
            this(base, base.questions, base.title + " · " + modeTitleFor(modeId), true, modeId);
        }

        TestSession(TestBase base, List<Question> questions, String title, boolean saveToHistory) {
            this(base, questions, title, saveToHistory, MODE_NORMAL);
        }

        TestSession(TestBase base, List<Question> questions, String title, boolean saveToHistory, String modeId) {
            this.base = base;
            this.title = title;
            this.modeId = modeId;
            this.modeTitle = modeTitleFor(modeId);
            this.questions = new ArrayList<>(questions);
            this.saveToHistory = saveToHistory;
            Collections.shuffle(this.questions, random);
            if (MODE_BLITZ.equals(modeId) && this.questions.size() > BLITZ_QUESTION_COUNT) {
                this.questions.subList(BLITZ_QUESTION_COUNT, this.questions.size()).clear();
            }
            this.selectedAnswers = new int[this.questions.size()];
            Arrays.fill(this.selectedAnswers, -1);
        }

        boolean isBlitz() {
            return MODE_BLITZ.equals(modeId) && saveToHistory;
        }
    }

    private static final class TestBase {
        final String id;
        final String title;
        final List<Question> questions;

        TestBase(String id, String title) {
            this.id = id;
            this.title = title;
            this.questions = new ArrayList<>();
        }
    }

    private static final class Question {
        String section;
        String text;
        List<String> options = new ArrayList<>();
        int correctIndex;
        String explanation;
        List<String> wrongExplanations = new ArrayList<>();
    }

    private static final class RoundedPanel extends JPanel {
        private final int radius;

        RoundedPanel(int radius) {
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getBackground());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundedButton extends JButton {
        private final int radius;

        RoundedButton(String value, int radius) {
            super(value);
            this.radius = radius;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setRolloverEnabled(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color color = getBackground();
            if (getModel().isPressed()) {
                color = color.darker();
            } else if (getModel().isRollover() && isEnabled()) {
                color = blend(color, Color.WHITE, 0.08f);
            }
            g2.setColor(color);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }

        private static Color blend(Color base, Color overlay, float amount) {
            float keep = 1f - amount;
            return new Color(
                    Math.min(255, Math.round(base.getRed() * keep + overlay.getRed() * amount)),
                    Math.min(255, Math.round(base.getGreen() * keep + overlay.getGreen() * amount)),
                    Math.min(255, Math.round(base.getBlue() * keep + overlay.getBlue() * amount)));
        }
    }

    private static final class FadeScrollPane extends JScrollPane {
        private float alpha = 1f;

        FadeScrollPane(Component view) {
            super(view);
        }

        float getAlpha() {
            return alpha;
        }

        void setAlpha(float alpha) {
            this.alpha = Math.max(0f, Math.min(1f, alpha));
            repaint();
        }

        @Override
        public void paint(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.SrcOver.derive(alpha));
            super.paint(g2);
            g2.dispose();
        }
    }

    private static final class ScoreRing extends JComponent {
        private final int percent;
        private final int correctCount;
        private final int total;
        private final Palette palette;
        private final Font displayFont;
        private final Font regularFont;
        private final int size;

        ScoreRing(int percent, int correctCount, int total, Palette palette, Font displayFont, Font regularFont, int size) {
            this.percent = percent;
            this.correctCount = correctCount;
            this.total = total;
            this.palette = palette;
            this.displayFont = displayFont;
            this.regularFont = regularFont;
            this.size = size;
            setOpaque(false);
            setPreferredSize(new Dimension(size, size));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, size));
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int stroke = Math.max(8, size / 18);
            int diameter = Math.min(getWidth(), getHeight()) - stroke * 2 - 4;
            int x = (getWidth() - diameter) / 2;
            int y = (getHeight() - diameter) / 2;
            Color valueColor = resultColor(percent, palette);

            g2.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(palette.secondary);
            g2.drawOval(x, y, diameter, diameter);

            g2.setColor(valueColor);
            g2.drawArc(x, y, diameter, diameter, 90, -Math.round(percent * 3.6f));

            int centerX = getWidth() / 2;
            int centerY = getHeight() / 2;
            g2.setStroke(new BasicStroke(1f));
            g2.setColor(palette.ink);
            g2.setFont(displayFont.deriveFont(Font.BOLD, Math.max(28f, size / 5f)));
            drawCentered(g2, percent + "%", centerX, centerY - size / 16);

            g2.setColor(palette.muted);
            g2.setFont(regularFont.deriveFont(Font.PLAIN, Math.max(14f, size / 12f)));
            drawCentered(g2, correctCount + " из " + total, centerX, centerY + size / 5);
            g2.dispose();
        }

        private static Color resultColor(int percent, Palette palette) {
            if (percent < 60) {
                return palette.wrong;
            }
            if (percent >= 85) {
                return palette.correct;
            }
            return palette.accent;
        }

        private static void drawCentered(Graphics2D g2, String value, int centerX, int baselineY) {
            FontMetrics metrics = g2.getFontMetrics();
            int x = centerX - metrics.stringWidth(value) / 2;
            g2.drawString(value, x, baselineY);
        }
    }

    private static final class ThinProgress extends JComponent {
        private final int value;
        private final int max;
        private final Palette palette;

        ThinProgress(int value, int max, Palette palette) {
            this.value = value;
            this.max = Math.max(1, max);
            this.palette = palette;
            setOpaque(false);
            setPreferredSize(new Dimension(1, 8));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int h = Math.min(4, getHeight());
            int y = (getHeight() - h) / 2;
            int arc = h;
            int width = getWidth();
            int filled = Math.round(width * (value / (float) max));

            g2.setColor(palette.secondary);
            g2.fillRoundRect(0, y, width, h, arc, arc);

            if (filled > 0) {
                g2.setColor(palette.accent);
                g2.fillRoundRect(0, y, filled, h, arc, arc);
            }
            g2.dispose();
        }
    }

    private static final class Palette {
        final Color bg;
        final Color ink;
        final Color muted;
        final Color accent;
        final Color wrong;
        final Color correct;
        final Color card;
        final Color secondary;

        Palette(Color bg, Color ink, Color muted, Color accent, Color wrong, Color correct, Color card, Color secondary) {
            this.bg = bg;
            this.ink = ink;
            this.muted = muted;
            this.accent = accent;
            this.wrong = wrong;
            this.correct = correct;
            this.card = card;
            this.secondary = secondary;
        }

        static Palette light() {
            return new Palette(
                    new Color(247, 248, 250),
                    new Color(32, 39, 45),
                    new Color(93, 104, 112),
                    new Color(35, 108, 90),
                    new Color(178, 58, 72),
                    new Color(47, 134, 90),
                    Color.WHITE,
                    new Color(229, 233, 236));
        }

        static Palette dark() {
            return new Palette(
                    new Color(18, 21, 24),
                    new Color(238, 243, 245),
                    new Color(169, 179, 186),
                    new Color(67, 166, 137),
                    new Color(196, 72, 86),
                    new Color(69, 151, 105),
                    new Color(29, 34, 39),
                    new Color(43, 50, 56));
        }
    }

    private static final class Json {
        private final String text;
        private int pos;

        Json(String text) {
            this.text = text;
        }

        Object parse() {
            Object value = readValue();
            skip();
            return value;
        }

        private Object readValue() {
            skip();
            char c = peek();
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (c == 't') return literal("true", Boolean.TRUE);
            if (c == 'f') return literal("false", Boolean.FALSE);
            if (c == 'n') return literal("null", null);
            return readNumber();
        }

        private Map<String, Object> readObject() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skip();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                skip();
                String key = readString();
                skip();
                expect(':');
                map.put(key, readValue());
                skip();
                char c = expect(',', '}');
                if (c == '}') return map;
            }
        }

        private List<Object> readArray() {
            expect('[');
            List<Object> list = new ArrayList<>();
            skip();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(readValue());
                skip();
                char c = expect(',', ']');
                if (c == ']') return list;
            }
        }

        private String readString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (c == '"') return out.toString();
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char esc = text.charAt(pos++);
                switch (esc) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        String hex = text.substring(pos, pos + 4);
                        out.append((char) Integer.parseInt(hex, 16));
                        pos += 4;
                    }
                    default -> throw error("bad escape");
                }
            }
            throw error("unterminated string");
        }

        private Number readNumber() {
            int start = pos;
            while (pos < text.length() && "-+0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
                pos++;
            }
            String value = text.substring(start, pos);
            if (value.contains(".") || value.contains("e") || value.contains("E")) {
                return Double.parseDouble(value);
            }
            return Long.parseLong(value);
        }

        private Object literal(String literal, Object value) {
            if (!text.startsWith(literal, pos)) {
                throw error("expected " + literal);
            }
            pos += literal.length();
            return value;
        }

        private void skip() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            if (pos >= text.length()) {
                throw error("unexpected end");
            }
            return text.charAt(pos);
        }

        private void expect(char expected) {
            char got = peek();
            if (got != expected) {
                throw error("expected " + expected + " got " + got);
            }
            pos++;
        }

        private char expect(char a, char b) {
            char got = peek();
            if (got != a && got != b) {
                throw error("expected " + a + " or " + b + " got " + got);
            }
            pos++;
            return got;
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at " + pos);
        }
    }
}
