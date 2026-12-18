package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.amy.app.ui.screens.DesignerDashScreen.designerLinks;
import static com.amy.app.ui.screens.DesignerDashScreen.loadOpenRequests;
import static com.amy.app.ui.screens.DesignerDashScreen.notice;

/** The designer's public profile form (Kotlin: DesignerSpace.kt → DesignerProfileScreen). */
public class DesignerProfileScreen extends Screen {
    private static final List<String> STYLE_CHOICES = Arrays.asList("Classic", "Modern", "Minimal", "Scandinavian", "Art Deco", "Mediterranean", "Industrial", "Japandi");
    private static final String[][] FORMATS = {{"both", "At home & video call"}, {"video", "Video call only"}, {"in_person", "At home only"}};

    private boolean filled = false;
    private String studioName = "", city = "", tagline = "", bio = "", years = "", languages = "", rate = "", formats = "both";
    private List<String> styles = new ArrayList<>();
    private int open = 0;
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        AmyUser user = Session.currentUser();
        if (!filled) {
            filled = true;
            DesignerProfile p = user == null ? null : user.designerProfile;
            if (p != null) {
                studioName = p.studioName == null ? "" : p.studioName;
                city = p.city == null ? "" : p.city;
                tagline = p.tagline == null ? "" : p.tagline;
                bio = p.bio == null ? "" : p.bio;
                years = p.yearsOfPractice == null ? "" : String.valueOf(p.yearsOfPractice);
                languages = p.languages == null ? "" : String.join(", ", p.languages);
                rate = p.hourlyRateCents == null ? "" : String.valueOf(p.hourlyRateCents / 100);
                formats = p.formats == null ? "both" : p.formats;
                styles = new ArrayList<>();
                if (p.specialties != null) styles.addAll(p.specialties);
            }
        }
        if (!started) {
            started = true;
            loadOpenRequests(this, n -> {
                open = n;
                refresh();
            });
        }
        page = Shell.space(this, "Designer studio", designerLinks(open), "designer/profile", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.title(c, "Public", "profile", 40));
        LinearLayout buttons = Ui.row(c, 10);
        if (user != null) {
            String id = user.id;
            buttons.addView(Ui.button(c, "Preview", Ui.Kind.GHOST, true, v -> Nav.go("designers/" + id)));
        }
        buttons.addView(saveButton(c));
        head.addView(buttons);
        if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));
        page.content.addView(head);

        LinearLayout portrait = Shell.block(c);
        LinearLayout portraitForm = Ui.formSection(c, "Portrait", "Clients see it on your profile and in the list of designers. It is saved as soon as you choose it.");
        portraitForm.addView(Parts.avatarEditor(this, "Your portrait", "A natural photo of you, in good light. JPG, PNG or WebP, up to 8 MB.", true));
        portrait.addView(portraitForm);
        page.content.addView(portrait);

        LinearLayout about = Shell.block(c);
        LinearLayout aboutForm = Ui.formSection(c, "About you", null);
        Ui.Field studioField = Ui.field(c, "Studio name", studioName, null, Ui.TEXT).maxLength(100);
        studioField.onChange(() -> studioName = studioField.text());
        aboutForm.addView(studioField.view);
        Ui.Field cityField = Ui.field(c, "City", city, null, Ui.TEXT).maxLength(100);
        cityField.onChange(() -> city = cityField.text());
        aboutForm.addView(cityField.view);
        Ui.Field taglineField = Ui.field(c, "One line", tagline, "Quiet rooms, made of stone, oak and patience.", Ui.TEXT).maxLength(160);
        taglineField.onChange(() -> tagline = taglineField.text());
        aboutForm.addView(taglineField.view);
        Ui.Field bioField = Ui.field(c, "Biography", bio, null, Ui.TEXT, true, null).maxLength(2000);
        bioField.onChange(() -> bio = bioField.text());
        aboutForm.addView(bioField.view);
        Ui.Field yearsField = Ui.field(c, "Years of practice", years, null, Ui.NUMBER);
        yearsField.onChange(() -> years = yearsField.text());
        aboutForm.addView(yearsField.view);
        Ui.Field languagesField = Ui.field(c, "Languages", languages, "Arabic, French, English", Ui.TEXT);
        languagesField.onChange(() -> languages = languagesField.text());
        aboutForm.addView(languagesField.view);
        about.addView(aboutForm);
        page.content.addView(about);

        LinearLayout stylesBlock = Shell.block(c);
        LinearLayout stylesForm = Ui.formSection(c, "Styles", "Up to three — clients filter by these.");
        Flow chips = Ui.flow(c, 8, 8);
        paintChips(c, chips);
        stylesForm.addView(chips);
        stylesBlock.addView(stylesForm);
        page.content.addView(stylesBlock);

        LinearLayout fees = Shell.block(c);
        LinearLayout feesForm = Ui.formSection(c, "Fees", "Clients see your hourly rate and the price of each consultation.");
        Ui.Field rateField = Ui.field(c, "Hourly rate (TND)", rate, null, Ui.NUMBER);
        rateField.onChange(() -> rate = rateField.text());
        feesForm.addView(rateField.view);
        Ui.Select formatSelect = Ui.select(c, "Formats", FORMATS, formats, false).onPick(v -> formats = v);
        feesForm.addView(formatSelect.view);
        feesForm.addView(saveButton(c));
        fees.addView(feesForm);
        page.content.addView(fees);
        return page.root;
    }

    private TextView saveButton(Context c) {
        TextView b = Ui.button(c, busy ? "Saving…" : "Save changes", Ui.Kind.SOLID, true, v -> save());
        Ui.enable(b, !busy);
        return b;
    }

    private void paintChips(Context c, Flow chips) {
        chips.removeAllViews();
        for (String s : STYLE_CHOICES) {
            boolean on = styles.contains(s);
            boolean enabled = on || styles.size() < 3;
            chips.addView(Ui.chip(c, s, on, enabled, v -> {
                if (styles.contains(s)) styles.remove(s);
                else if (styles.size() < 3) styles.add(s);
                paintChips(c, chips);
            }));
        }
    }

    private void save() {
        if (!years.matches("^\\d{0,2}$") || !rate.matches("^\\d*$")) {
            setMessage(false, "Please check the years of practice and the hourly rate (numbers only).");
            refresh();
            return;
        }
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("studioName", studioName.trim());
        profile.put("city", city.trim());
        profile.put("tagline", tagline.trim());
        profile.put("bio", bio.trim());
        profile.put("specialties", new ArrayList<>(styles));
        Integer y = toInt(years);
        if (y != null) profile.put("yearsOfPractice", y);
        List<String> langs = new ArrayList<>();
        for (String l : languages.split(",")) if (!l.trim().isEmpty()) langs.add(l.trim());
        profile.put("languages", langs);
        Long r = toLong(rate);
        if (r != null) profile.put("hourlyRateCents", r * 100);
        profile.put("formats", formats);
        Map<String, Object> change = new HashMap<>();
        change.put("designerProfile", profile);
        busy = true;
        setMessage(null, null);
        refresh();
        Work.action(this, () -> Session.updateMe(change), () -> {
            setMessage(true, "Your public profile is up to date.");
            busy = false;
            refresh();
        }, m -> {
            setMessage(false, m);
            busy = false;
            refresh();
        });
    }

    private static Integer toInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long toLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
    }

    private void refresh() {
        int y = page == null ? 0 : page.scroll.getScrollY();
        rebuild();
        if (page != null) page.scroll.post(() -> page.scroll.scrollTo(0, y));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        started = false;
    }
}
