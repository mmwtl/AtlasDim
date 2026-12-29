package com.mmwtl.atlasdim;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Настройки оформления. Выбор в редакторе и вывод на приборку независимы. */
final class ProfileDialog {
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final SceneConfig draft;
    private final AppearanceProfile editor;
    private final LinearLayout body;
    private final TextView profiles, rules;
    private final AlertDialog dialog;
    private final EnumMap<AppearanceProfile, Bitmap> images = new EnumMap<>(AppearanceProfile.class);

    ProfileDialog(MainActivity activity, SceneConfig draft) {
        this.activity = activity;
        this.draft = draft;
        prefs = SceneService.prefs(activity);
        editor = AppearanceProfile.current(prefs);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACKGROUND);
        root.setPadding(dp(18), dp(16), dp(18), dp(12));
        LinearLayout tabs = row();
        profiles = Ui.segment(activity, "Мои профили");
        rules = Ui.segment(activity, "По режиму езды");
        Ui.addSegment(tabs, profiles);
        Ui.addSegment(tabs, rules);
        root.addView(tabs);
        ScrollView scroll = new ScrollView(activity);
        body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        dialog = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setView(root).setPositiveButton("Готово", null).create();
        dialog.setOnDismissListener(d -> DriveProfiles.dialog(activity, null));
        profiles.setOnClickListener(v -> tab(false));
        rules.setOnClickListener(v -> tab(true));
    }

    void dismiss() {
        dialog.dismiss();
    }

    void show() {
        tab(false);
        dialog.show();
        activity.sized(dialog);
    }

    private void tab(boolean auto) {
        Ui.setSegmentSelected(activity, profiles, !auto);
        Ui.setSegmentSelected(activity, rules, auto);
        DriveProfiles.dialog(activity, this::render);
        render();
    }

    private void render() {
        body.removeAllViews();
        if (rules.isSelected()) modes();
        else profiles();
    }

    private void profiles() {
        AppearanceProfile applied = SceneService.isActive(activity) ? DriveProfiles.applied(prefs) : null;
        note(applied == null ? "Выберите профиль для редактирования."
                : "На приборке · " + applied.label(activity) + "     В редакторе · " + editor.label(activity));
        for (AppearanceProfile profile : AppearanceProfile.values()) {
            LinearLayout row = row();
            row.setBackground(Ui.rounded(profile == editor ? 0xff31444d : Ui.SURFACE, dp(9)));
            row.setPadding(dp(10), dp(8), dp(6), dp(8));
            image(row, profile);
            TextView label = Ui.heading(activity, profile.label(activity), 16);
            label.setSingleLine();
            label.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            if (applied == profile) row.addView(Ui.text(activity, "●  ", 17, Ui.OK));
            TextView edit = Ui.text(activity, profile == editor ? "Открыт" : "Изменить  ›", 14, Ui.TEXT_SECONDARY);
            edit.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.addView(edit);
            row.setOnClickListener(v -> {
                if (profile != editor) {
                    editor.save(prefs, draft, false);
                    if (!profile.select(prefs)) {
                        toast(activity.getString(R.string.profile_error));
                        return;
                    }
                    ProfileWidget.refresh(activity);
                }
                dialog.dismiss();
                if (profile != editor) activity.profileChanged();
            });
            add(row);
        }
        note("«" + editor.label(activity) + "» · настройки профиля");
        LinearLayout tools = row();
        action(tools, "Переименовать", this::rename);
        action(tools, "Копировать", this::copy);
        action(tools, "Сохранить", () -> {
            editor.save(prefs, draft, false);
            DriveProfiles.changed(activity);
            toast("Профиль сохранён для виджета и режимов езды");
        });
        add(tools);
        if (editor != AppearanceProfile.PERSONAL) {
            LinearLayout reset = row();
            action(reset, "Вернуть пресет «" + activity.getString(editor.title) + "»", () ->
                    activity.sized(new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Вернуть пресет для «" + editor.label(activity) + "»?")
                            .setMessage("Фон, шкалы и эффекты будут заменены. Информационные поля, название и привязки сохранятся.")
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Вернуть", (d, which) -> {
                                editor.resetPreset(prefs);
                                dialog.dismiss();
                                activity.profileChanged();
                                ProfileWidget.refresh(activity);
                            }).show()));
            add(reset);
        }
        note("При переходе к другому профилю изменения сохраняются. Для вывода вручную нажмите «Показать / применить».");
    }

    private void rename() {
        EditText name = new EditText(activity);
        name.setSingleLine();
        name.setFilters(new InputFilter[] { new InputFilter.LengthFilter(18) });
        name.setText(editor.label(activity));
        name.selectAll();
        AlertDialog prompt = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Название профиля").setView(name).setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null).show();
        activity.sized(prompt);
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = name.getText().toString().trim();
            if (text.isEmpty()) {
                name.setError("Введите название");
                return;
            }
            for (AppearanceProfile other : AppearanceProfile.values()) {
                if (other != editor && other.label(activity).equalsIgnoreCase(text)) {
                    name.setError("Название уже занято");
                    return;
                }
            }
            editor.rename(prefs, text);
            activity.updateProfileLabel();
            prompt.dismiss();
            DriveProfiles.changed(activity);
        });
    }

    private void copy() {
        List<AppearanceProfile> targets = new ArrayList<>();
        for (AppearanceProfile p : AppearanceProfile.values()) if (p != editor) targets.add(p);
        String[] names = targets.stream().map(p -> p.label(activity)).toArray(String[]::new);
        activity.sized(new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Куда скопировать «" + editor.label(activity) + "»?")
                .setItems(names, (d, index) -> {
                    AppearanceProfile target = targets.get(index);
                    activity.sized(new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Заменить «" + names[index] + "»?")
                            .setMessage("Оформление будет перезаписано. Название и привязки останутся прежними.")
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Заменить", (confirm, which) -> {
                                target.save(prefs, draft, true);
                                images.remove(target);
                                DriveProfiles.changed(activity);
                                toast("Скопировано в «" + names[index] + "»");
                            }).show());
                }).show());
    }

    private void modes() {
        boolean enabled = DriveProfiles.enabled(prefs);
        Switch toggle = new Switch(activity);
        toggle.setText("Менять профиль вместе с режимом");
        toggle.setTextColor(Ui.TEXT);
        toggle.setTextSize(15);
        toggle.setMinHeight(dp(48));
        toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener((v, on) -> DriveProfiles.automatic(activity, on));
        add(toggle);
        DriveMode active = DriveProfiles.current();
        note(active == null ? "Нет данных о режиме езды" : "Сейчас · " + active.label);
        for (DriveMode mode : DriveMode.known(prefs)) {
            LinearLayout row = row();
            row.setPadding(dp(12), dp(6), dp(6), dp(6));
            row.setBackground(Ui.rounded(mode == active ? 0xff31444d : Ui.SURFACE, dp(8)));
            row.addView(Ui.heading(activity, mode.label, 15), new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout picker = row();
            picker.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(7)));
            picker.setPadding(dp(8), dp(4), dp(8), dp(4));
            picker.setMinimumHeight(dp(42));
            AppearanceProfile target = mode.assigned(prefs);
            if (target != null) image(picker, target);
            TextView label = Ui.text(activity, target == null ? "Не менять" : target.label(activity), 14, Ui.TEXT);
            label.setSingleLine();
            label.setEllipsize(TextUtils.TruncateAt.END);
            picker.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            picker.addView(Ui.text(activity, " ▾", 16, Ui.TEXT_SECONDARY));
            row.addView(picker, new LinearLayout.LayoutParams(0, -2, 1));
            row.setOnClickListener(v -> choose(mode, target));
            add(row);
        }
        if (DriveMode.known(prefs).isEmpty()) {
            note("Здесь появятся доступные режимы автомобиля. Если ГУ не передаёт список, откройте нужные режимы на стоянке по очереди.");
        }
        if (enabled && DriveProfiles.manual(prefs)) {
            LinearLayout resume = row();
            action(resume, "Вернуть авто", () -> DriveProfiles.automatic(activity, true));
            add(resume);
        }
        note("Ручной выбор действует до смены режима. Если сигнал пропал или выбрано «Не менять», оформление останется прежним.");
        if (!SceneService.isActive(activity)) note("Чтобы запустить приборку, нажмите «Показать / применить» на главном экране.");
    }

    private void choose(DriveMode mode, AppearanceProfile assigned) {
        AppearanceProfile[] all = AppearanceProfile.values();
        String[] names = new String[all.length + 1];
        names[0] = "Не менять";
        for (int i = 0; i < all.length; i++) names[i + 1] = all[i].label(activity);
        activity.sized(new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Профиль · " + mode.label)
                .setSingleChoiceItems(names, assigned == null ? 0 : assigned.ordinal() + 1, (d, index) -> {
                    d.dismiss();
                    DriveProfiles.assign(activity, mode, index == 0 ? null : all[index - 1]);
                }).show());
    }

    private void image(LinearLayout row, AppearanceProfile profile) {
        Bitmap bitmap = images.computeIfAbsent(profile, p -> {
            String fill = p.image(prefs);
            return Backgrounds.isImage(fill) ? Backgrounds.thumbnail(fill, dp(68)) : null;
        });
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.rounded(0xff10243a, dp(5)));
        image.setClipToOutline(true);
        image.setImageBitmap(bitmap);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(54), dp(32));
        params.rightMargin = dp(10);
        row.addView(image, params);
    }

    private void note(String text) {
        TextView label = Ui.text(activity, text, 14, Ui.TEXT_SECONDARY);
        label.setPadding(0, dp(6), 0, dp(4));
        add(label);
    }

    private void action(LinearLayout row, String name, Runnable click) {
        TextView item = Ui.segment(activity, name);
        item.setOnClickListener(v -> click.run());
        Ui.addSegment(row, item);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void add(View child) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        body.addView(child, params);
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Ui.dp(activity, value);
    }
}
