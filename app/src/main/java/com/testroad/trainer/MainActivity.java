package com.testroad.trainer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.pm.PackageManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String APP_NAME = "TerminalResource";
    private static final String MODE_NORMAL = "normal";
    private static final String MODE_BLITZ = "blitz";
    private static final String HISTORY_TEST_ID = "history-kz";
    private static final int BLITZ_QUESTION_COUNT = 30;
    private static final int BLITZ_SECONDS_PER_QUESTION = 60;
    private static final String PREFS = "testroad_prefs";
    private static final String KEY_DARK = "dark_mode";
    private static final String KEY_HISTORY = "history";
    private static final String KEY_PROFILE_NAME = "profile_name";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String KEY_ACCOUNT_TOKEN = "account_token";
    private static final String KEY_ACCOUNT_ID = "account_id";
    private static final String KEY_ACCOUNT_CONTACT = "account_contact";
    private static final String KEY_ACTIVATION_KEY = "activation_key";
    private static final String KEY_PROFILE_GROUP = "profile_group";
    private static final String KEY_PROFILE_COURSE = "profile_course";
    private static final String KEY_TESTS_UPDATED = "tests_updated";
    private static final String DEFAULT_SERVER_URL = "http://localhost:8080";
    private static final String DOWNLOADED_TESTS_FILE = "downloaded-tests.json";
    private static final String[] GROUP_OPTIONS = {"7-ОД-1Р", "8-ОД-1Р"};
    private static final String[] COURSE_OPTIONS = {"1"};
    private static final int NOTIFICATION_PERMISSION_REQUEST = 42;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Button> currentAnswerButtons = new ArrayList<>();
    private SharedPreferences prefs;
    private List<TestBase> tests = new ArrayList<>();
    private TestSession session;
    private Runnable questionTimer;
    private boolean darkMode;
    private Typeface displayTypeface;
    private Typeface regularTypeface;

    private int bg;
    private int ink;
    private int muted;
    private int accent;
    private int wrong;
    private int correct;
    private int card;
    private int secondary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadTypefaces();
        darkMode = prefs.getBoolean(KEY_DARK, false);
        applyPalette();
        try {
            tests = loadTests();
            showHome();
            ReminderReceiver.cancel(this);
        } catch (Exception e) {
            showFatalError(e);
        }
    }

    private void applyPalette() {
        if (darkMode) {
            bg = Color.rgb(18, 21, 24);
            ink = Color.rgb(238, 243, 245);
            muted = Color.rgb(169, 179, 186);
            accent = Color.rgb(67, 166, 137);
            wrong = Color.rgb(196, 72, 86);
            correct = Color.rgb(69, 151, 105);
            card = Color.rgb(29, 34, 39);
            secondary = Color.rgb(43, 50, 56);
        } else {
            bg = Color.rgb(247, 248, 250);
            ink = Color.rgb(32, 39, 45);
            muted = Color.rgb(93, 104, 112);
            accent = Color.rgb(35, 108, 90);
            wrong = Color.rgb(178, 58, 72);
            correct = Color.rgb(47, 134, 90);
            card = Color.WHITE;
            secondary = Color.rgb(229, 233, 236);
        }
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().setBackgroundDrawable(new ColorDrawable(bg));
        getWindow().getDecorView().setBackgroundColor(bg);
    }

    private void loadTypefaces() {
        displayTypeface = loadTypeface("MiSansTCVF.ttf", Typeface.DEFAULT);
        regularTypeface = loadTypeface("Roboto-Regular.ttf", Typeface.DEFAULT);
    }

    private Typeface loadTypeface(String assetName, Typeface fallback) {
        try {
            return Typeface.createFromAsset(getAssets(), assetName);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private Typeface typefaceFor(int style) {
        Typeface source = style == Typeface.BOLD ? displayTypeface : regularTypeface;
        if (source == null) {
            source = Typeface.DEFAULT;
        }
        return Typeface.create(source, style);
    }

    private void showHome() {
        cancelQuestionTimer();
        session = null;
        LinearLayout root = baseRoot();

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        Button history = iconButton("≡");
        history.setOnClickListener(v -> showHistoryDrawer());
        top.addView(history, new LinearLayout.LayoutParams(dp(48), dp(44)));

        TextView title = text(APP_NAME, 30, Typeface.BOLD, ink);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button theme = iconButton(themeIcon());
        theme.setOnClickListener(v -> toggleTheme());
        top.addView(theme, new LinearLayout.LayoutParams(dp(48), dp(44)));
        root.addView(top, matchWrap());

        TextView subtitle = text("История Казахстана. Выберите базу и режим прохождения.", 16, Typeface.NORMAL, muted);
        subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
        subtitle.setPadding(dp(8), dp(8), dp(8), dp(20));
        root.addView(subtitle, matchWrap());

        LinearLayout offline = card();
        TextView offlineStatus = text("Offline demo: тесты и история хранятся локально", 14, Typeface.BOLD, correct);
        offline.addView(offlineStatus, matchWrap());
        TextView offlineHint = text("Сервер, аккаунты и ключи активации не требуются.", 12, Typeface.NORMAL, muted);
        offlineHint.setPadding(0, dp(8), 0, 0);
        offline.addView(offlineHint, matchWrap());
        root.addView(offline, matchWrapWithTop(4));

        for (TestBase test : tests) {
            Button button = primaryButton(test.title + "\n" + test.questions.size() + " вопросов");
            button.setOnClickListener(v -> showModeDialog(test));
            root.addView(button, matchWrapWithTop(12));
        }

        TextView foot = text("Обычный режим без времени. Блиц: 30 вопросов, по 1 минуте на каждый.", 13, Typeface.NORMAL, muted);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(dp(8), dp(28), dp(8), 0);
        root.addView(foot, matchWrap());

        setScrollable(root);
    }

    private void ensureProfileName() {
        // GitHub demo runs fully offline and does not require an account.
    }

    private void showActivationRequired() {
        LinearLayout root = baseRoot();

        TextView title = text(APP_NAME, 30, Typeface.BOLD, ink);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title, matchWrap());

        TextView message = text("Для доступа к тестам нужен активированный аккаунт. Введите одноразовый ключ активации при регистрации или войдите в уже активированный аккаунт.", 16, Typeface.NORMAL, muted);
        message.setGravity(Gravity.CENTER_HORIZONTAL);
        message.setPadding(dp(8), dp(16), dp(8), dp(22));
        root.addView(message, matchWrap());

        Button activate = primaryButton("Войти или активировать");
        activate.setOnClickListener(v -> showAccountDialog(true));
        root.addView(activate, matchWrapWithTop(8));

        TextView foot = text("Без ключа активации функции приложения недоступны.", 13, Typeface.NORMAL, muted);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(dp(8), dp(18), dp(8), 0);
        root.addView(foot, matchWrap());

        setScrollable(root);
    }

    private void showProfileNameDialog() {
        int dialogInk = Color.rgb(20, 24, 28);
        int dialogMuted = Color.rgb(92, 101, 112);

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Имя или никнейм");
        input.setTextColor(dialogInk);
        input.setHintTextColor(Color.rgb(128, 138, 148));
        input.setTypeface(typefaceFor(Typeface.NORMAL));
        input.setTextSize(16);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(roundedBg(Color.rgb(247, 248, 250), 14));

        TextView title = text("Как к вам обращаться?", 22, Typeface.BOLD, dialogInk);
        TextView message = text("Пока это просто локальный ник. В будущем сюда можно будет привязать аккаунт.", 15, Typeface.NORMAL, dialogMuted);
        message.setPadding(0, dp(8), 0, dp(16));

        Button save = new Button(this);
        save.setText("Сохранить");
        save.setTextSize(16);
        save.setTextColor(Color.WHITE);
        save.setTypeface(typefaceFor(Typeface.BOLD));
        save.setAllCaps(false);
        save.setMinHeight(dp(50));
        setRoundedBg(save, accent, 14);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(18));
        panel.setBackground(roundedBg(Color.WHITE, 22));
        panel.addView(title, matchWrap());
        panel.addView(message, matchWrap());
        panel.addView(input, matchWrap());
        panel.addView(save, matchWrapWithTop(14));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setContentView(panel);
        save.setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                input.setError("Введите имя или ник");
                return;
            }
            prefs.edit().putString(KEY_PROFILE_NAME, value).apply();
            dialog.dismiss();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
    }

    private String profileName() {
        String value = prefs.getString(KEY_PROFILE_NAME, "").trim();
        return isLegacyOfflineName(value) ? "" : value;
    }

    private String profileDisplayName() {
        String name = profileName();
        return name.isEmpty() ? "Без имени" : name;
    }

    private boolean hasOnlineAccount() {
        return false;
    }

    private void setupStudyReminders() {
        ReminderReceiver.ensureChannel(this);
        ReminderReceiver.schedule(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    private String serverUrl() {
        String value = prefs.getString(KEY_SERVER_URL, "").trim();
        return isLegacyServerUrl(value) ? DEFAULT_SERVER_URL : value;
    }

    private String normalizeCourse(String value) {
        return "1";
    }

    private String accountStatusText() {
        if (!hasOnlineAccount()) {
            return "Офлайн-профиль. История хранится на устройстве.";
        }
        String group = prefs.getString(KEY_PROFILE_GROUP, "").trim();
        String course = prefs.getString(KEY_PROFILE_COURSE, "").trim();
        course = normalizeCourse(course);
        String suffix = "";
        if (!group.isEmpty() || !course.isEmpty()) {
            suffix = " · " + group + (course.isEmpty() ? "" : ", " + course + " курс");
        }
        return "Онлайн-аккаунт: " + profileDisplayName() + suffix;
    }

    private void showAccountDialog(boolean firstLaunch) {
        int dialogInk = Color.rgb(20, 24, 28);
        int dialogMuted = Color.rgb(92, 101, 112);

        EditText contact = dialogInput("Номер телефона", phoneFieldValue(), dialogInk);
        contact.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText password = dialogInput("Пароль", "", dialogInk);
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText activationKey = dialogInput("Ключ активации", "", dialogInk);
        activationKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        EditText fullName = dialogInput("ФИО", profileName(), dialogInk);
        Spinner group = dialogSpinner(GROUP_OPTIONS, prefs.getString(KEY_PROFILE_GROUP, ""));
        Spinner course = dialogSpinner(COURSE_OPTIONS, normalizeCourse(prefs.getString(KEY_PROFILE_COURSE, "")));

        LinearLayout passwordRow = new LinearLayout(this);
        passwordRow.setOrientation(LinearLayout.HORIZONTAL);
        passwordRow.setGravity(Gravity.CENTER_VERTICAL);
        passwordRow.addView(password, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button eye = smallButton("👁");
        final boolean[] passwordVisible = {false};
        eye.setOnClickListener(v -> {
            passwordVisible[0] = !passwordVisible[0];
            password.setInputType(InputType.TYPE_CLASS_TEXT | (passwordVisible[0]
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            password.setSelection(password.getText().length());
        });
        LinearLayout.LayoutParams eyeParams = new LinearLayout.LayoutParams(dp(52), dp(46));
        eyeParams.leftMargin = dp(8);
        passwordRow.addView(eye, eyeParams);

        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.addView(contact, matchWrap());
        fields.addView(passwordRow, matchWrapWithTop(8));
        fields.addView(activationKey, matchWrapWithTop(8));
        fields.addView(fullName, matchWrapWithTop(8));
        fields.addView(dialogLabel("Группа", dialogMuted), matchWrapWithTop(10));
        fields.addView(group, matchWrapWithTop(8));
        fields.addView(dialogLabel("Курс", dialogMuted), matchWrapWithTop(10));
        fields.addView(course, matchWrapWithTop(8));

        TextView title = text(hasOnlineAccount() ? "Аккаунт" : "Вход и регистрация", 22, Typeface.BOLD, dialogInk);
        TextView message = text("Для регистрации нужен одноразовый ключ активации. Для входа в уже созданный аккаунт ключ вводить не нужно.", 14, Typeface.NORMAL, dialogMuted);
        message.setPadding(0, dp(8), 0, dp(14));

        Button register = new Button(this);
        register.setText("Создать аккаунт");
        register.setTextColor(Color.WHITE);
        register.setTextSize(15);
        register.setAllCaps(false);
        register.setTypeface(typefaceFor(Typeface.BOLD));
        setRoundedBg(register, accent, 14);

        Button login = new Button(this);
        login.setText("Войти");
        login.setTextColor(dialogInk);
        login.setTextSize(15);
        login.setAllCaps(false);
        login.setTypeface(typefaceFor(Typeface.BOLD));
        setRoundedBg(login, Color.rgb(232, 236, 239), 14);

        Button offline = new Button(this);
        offline.setText(firstLaunch ? "Продолжить офлайн" : "Закрыть");
        offline.setTextColor(dialogMuted);
        offline.setTextSize(14);
        offline.setAllCaps(false);
        offline.setTypeface(typefaceFor(Typeface.NORMAL));
        setRoundedBg(offline, Color.TRANSPARENT, 14);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(18));
        panel.setBackground(roundedBg(Color.WHITE, 22));
        panel.addView(title, matchWrap());
        panel.addView(message, matchWrap());
        panel.addView(fields, matchWrap());
        panel.addView(register, matchWrapWithTop(14));
        panel.addView(login, matchWrapWithTop(8));
        if (!firstLaunch) {
            panel.addView(offline, matchWrapWithTop(4));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(panel, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(!firstLaunch);
        dialog.setContentView(scroll);

        register.setOnClickListener(v -> submitAccount(dialog, true, contact, password, activationKey, fullName, group, course));
        login.setOnClickListener(v -> submitAccount(dialog, false, contact, password, activationKey, fullName, group, course));
        offline.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
    }

    private void showAccountInfoDialog() {
        int dialogInk = Color.rgb(20, 24, 28);
        int dialogMuted = Color.rgb(92, 101, 112);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(18));
        panel.setBackground(roundedBg(Color.WHITE, 22));
        panel.addView(text("Аккаунт", 22, Typeface.BOLD, dialogInk), matchWrap());
        TextView message = text("Вы вошли в аккаунт. Результаты прохождений отправляются на сервер.", 14, Typeface.NORMAL, dialogMuted);
        message.setPadding(0, dp(8), 0, dp(14));
        panel.addView(message, matchWrap());
        panel.addView(accountInfoLine("Пользователь", profileDisplayName(), dialogInk, dialogMuted), matchWrapWithTop(6));
        panel.addView(accountInfoLine("Контакт", prefs.getString(KEY_ACCOUNT_CONTACT, ""), dialogInk, dialogMuted), matchWrapWithTop(6));
        panel.addView(accountInfoLine("Ключ", prefs.getString(KEY_ACTIVATION_KEY, ""), dialogInk, dialogMuted), matchWrapWithTop(6));
        panel.addView(accountInfoLine("Группа", prefs.getString(KEY_PROFILE_GROUP, ""), dialogInk, dialogMuted), matchWrapWithTop(6));
        panel.addView(accountInfoLine("Курс", normalizeCourse(prefs.getString(KEY_PROFILE_COURSE, "")) + " курс", dialogInk, dialogMuted), matchWrapWithTop(6));

        Button switchAccount = new Button(this);
        switchAccount.setText("Сменить аккаунт");
        switchAccount.setTextColor(Color.WHITE);
        switchAccount.setTextSize(15);
        switchAccount.setAllCaps(false);
        switchAccount.setTypeface(typefaceFor(Typeface.BOLD));
        setRoundedBg(switchAccount, accent, 14);

        Button logout = new Button(this);
        logout.setText("Выйти");
        logout.setTextColor(dialogInk);
        logout.setTextSize(15);
        logout.setAllCaps(false);
        logout.setTypeface(typefaceFor(Typeface.BOLD));
        setRoundedBg(logout, Color.rgb(232, 236, 239), 14);

        Button close = new Button(this);
        close.setText("Закрыть");
        close.setTextColor(dialogMuted);
        close.setTextSize(14);
        close.setAllCaps(false);
        close.setTypeface(typefaceFor(Typeface.NORMAL));
        setRoundedBg(close, Color.TRANSPARENT, 14);

        panel.addView(switchAccount, matchWrapWithTop(16));
        panel.addView(logout, matchWrapWithTop(8));
        panel.addView(close, matchWrapWithTop(4));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(panel);
        switchAccount.setOnClickListener(v -> {
            dialog.dismiss();
            showAccountDialog(false);
        });
        logout.setOnClickListener(v -> {
            clearAccount();
            dialog.dismiss();
            showHome();
            handler.postDelayed(() -> showAccountDialog(true), 200);
        });
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9f);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
    }

    private LinearLayout accountInfoLine(String label, String value, int labelColor, int valueColor) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(label, 12, Typeface.BOLD, valueColor);
        TextView body = text(firstNonEmpty(value, "Не указано"), 15, Typeface.NORMAL, labelColor);
        body.setPadding(0, dp(2), 0, 0);
        line.addView(title, matchWrap());
        line.addView(body, matchWrap());
        return line;
    }

    private void clearAccount() {
        prefs.edit()
                .remove(KEY_ACCOUNT_CONTACT)
                .remove(KEY_ACCOUNT_TOKEN)
                .remove(KEY_ACCOUNT_ID)
                .remove(KEY_ACTIVATION_KEY)
                .apply();
        ReminderReceiver.cancel(this);
    }

    private EditText dialogInput(String hint, String value, int color) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setText(value == null ? "" : value);
        input.setTextColor(color);
        input.setHintTextColor(Color.rgb(128, 138, 148));
        input.setTypeface(typefaceFor(Typeface.NORMAL));
        input.setTextSize(15);
        input.setPadding(dp(14), dp(8), dp(14), dp(8));
        input.setBackground(roundedBg(Color.rgb(247, 248, 250), 14));
        return input;
    }

    private TextView dialogLabel(String value, int color) {
        TextView label = text(value, 13, Typeface.BOLD, color);
        label.setPadding(dp(4), 0, dp(4), 0);
        return label;
    }

    private Spinner dialogSpinner(String[] options, String selected) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(roundedBg(Color.rgb(247, 248, 250), 14));
        spinner.setPadding(dp(10), 0, dp(10), 0);
        int index = indexOf(options, selected);
        if (index >= 0) {
            spinner.setSelection(index);
        }
        return spinner;
    }

    private int indexOf(String[] options, String value) {
        if (value == null) {
            return -1;
        }
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(value.trim())) {
                return i;
            }
        }
        return -1;
    }

    private void submitAccount(Dialog dialog, boolean register, EditText contact, EditText password, EditText activationKey,
                               EditText fullName, Spinner group, Spinner course) {
        String contactValue = contact.getText().toString().trim();
        String passwordValue = password.getText().toString();
        String activationKeyValue = normalizeActivationKey(activationKey.getText().toString());
        String fullNameValue = fullName.getText().toString().trim();
        String groupValue = String.valueOf(group.getSelectedItem()).trim();
        String courseValue = normalizeCourse(String.valueOf(course.getSelectedItem()));

        if (contactValue.isEmpty() || passwordValue.isEmpty()) {
            Toast.makeText(this, "Укажите номер телефона и пароль", Toast.LENGTH_SHORT).show();
            return;
        }
        String contactError = validateContact(contactValue);
        if (!contactError.isEmpty()) {
            Toast.makeText(this, contactError, Toast.LENGTH_LONG).show();
            return;
        }
        if (register && (activationKeyValue.isEmpty() || fullNameValue.isEmpty() || groupValue.isEmpty() || courseValue.isEmpty())) {
            Toast.makeText(this, "Для регистрации заполните ключ, ФИО, группу и курс", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, register ? "Создаем аккаунт..." : "Входим...", Toast.LENGTH_SHORT).show();

        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("contact", contactValue);
                body.put("password", passwordValue);
                if (register) {
                    body.put("fullName", fullNameValue);
                    body.put("group", groupValue);
                    body.put("course", courseValue);
                    body.put("activationKey", activationKeyValue);
                }
                JSONObject response = postJson(register ? "/api/register" : "/api/login", body);
                saveAccount(response, contactValue, fullNameValue, groupValue, courseValue);
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(this, register ? "Аккаунт создан" : "Вход выполнен", Toast.LENGTH_SHORT).show();
                    setupStudyReminders();
                    showHome();
                    syncUnsyncedHistory();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, accountErrorMessage(e), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void saveAccount(JSONObject response, String contact, String fullName, String group, String course) {
        JSONObject user = response.optJSONObject("user");
        SharedPreferences.Editor edit = prefs.edit();
        edit.putString(KEY_ACCOUNT_CONTACT, contact);
        edit.putString(KEY_ACCOUNT_TOKEN, firstNonEmpty(response.optString("token", ""), response.optString("accessToken", "")));
        edit.putString(KEY_ACCOUNT_ID, firstNonEmpty(
                response.optString("userId", ""),
                user == null ? "" : firstNonEmpty(user.optString("id", ""), user.optString("userId", ""))));
        edit.putString(KEY_PROFILE_NAME, firstNonEmpty(
                user == null ? "" : firstNonEmpty(user.optString("fullName", ""), user.optString("name", "")),
                fullName,
                profileName(),
                contact));
        edit.putString(KEY_PROFILE_GROUP, firstNonEmpty(user == null ? "" : user.optString("group", ""), group));
        edit.putString(KEY_PROFILE_COURSE, normalizeCourse(firstNonEmpty(user == null ? "" : user.optString("course", ""), course)));
        edit.putString(KEY_ACTIVATION_KEY, user == null ? "" : user.optString("activationKey", ""));
        edit.apply();
    }

    private void showHistoryDrawer() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(16));
        panel.setBackgroundColor(bg);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("История", 24, Typeface.BOLD, ink);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button close = smallButton("×");
        close.setTextSize(20);
        close.setOnClickListener(v -> dialog.dismiss());
        top.addView(close, new LinearLayout.LayoutParams(dp(44), dp(40)));
        panel.addView(top, matchWrap());

        LinearLayout historyContent = new LinearLayout(this);
        historyContent.setOrientation(LinearLayout.VERTICAL);
        addHistory(historyContent, dialog);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.addView(historyContent, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f));

        TextView name = text(profileDisplayName(), 15, Typeface.BOLD, ink);
        name.setPadding(dp(2), dp(12), dp(2), 0);
        panel.addView(name, matchWrap());

        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        dialog.setOnShowListener(d -> {
            Window shownWindow = dialog.getWindow();
            if (shownWindow != null) {
                shownWindow.setBackgroundDrawable(new ColorDrawable(bg));
                WindowManager.LayoutParams params = shownWindow.getAttributes();
                params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.84f);
                params.height = WindowManager.LayoutParams.MATCH_PARENT;
                params.gravity = Gravity.START | Gravity.TOP;
                shownWindow.setAttributes(params);
            }
            panel.setTranslationX(-getResources().getDisplayMetrics().widthPixels * 0.45f);
            panel.animate().translationX(0f).setDuration(220).start();
        });
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(bg));
        }
        dialog.show();
    }

    private void addHistory(LinearLayout root, Dialog drawer) {
        JSONArray history = loadHistory();
        TextView title = text("История завершенных тестов", 19, Typeface.BOLD, ink);
        title.setPadding(dp(2), dp(28), dp(2), dp(8));
        root.addView(title, matchWrap());

        if (history.length() == 0) {
            LinearLayout empty = card();
            empty.addView(text("Пока нет завершенных попыток.", 15, Typeface.NORMAL, muted), matchWrap());
            root.addView(empty, matchWrapWithTop(4));
            return;
        }

        TextView summary = text(historySummary(history), 14, Typeface.NORMAL, muted);
        summary.setPadding(dp(2), 0, dp(2), dp(8));
        root.addView(summary, matchWrap());

        int count = Math.min(8, history.length());
        for (int i = 0; i < count; i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null) {
                continue;
            }

            LinearLayout row = card();
            TextView line = text(
                    item.optString("title", "Тест") + " - " +
                            item.optInt("correct") + "/" + item.optInt("total") +
                            " (" + item.optInt("percent") + "%)",
                    16,
                    Typeface.BOLD,
                    ink);
            row.addView(line, matchWrap());

            String modeText = item.optString("modeTitle", "");
            String dateLine = item.optString("date", "");
            if (!modeText.isEmpty()) {
                dateLine = modeText + " · " + dateLine;
            }
            TextView date = text(dateLine, 13, Typeface.NORMAL, muted);
            date.setPadding(0, dp(4), 0, 0);
            row.addView(date, matchWrap());
            if (item.has("correctionCorrect")) {
                TextView correction = text(
                        "После исправления ошибок: " +
                                item.optInt("afterCorrectionCorrect") + "/" + item.optInt("afterCorrectionTotal") +
                                " (" + item.optInt("afterCorrectionPercent") + "%)",
                        13,
                        Typeface.BOLD,
                        accent);
                correction.setPadding(0, dp(6), 0, 0);
                row.addView(correction, matchWrap());
            }
            JSONObject historyItem = item;
            row.setOnClickListener(v -> {
                if (drawer != null) {
                    drawer.dismiss();
                }
                showHistoryDetail(historyItem);
            });
            root.addView(row, matchWrapWithTop(8));
        }
    }

    private String historySummary(JSONArray history) {
        int best = 0;
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item != null) {
                best = Math.max(best, item.optInt("percent", 0));
            }
        }
        return "Попыток: " + history.length() + " · лучший результат: " + best + "%";
    }

    private void showHistoryDetail(JSONObject item) {
        LinearLayout root = baseRoot();

        Button back = secondaryButton("Назад");
        back.setOnClickListener(v -> showHome());
        root.addView(back, matchWrap());

        TextView title = text(item.optString("title", "Тест"), 28, Typeface.BOLD, ink);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setPadding(0, dp(20), 0, dp(10));
        root.addView(title, matchWrap());

        String summaryText = "Первоначально: " +
                item.optInt("correct") + "/" + item.optInt("total") +
                " (" + item.optInt("percent") + "%)";
        if (item.has("correctionCorrect")) {
            summaryText += "\nПосле исправления ошибок: " +
                    item.optInt("afterCorrectionCorrect") + "/" + item.optInt("afterCorrectionTotal") +
                    " (" + item.optInt("afterCorrectionPercent") + "%)" +
                    "\nИсправлено отдельно: " +
                    item.optInt("correctionCorrect") + "/" + item.optInt("correctionTotal") +
                    " (" + item.optInt("correctionPercent") + "%)";
        }
        String modeText = item.optString("modeTitle", "");
        if (!modeText.isEmpty()) {
            summaryText += "\nРежим: " + modeText;
        }
        summaryText += "\n" + item.optString("date", "");
        TextView summary = text(
                summaryText,
                18,
                Typeface.BOLD,
                accent);
        summary.setGravity(Gravity.CENTER_HORIZONTAL);
        summary.setPadding(0, 0, 0, dp(18));
        root.addView(summary, matchWrap());

        JSONArray details = item.optJSONArray("details");
        if (details == null || details.length() == 0) {
            LinearLayout empty = card();
            empty.addView(text("Для этой старой записи подробный отчет не сохранен.", 15, Typeface.NORMAL, muted), matchWrap());
            root.addView(empty, matchWrapWithTop(8));
            setScrollable(root);
            return;
        }

        TextView detailsTitle = text("Разбор ответов", 22, Typeface.BOLD, ink);
        detailsTitle.setPadding(dp(2), dp(8), dp(2), dp(10));
        root.addView(detailsTitle, matchWrap());

        for (int i = 0; i < details.length(); i++) {
            JSONObject detail = details.optJSONObject(i);
            if (detail == null) {
                continue;
            }
            addDetailCard(
                    root,
                    i + 1,
                    detail.optBoolean("ok", false),
                    detail.optString("question", ""),
                    detail.optString("selected", "нет ответа"),
                    detail.optString("correct", ""));
        }

        JSONArray correctionDetails = item.optJSONArray("correctionDetails");
        if (correctionDetails != null && correctionDetails.length() > 0) {
            TextView correctionTitle = text("Разбор исправления ошибок", 22, Typeface.BOLD, ink);
            correctionTitle.setPadding(dp(2), dp(22), dp(2), dp(10));
            root.addView(correctionTitle, matchWrap());
            for (int i = 0; i < correctionDetails.length(); i++) {
                JSONObject detail = correctionDetails.optJSONObject(i);
                if (detail == null) {
                    continue;
                }
                addDetailCard(
                        root,
                        i + 1,
                        detail.optBoolean("ok", false),
                        detail.optString("question", ""),
                        detail.optString("selected", "нет ответа"),
                        detail.optString("correct", ""));
            }
        }
        setScrollable(root);
    }

    private void toggleTheme() {
        darkMode = !darkMode;
        prefs.edit().putBoolean(KEY_DARK, darkMode).apply();
        applyPalette();
        if (session == null) {
            showHome();
        } else {
            showQuestion();
        }
    }

    private void showModeDialog(TestBase test) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(18));
        panel.setBackground(roundedBg(card, 22));

        TextView title = text(test.title, 24, Typeface.BOLD, ink);
        panel.addView(title, matchWrap());

        TextView subtitle = text(test.questions.size() + " вопросов в базе", 14, Typeface.NORMAL, muted);
        subtitle.setPadding(0, dp(6), 0, dp(16));
        panel.addView(subtitle, matchWrap());

        Button normal = primaryButton("Обычный\nВсе вопросы, без ограничения времени");
        Button blitz = secondaryButton("Блиц\n30 вопросов, 1 минута на вопрос");
        panel.addView(normal, matchWrap());
        panel.addView(blitz, matchWrapWithTop(10));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(panel);
        normal.setOnClickListener(v -> {
            dialog.dismiss();
            startTest(test, MODE_NORMAL);
        });
        blitz.setOnClickListener(v -> {
            dialog.dismiss();
            startTest(test, MODE_BLITZ);
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.90f);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setAttributes(params);
        }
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
            Toast.makeText(this, "Ошибок нет", Toast.LENGTH_SHORT).show();
            return;
        }
        TestSession parent = session;
        TestSession review = new TestSession(parent.base, mistakes, parent.base.title + " - ошибки", false);
        review.mistakeReview = true;
        review.parentHistoryId = parent.mistakeReview ? parent.parentHistoryId : parent.historyId;
        review.initialCorrect = parent.mistakeReview ? parent.initialCorrect : parent.correct;
        review.initialTotal = parent.mistakeReview ? parent.initialTotal : parent.questions.size();
        review.initialPercent = Math.round((review.initialCorrect * 100f) / Math.max(1, review.initialTotal));
        session = review;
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

    private List<Integer> answeredIndexes() {
        List<Integer> indexes = new ArrayList<>();
        if (session == null) {
            return indexes;
        }
        for (int i = 0; i < session.questions.size(); i++) {
            if (session.selectedAnswers[i] >= 0) {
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
        currentAnswerButtons.clear();

        Question q = session.questions.get(session.index);
        LinearLayout root = baseRoot();

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        Button back = smallButton("<");
        back.setOnClickListener(v -> confirmExitToHome());
        top.addView(back, new LinearLayout.LayoutParams(dp(48), dp(44)));

        TextView header = text(session.title + "  " + (session.index + 1) + "/" + session.questions.size(), 18, Typeface.BOLD, ink);
        header.setGravity(Gravity.CENTER);
        top.addView(header, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button theme = iconButton(themeIcon());
        theme.setOnClickListener(v -> toggleTheme());
        top.addView(theme, new LinearLayout.LayoutParams(dp(48), dp(44)));
        root.addView(top, matchWrap());

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(0, dp(8), 0, 0);
        int wrongCount = wrongAnsweredIndexes().size();
        Button mistakes = statButton("Неверно: " + wrongCount, wrongCount > 0 ? wrong : muted);
        mistakes.setOnClickListener(v -> showCurrentMistakesDialog());
        stats.addView(mistakes, new LinearLayout.LayoutParams(0, dp(38), 1f));
        Button answers = statButton("Ответы", accent);
        answers.setOnClickListener(v -> showAnsweredQuestionsDialog());
        stats.addView(answers, new LinearLayout.LayoutParams(dp(92), dp(38)));
        TextView score = text("Верно: " + session.correct, 14, Typeface.BOLD, accent);
        score.setGravity(Gravity.END);
        stats.addView(score, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (session.isBlitz()) {
            if (session.timerQuestionIndex != session.index) {
                session.secondsLeft = BLITZ_SECONDS_PER_QUESTION;
                session.timerQuestionIndex = session.index;
            }
            TextView timer = text("60 сек", 14, Typeface.BOLD, wrong);
            timer.setGravity(Gravity.END);
            LinearLayout.LayoutParams timerParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            timerParams.leftMargin = dp(10);
            stats.addView(timer, timerParams);
            session.timerView = timer;
        }
        root.addView(stats, matchWrap());

        ThinProgressView progress = new ThinProgressView(this, session.index, session.questions.size());
        root.addView(progress, matchWrapWithTop(12));

        if (!q.section.isEmpty()) {
            TextView section = text(q.section, 13, Typeface.BOLD, accent);
            section.setPadding(dp(2), dp(20), dp(2), dp(6));
            root.addView(section, matchWrap());
        }

        LinearLayout questionCard = card();
        TextView question = text(q.text, 22, Typeface.BOLD, ink);
        question.setSingleLine(false);
        question.setHorizontallyScrolling(false);
        question.setLineSpacing(0, 1.08f);
        questionCard.addView(question, matchWrap());
        root.addView(questionCard, matchWrapWithTop(10));

        for (int i = 0; i < q.options.size(); i++) {
            final int optionIndex = i;
            Button answer = answerButton(letterFor(i) + ") " + q.options.get(i));
            answer.setOnClickListener(v -> answer(optionIndex));
            currentAnswerButtons.add(answer);
            root.addView(answer, matchWrapWithTop(10));
        }

        setScrollable(root);
        startQuestionTimer();
    }

    private void answer(int selected) {
        if (session == null || session.answerLocked) {
            return;
        }

        cancelQuestionTimer();
        session.answerLocked = true;
        Question q = session.questions.get(session.index);
        session.selectedAnswers[session.index] = selected;
        for (Button button : currentAnswerButtons) {
            button.setEnabled(false);
        }

        Button selectedButton = currentAnswerButtons.get(selected);
        selectedButton.setTextColor(Color.WHITE);

        if (selected == q.correctIndex) {
            setRoundedBg(selectedButton, correct, 14);
            session.correct++;
            Toast.makeText(this, "Верно", Toast.LENGTH_SHORT).show();
            handler.postDelayed(this::nextQuestion, 450);
            return;
        }

        setRoundedBg(selectedButton, wrong, 14);
        handler.postDelayed(() -> showWrongDialog(selected, q), 450);
    }

    private void startQuestionTimer() {
        if (session == null || !session.isBlitz()) {
            return;
        }
        updateTimerText();
        questionTimer = new Runnable() {
            @Override
            public void run() {
                if (session == null || !session.isBlitz() || session.answerLocked || session.index >= session.questions.size()) {
                    return;
                }
                session.secondsLeft--;
                updateTimerText();
                if (session.secondsLeft <= 0) {
                    session.answerLocked = true;
                    Toast.makeText(MainActivity.this, "Время вышло", Toast.LENGTH_SHORT).show();
                    handler.postDelayed(MainActivity.this::nextQuestion, 350);
                    return;
                }
                handler.postDelayed(this, 1000);
            }
        };
        handler.postDelayed(questionTimer, 1000);
    }

    private void updateTimerText() {
        if (session != null && session.timerView != null) {
            session.timerView.setText(session.secondsLeft + " сек");
        }
    }

    private void cancelQuestionTimer() {
        if (questionTimer != null) {
            handler.removeCallbacks(questionTimer);
            questionTimer = null;
        }
        if (session != null) {
            session.timerView = null;
        }
    }

    private void showWrongDialog(int selected, Question q) {
        String selectedText = letterFor(selected) + ") " + q.options.get(selected);
        String correctText = letterFor(q.correctIndex) + ") " + q.options.get(q.correctIndex);
        String reason = wrongReason(q, selected);

        new AlertDialog.Builder(this)
                .setTitle("Ответ неверный")
                .setMessage("Вы выбрали: " + selectedText + "\n\n" + reason + "\n\nПравильный вариант: " + correctText)
                .setPositiveButton("Дальше", (dialog, which) -> nextQuestion())
                .setCancelable(false)
                .show();
    }

    private void showCurrentMistakesDialog() {
        List<Integer> indexes = wrongAnsweredIndexes();
        if (indexes.isEmpty()) {
            Toast.makeText(this, "Ошибок пока нет", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(16));
        root.setBackgroundColor(bg);

        TextView title = text("Ошибки в этой попытке", 24, Typeface.BOLD, ink);
        root.addView(title, matchWrap());

        TextView subtitle = text("Можно перечитать уже допущенные ошибки, не дожидаясь конца теста.", 14, Typeface.NORMAL, muted);
        subtitle.setPadding(0, dp(6), 0, dp(12));
        root.addView(subtitle, matchWrap());

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int index : indexes) {
            addMistakePreviewCard(list, index);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Button close = secondaryButton("Закрыть");
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close, matchWrapWithTop(12));
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(bg));
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            params.height = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            window.setAttributes(params);
        }
    }

    private void addMistakePreviewCard(LinearLayout root, int index) {
        Question q = session.questions.get(index);
        int selected = session.selectedAnswers[index];
        String selectedText = selected >= 0 && selected < q.options.size()
                ? letterFor(selected) + ") " + q.options.get(selected)
                : "нет ответа";
        String correctText = letterFor(q.correctIndex) + ") " + q.options.get(q.correctIndex);

        LinearLayout item = card();
        TextView status = text((index + 1) + ". Неверно", 16, Typeface.BOLD, wrong);
        item.addView(status, matchWrap());

        TextView question = text(q.text, 15, Typeface.BOLD, ink);
        question.setPadding(0, dp(8), 0, dp(8));
        item.addView(question, matchWrap());

        TextView yourAnswer = text("Ваш ответ: " + selectedText, 14, Typeface.NORMAL, wrong);
        item.addView(yourAnswer, matchWrap());

        TextView rightAnswer = text("Правильный ответ: " + correctText, 14, Typeface.NORMAL, correct);
        rightAnswer.setPadding(0, dp(6), 0, 0);
        item.addView(rightAnswer, matchWrap());

        TextView reason = text("Почему: " + wrongReason(q, selected), 14, Typeface.NORMAL, muted);
        reason.setPadding(0, dp(6), 0, 0);
        item.addView(reason, matchWrap());

        root.addView(item, matchWrapWithTop(8));
    }

    private void showAnsweredQuestionsDialog() {
        List<Integer> indexes = answeredIndexes();
        if (indexes.isEmpty()) {
            Toast.makeText(this, "Ответов пока нет", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(16));
        root.setBackgroundColor(bg);

        TextView title = text("Ответы в этой попытке", 24, Typeface.BOLD, ink);
        root.addView(title, matchWrap());

        TextView subtitle = text("Здесь только уже отвеченные вопросы: правильные и неправильные.", 14, Typeface.NORMAL, muted);
        subtitle.setPadding(0, dp(6), 0, dp(12));
        root.addView(subtitle, matchWrap());

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int index : indexes) {
            addAnsweredPreviewCard(list, index);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f));

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Button close = secondaryButton("Закрыть");
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close, matchWrapWithTop(12));
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(bg));
            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            params.height = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            window.setAttributes(params);
        }
    }

    private void addAnsweredPreviewCard(LinearLayout root, int index) {
        Question q = session.questions.get(index);
        int selected = session.selectedAnswers[index];
        boolean ok = selected == q.correctIndex;
        String selectedText = selected >= 0 && selected < q.options.size()
                ? letterFor(selected) + ") " + q.options.get(selected)
                : "нет ответа";
        String correctText = letterFor(q.correctIndex) + ") " + q.options.get(q.correctIndex);

        LinearLayout item = card();
        TextView status = text((index + 1) + ". " + (ok ? "Верно" : "Неверно"), 16, Typeface.BOLD, ok ? correct : wrong);
        item.addView(status, matchWrap());

        TextView question = text(q.text, 15, Typeface.BOLD, ink);
        question.setPadding(0, dp(8), 0, dp(8));
        item.addView(question, matchWrap());

        TextView yourAnswer = text("Ваш ответ: " + selectedText, 14, Typeface.NORMAL, ok ? correct : wrong);
        item.addView(yourAnswer, matchWrap());

        if (!ok) {
            TextView rightAnswer = text("Правильный ответ: " + correctText, 14, Typeface.NORMAL, correct);
            rightAnswer.setPadding(0, dp(6), 0, 0);
            item.addView(rightAnswer, matchWrap());

            TextView reason = text("Почему: " + wrongReason(q, selected), 14, Typeface.NORMAL, muted);
            reason.setPadding(0, dp(6), 0, 0);
            item.addView(reason, matchWrap());
        }

        root.addView(item, matchWrapWithTop(8));
    }

    private String wrongReason(Question q, int selected) {
        if (selected >= 0 && selected < q.wrongExplanations.size()) {
            return q.wrongExplanations.get(selected);
        }
        return q.explanation;
    }

    private void nextQuestion() {
        if (session == null) {
            showHome();
            return;
        }
        session.index++;
        showQuestion();
    }

    private void showResult() {
        if (session == null) {
            showHome();
            return;
        }
        cancelQuestionTimer();

        LinearLayout root = baseRoot();
        int total = session.questions.size();
        int percent = Math.round((session.correct * 100f) / Math.max(1, total));
        if (session.mistakeReview && !session.savedHistory) {
            updateHistoryCorrection(session.parentHistoryId, session.correct, total, percent);
            session.savedHistory = true;
        } else if (session.saveToHistory && !session.savedHistory) {
            session.historyId = saveHistory(session.title, session.correct, total, percent);
            session.savedHistory = true;
        }
        List<Question> mistakes = wrongQuestions();

        TextView title = text(session.mistakeReview ? "Ошибки разобраны" : "Готово", 30, Typeface.BOLD, ink);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title, matchWrap());

        if (session.mistakeReview) {
            int afterCorrect = Math.min(session.initialTotal, session.initialCorrect + session.correct);
            int afterPercent = Math.round((afterCorrect * 100f) / Math.max(1, session.initialTotal));
            LinearLayout summary = card();
            TextView first = text(
                    "Первоначально: " + session.initialCorrect + "/" + session.initialTotal +
                            " (" + session.initialPercent + "%)",
                    16,
                    Typeface.BOLD,
                    ink);
            summary.addView(first, matchWrap());
            TextView fixed = text(
                    "Исправление ошибок: " + session.correct + "/" + total +
                            " (" + percent + "%)",
                    16,
                    Typeface.BOLD,
                    accent);
            fixed.setPadding(0, dp(8), 0, 0);
            summary.addView(fixed, matchWrap());
            TextView after = text(
                    "После исправления: " + afterCorrect + "/" + session.initialTotal +
                            " (" + afterPercent + "%)",
                    16,
                    Typeface.BOLD,
                    correct);
            after.setPadding(0, dp(8), 0, 0);
            summary.addView(after, matchWrap());
            root.addView(summary, matchWrapWithTop(12));
        }

        ScoreRingView ring = new ScoreRingView(this, percent, session.correct, total);
        root.addView(ring, matchWrapWithTop(14));

        Button again = primaryButton("Пройти " + session.base.title + " заново");
        again.setOnClickListener(v -> startTest(session.base, session.modeId));
        root.addView(again, matchWrapWithTop(10));

        if (!mistakes.isEmpty()) {
            Button review = secondaryButton("Повторить ошибки (" + mistakes.size() + ")");
            review.setOnClickListener(v -> startMistakeReview());
            root.addView(review, matchWrapWithTop(10));
        }

        Button home = secondaryButton("Выбрать другую базу");
        home.setOnClickListener(v -> showHome());
        root.addView(home, matchWrapWithTop(10));

        addResultDetails(root);

        setScrollable(root);
    }

    private void addResultDetails(LinearLayout root) {
        TextView title = text("Разбор ответов", 22, Typeface.BOLD, ink);
        title.setPadding(dp(2), dp(28), dp(2), dp(10));
        root.addView(title, matchWrap());

        for (int i = 0; i < session.questions.size(); i++) {
            Question q = session.questions.get(i);
            int selected = session.selectedAnswers[i];
            boolean ok = selected == q.correctIndex;
            String selectedText = selected >= 0 && selected < q.options.size()
                    ? letterFor(selected) + ") " + q.options.get(selected)
                    : "нет ответа";
            String correctText = letterFor(q.correctIndex) + ") " + q.options.get(q.correctIndex);
            addDetailCard(root, i + 1, ok, q.text, selectedText, correctText);
        }
    }

    private void addDetailCard(LinearLayout root, int number, boolean ok, String questionText, String selectedText, String correctText) {
        LinearLayout item = card();
        TextView status = text(number + ". " + (ok ? "Верно" : "Неверно"), 16, Typeface.BOLD, ok ? correct : wrong);
        item.addView(status, matchWrap());

        TextView question = text(questionText, 15, Typeface.BOLD, ink);
        question.setPadding(0, dp(8), 0, dp(8));
        item.addView(question, matchWrap());

        TextView yourAnswer = text("Ваш ответ: " + selectedText, 14, Typeface.NORMAL, ok ? correct : wrong);
        item.addView(yourAnswer, matchWrap());

        if (!ok && correctText.length() > 0) {
            TextView rightAnswer = text("Правильный ответ: " + correctText, 14, Typeface.NORMAL, correct);
            rightAnswer.setPadding(0, dp(6), 0, 0);
            item.addView(rightAnswer, matchWrap());
        }

        root.addView(item, matchWrapWithTop(8));
    }

    @Override
    public void onBackPressed() {
        if (session == null) {
            super.onBackPressed();
        } else {
            confirmExitToHome();
        }
    }

    private void confirmExitToHome() {
        if (!shouldConfirmExitToHome()) {
            showHome();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Выйти на главную?")
                .setMessage("Текущая попытка не завершена. Если выйти, прогресс этой попытки не сохранится.")
                .setPositiveButton("Выйти", (dialog, which) -> showHome())
                .setNegativeButton("Остаться", null)
                .show();
    }

    private boolean shouldConfirmExitToHome() {
        return session != null && session.index < session.questions.size();
    }

    private JSONArray loadHistory() {
        try {
            return new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private String saveHistory(String title, int correctCount, int total, int percent) {
        JSONArray oldHistory = loadHistory();
        JSONArray newHistory = new JSONArray();
        JSONObject item = new JSONObject();
        String id = "attempt-" + System.currentTimeMillis();
        try {
            item.put("id", id);
            item.put("title", title);
            item.put("correct", correctCount);
            item.put("total", total);
            item.put("percent", percent);
            item.put("mode", session != null ? session.modeId : MODE_NORMAL);
            item.put("modeTitle", session != null ? session.modeTitle : modeTitleFor(MODE_NORMAL));
            item.put("date", new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date()));
            item.put("details", buildHistoryDetails());
            item.put("synced", false);
            newHistory.put(item);
            for (int i = 0; i < oldHistory.length() && i < 29; i++) {
                newHistory.put(oldHistory.get(i));
            }
            prefs.edit().putString(KEY_HISTORY, newHistory.toString()).apply();
            syncHistoryItemAsync(item);
        } catch (Exception ignored) {
            // History is a convenience feature; test completion should never fail because of it.
        }
        return id;
    }

    private void updateHistoryCorrection(String id, int correctCount, int total, int percent) {
        if (id == null || id.isEmpty()) {
            return;
        }
        JSONArray history = loadHistory();
        try {
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item == null || !id.equals(item.optString("id", ""))) {
                    continue;
                }
                int afterCorrect = Math.min(item.optInt("total", total), item.optInt("correct", 0) + correctCount);
                int afterTotal = item.optInt("total", total);
                int afterPercent = Math.round((afterCorrect * 100f) / Math.max(1, afterTotal));
                item.put("correctionCorrect", correctCount);
                item.put("correctionTotal", total);
                item.put("correctionPercent", percent);
                item.put("afterCorrectionCorrect", afterCorrect);
                item.put("afterCorrectionTotal", afterTotal);
                item.put("afterCorrectionPercent", afterPercent);
                item.put("correctionDate", new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date()));
                item.put("correctionDetails", buildHistoryDetails());
                item.put("synced", false);
                prefs.edit().putString(KEY_HISTORY, history.toString()).apply();
                syncHistoryItemAsync(item);
                return;
            }
        } catch (Exception ignored) {
            // History is a convenience feature; correction completion should never fail because of it.
        }
    }

    private JSONArray buildHistoryDetails() throws Exception {
        JSONArray details = new JSONArray();
        if (session == null) {
            return details;
        }
        for (int i = 0; i < session.questions.size(); i++) {
            Question q = session.questions.get(i);
            int selected = session.selectedAnswers[i];
            boolean ok = selected == q.correctIndex;
            JSONObject item = new JSONObject();
            item.put("question", q.text);
            item.put("ok", ok);
            item.put("selected", selected >= 0 && selected < q.options.size()
                    ? letterFor(selected) + ") " + q.options.get(selected)
                    : "нет ответа");
            item.put("correct", letterFor(q.correctIndex) + ") " + q.options.get(q.correctIndex));
            details.put(item);
        }
        return details;
    }

    private List<TestBase> loadTests() throws Exception {
        String json = null;
        String downloaded = readDownloadedTests();
        if (downloaded != null) {
            try {
                JSONObject downloadedRoot = new JSONObject(downloaded);
                if (isHistoryTestsRoot(downloadedRoot)) {
                    json = downloaded;
                } else {
                    deleteFile(DOWNLOADED_TESTS_FILE);
                }
            } catch (Exception ignored) {
                deleteFile(DOWNLOADED_TESTS_FILE);
            }
        }
        if (json == null) {
            json = readAsset("tests.json");
        }
        return parseTests(new JSONObject(json));
    }

    private boolean isHistoryTestsRoot(JSONObject root) {
        JSONArray arr = root.optJSONArray("tests");
        if (arr == null || arr.length() != 1) {
            return false;
        }
        JSONObject test = arr.optJSONObject(0);
        return test != null && HISTORY_TEST_ID.equals(test.optString("id", ""));
    }

    private List<TestBase> parseTests(JSONObject root) throws Exception {
        if (!isHistoryTestsRoot(root)) {
            throw new IOException("ожидалась база истории Казахстана");
        }
        JSONArray arr = root.getJSONArray("tests");
        List<TestBase> result = new ArrayList<>();

        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.getJSONObject(i);
            TestBase base = new TestBase(item.getString("id"), item.getString("title"));
            JSONArray questions = item.getJSONArray("questions");

            for (int qIndex = 0; qIndex < questions.length(); qIndex++) {
                JSONObject qObj = questions.getJSONObject(qIndex);
                Question q = new Question();
                q.section = qObj.optString("section", "");
                q.text = qObj.getString("text");
                q.correctIndex = qObj.getInt("correctIndex");
                q.explanation = qObj.getString("explanation");
                JSONArray wrongExplanations = qObj.optJSONArray("wrongExplanations");
                if (wrongExplanations != null) {
                    for (int reason = 0; reason < wrongExplanations.length(); reason++) {
                        q.wrongExplanations.add(wrongExplanations.getString(reason));
                    }
                }

                JSONArray options = qObj.getJSONArray("options");
                for (int opt = 0; opt < options.length(); opt++) {
                    q.options.add(options.getString(opt));
                }
                base.questions.add(q);
            }
            result.add(base);
        }
        return result;
    }

    private String readDownloadedTests() {
        try {
            InputStream input = openFileInput(DOWNLOADED_TESTS_FILE);
            try {
                return readAll(input);
            } finally {
                input.close();
            }
        } catch (FileNotFoundException ignored) {
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void saveDownloadedTests(String json) throws IOException {
        FileOutputStream output = openFileOutput(DOWNLOADED_TESTS_FILE, MODE_PRIVATE);
        try {
            output.write(json.getBytes(StandardCharsets.UTF_8));
        } finally {
            output.close();
        }
    }

    private String readAsset(String name) throws Exception {
        InputStream input = getAssets().open(name);
        try {
            return readAll(input);
        } finally {
            input.close();
        }
    }

    private String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private void downloadTestsFromServer() {
        Toast.makeText(this, "Скачиваем тесты...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                JSONObject response = getJson("/api/tests");
                if (!isHistoryTestsRoot(response)) {
                    throw new IOException("сервер вернул старую базу тестов");
                }
                saveDownloadedTests(response.toString());
                List<TestBase> downloaded = parseTests(response);
                String date = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date());
                prefs.edit().putString(KEY_TESTS_UPDATED, date).apply();
                runOnUiThread(() -> {
                    tests = downloaded;
                    Toast.makeText(this, "Тесты скачаны для оффлайна", Toast.LENGTH_SHORT).show();
                    showHome();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Не удалось скачать: " + shortError(e), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void syncUnsyncedHistory() {
        if (!hasOnlineAccount()) {
            return;
        }
        new Thread(() -> {
            JSONArray history = loadHistory();
            boolean changed = false;
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item == null || item.optBoolean("synced", false)) {
                    continue;
                }
                try {
                    postHistoryItem(item);
                    item.put("synced", true);
                    changed = true;
                } catch (Exception ignored) {
                    // Leave the item unsynced; the next launch or save will retry.
                }
            }
            if (changed) {
                prefs.edit().putString(KEY_HISTORY, history.toString()).apply();
            }
        }).start();
    }

    private void syncHistoryItemAsync(JSONObject item) {
        if (!hasOnlineAccount()) {
            return;
        }
        final String id = item.optString("id", "");
        new Thread(() -> {
            try {
                postHistoryItem(item);
                markHistorySynced(id);
            } catch (Exception ignored) {
                // Local history remains authoritative while the server is unavailable.
            }
        }).start();
    }

    private void postHistoryItem(JSONObject item) throws Exception {
        JSONObject body = new JSONObject();
        body.put("accountId", prefs.getString(KEY_ACCOUNT_ID, ""));
        body.put("contact", prefs.getString(KEY_ACCOUNT_CONTACT, ""));
        body.put("fullName", profileDisplayName());
        body.put("group", prefs.getString(KEY_PROFILE_GROUP, ""));
        body.put("course", prefs.getString(KEY_PROFILE_COURSE, ""));
        body.put("attempt", item);
        postJson("/api/results", body);
    }

    private void markHistorySynced(String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        JSONArray history = loadHistory();
        boolean changed = false;
        try {
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item != null && id.equals(item.optString("id", ""))) {
                    item.put("synced", true);
                    changed = true;
                    break;
                }
            }
            if (changed) {
                prefs.edit().putString(KEY_HISTORY, history.toString()).apply();
            }
        } catch (Exception ignored) {
        }
    }

    private JSONObject getJson(String path) throws Exception {
        return requestJson("GET", path, null);
    }

    private JSONObject postJson(String path, JSONObject body) throws Exception {
        return requestJson("POST", path, body);
    }

    private JSONObject requestJson(String method, String path, JSONObject body) throws Exception {
        URL url = new URL(serverUrl().replaceAll("/+$", "") + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        String token = prefs.getString(KEY_ACCOUNT_TOKEN, "");
        if (!token.isEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            OutputStream output = connection.getOutputStream();
            try {
                output.write(body.toString().getBytes(StandardCharsets.UTF_8));
            } finally {
                output.close();
            }
        }

        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
        String text = stream == null ? "" : readAll(stream);
        connection.disconnect();
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + (text.isEmpty() ? "" : ": " + text));
        }
        return text.isEmpty() ? new JSONObject() : new JSONObject(text);
    }

    private String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    private boolean isLegacyOfflineName(String value) {
        return "Офлайн пользователь".equalsIgnoreCase(value)
                || "Оффлайн пользователь".equalsIgnoreCase(value);
    }

    private String validateContact(String value) {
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

    private String phoneFieldValue() {
        String saved = prefs.getString(KEY_ACCOUNT_CONTACT, "").trim();
        return saved.isEmpty() ? "+7 " : saved;
    }

    private String normalizeServerUrl(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (isLegacyServerUrl(trimmed)) {
            return DEFAULT_SERVER_URL;
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://" + trimmed;
        }
        return trimmed.replaceAll("/+$", "");
    }

    private String normalizeActivationKey(String value) {
        return value == null ? "" : value.trim().replace(" ", "").toUpperCase(Locale.ROOT);
    }

    private String accountErrorMessage(Exception e) {
        String raw = e.getMessage() == null ? "" : e.getMessage();
        if (raw.contains("activation_key_required")) {
            return "Введите ключ активации";
        }
        if (raw.contains("activation_key_not_found")) {
            return "Ключ активации не найден";
        }
        if (raw.contains("activation_key_used")) {
            return "Этот ключ уже активирован";
        }
        if (raw.contains("activation_key_expired")) {
            return "Срок действия ключа истек";
        }
        if (raw.contains("activation_key_group_mismatch")) {
            return "Ключ не подходит для выбранной группы";
        }
        if (raw.contains("activation_required")) {
            return "Аккаунт не активирован. Зарегистрируйтесь с ключом активации";
        }
        if (raw.contains("user_exists")) {
            return "Такой аккаунт уже есть. Используйте вход";
        }
        if (raw.contains("bad_credentials")) {
            return "Неверный логин или пароль";
        }
        if (raw.contains("bad_contact_format")) {
            return "Проверьте номер телефона";
        }
        return "Сервер недоступен: " + shortError(e);
    }

    private boolean isLegacyServerUrl(String value) {
        String trimmed = value == null ? "" : value.trim().replaceAll("/+$", "");
        return trimmed.isEmpty()
                || "http://localhost:8080".equals(trimmed);
    }

    private String shortError(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isEmpty()) {
            message = e.toString();
        }
        return message.length() > 120 ? message.substring(0, 120) + "..." : message;
    }

    private void showFatalError(Exception e) {
        LinearLayout root = baseRoot();
        TextView title = text("Не удалось открыть тесты", 24, Typeface.BOLD, wrong);
        root.addView(title, matchWrap());
        TextView body = text(e.getMessage() == null ? e.toString() : e.getMessage(), 15, Typeface.NORMAL, ink);
        body.setPadding(0, dp(16), 0, 0);
        root.addView(body, matchWrap());
        setScrollable(root);
    }

    private LinearLayout baseRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(62), dp(18), dp(26));
        root.setBackgroundColor(bg);
        return root;
    }

    private void setScrollable(LinearLayout root) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg);
        root.setTranslationY(dp(10));
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        scroll.setAlpha(0.92f);
        setContentView(scroll);
        scroll.animate().alpha(1f).setDuration(240).setStartDelay(10).start();
        root.animate().translationY(0f).setDuration(240).setStartDelay(10).start();
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(16), dp(16), dp(16));
        layout.setBackground(roundedBg(card, 16));
        return layout;
    }

    private TextView text(String value, int sp, int style, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(typefaceFor(style));
        view.setIncludeFontPadding(true);
        return view;
    }

    private Button primaryButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(18);
        button.setTextColor(Color.WHITE);
        button.setTypeface(typefaceFor(Typeface.BOLD));
        button.setAllCaps(false);
        button.setMinHeight(dp(64));
        setRoundedBg(button, accent, 16);
        return button;
    }

    private Button secondaryButton(String value) {
        Button button = primaryButton(value);
        button.setTextColor(ink);
        setRoundedBg(button, secondary, 16);
        return button;
    }

    private Button answerButton(String value) {
        Button button = secondaryButton(value);
        button.setTextSize(16);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setMinHeight(dp(58));
        setRoundedBg(button, secondary, 14);
        return button;
    }

    private Button smallButton(String value) {
        Button button = secondaryButton(value);
        button.setTextSize(20);
        button.setPadding(0, 0, 0, dp(2));
        return button;
    }

    private Button iconButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(22);
        button.setTextColor(ink);
        button.setTypeface(typefaceFor(Typeface.BOLD));
        button.setAllCaps(false);
        button.setMinHeight(dp(44));
        button.setPadding(0, 0, 0, dp(2));
        button.setBackgroundColor(Color.TRANSPARENT);
        return button;
    }

    private Button statButton(String value, int color) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(14);
        button.setTextColor(color);
        button.setTypeface(typefaceFor(Typeface.BOLD));
        button.setAllCaps(false);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setMinHeight(dp(36));
        button.setBackgroundColor(Color.TRANSPARENT);
        return button;
    }

    private String themeIcon() {
        return darkMode ? "☀" : "☾";
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrapWithTop(int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(topDp);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundedBg(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private void setRoundedBg(View view, int color, int radiusDp) {
        view.setBackground(roundedBg(color, radiusDp));
    }

    private int resultColor(int percent) {
        if (percent < 60) {
            return wrong;
        }
        if (percent >= 85) {
            return correct;
        }
        return accent;
    }

    private String letterFor(int index) {
        return String.valueOf((char) ('A' + index));
    }

    private static String modeTitleFor(String modeId) {
        return MODE_BLITZ.equals(modeId) ? "Блиц" : "Обычный";
    }

    private static class TestBase {
        final String id;
        final String title;
        final List<Question> questions = new ArrayList<>();

        TestBase(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    private static class Question {
        String section;
        String text;
        List<String> options = new ArrayList<>();
        List<String> wrongExplanations = new ArrayList<>();
        int correctIndex;
        String explanation;
    }

    private static class TestSession {
        final TestBase base;
        final String title;
        final String modeId;
        final String modeTitle;
        final List<Question> questions;
        final boolean saveToHistory;
        int index = 0;
        int correct = 0;
        int secondsLeft = BLITZ_SECONDS_PER_QUESTION;
        boolean answerLocked = false;
        boolean savedHistory = false;
        boolean mistakeReview = false;
        String historyId = "";
        String parentHistoryId = "";
        int initialCorrect = 0;
        int initialTotal = 0;
        int initialPercent = 0;
        int timerQuestionIndex = -1;
        int[] selectedAnswers;
        TextView timerView;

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
            Collections.shuffle(this.questions);
            if (MODE_BLITZ.equals(modeId) && this.questions.size() > BLITZ_QUESTION_COUNT) {
                this.questions.subList(BLITZ_QUESTION_COUNT, this.questions.size()).clear();
            }
            this.selectedAnswers = new int[this.questions.size()];
            for (int i = 0; i < this.selectedAnswers.length; i++) {
                this.selectedAnswers[i] = -1;
            }
        }

        boolean isBlitz() {
            return MODE_BLITZ.equals(modeId) && saveToHistory && !mistakeReview;
        }
    }

    private class ScoreRingView extends View {
        private final int percent;
        private final int correctCount;
        private final int total;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        ScoreRingView(Activity activity, int percent, int correctCount, int total) {
            super(activity);
            this.percent = percent;
            this.correctCount = correctCount;
            this.total = total;
            setMinimumHeight(dp(190));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(width, dp(190));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float size = Math.min(getWidth(), getHeight()) - dp(30);
            float left = (getWidth() - size) / 2f;
            float top = (getHeight() - size) / 2f;
            float stroke = dp(10);
            rect.set(left + stroke, top + stroke, left + size - stroke, top + size - stroke);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(secondary);
            canvas.drawOval(rect, paint);

            paint.setColor(resultColor(percent));
            canvas.drawArc(rect, -90, percent * 3.6f, false, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(ink);
            paint.setTypeface(typefaceFor(Typeface.BOLD));
            paint.setTextSize(dp(34));
            Paint.FontMetrics big = paint.getFontMetrics();
            float centerX = getWidth() / 2f;
            float centerY = getHeight() / 2f;
            canvas.drawText(percent + "%", centerX, centerY - (big.ascent + big.descent) / 2f - dp(11), paint);

            paint.setTypeface(typefaceFor(Typeface.NORMAL));
            paint.setTextSize(dp(15));
            paint.setColor(muted);
            canvas.drawText(correctCount + " из " + total, centerX, centerY + dp(30), paint);
        }
    }

    private class ThinProgressView extends View {
        private final int value;
        private final int max;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        ThinProgressView(Activity activity, int value, int max) {
            super(activity);
            this.value = value;
            this.max = Math.max(1, max);
            setMinimumHeight(dp(8));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(width, dp(8));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float h = dp(4);
            float y = (getHeight() - h) / 2f;
            float radius = h / 2f;

            paint.setColor(secondary);
            rect.set(0, y, getWidth(), y + h);
            canvas.drawRoundRect(rect, radius, radius, paint);

            float filled = getWidth() * (value / (float) max);
            if (filled > 0) {
                paint.setColor(accent);
                rect.set(0, y, filled, y + h);
                canvas.drawRoundRect(rect, radius, radius, paint);
            }
        }
    }
}
