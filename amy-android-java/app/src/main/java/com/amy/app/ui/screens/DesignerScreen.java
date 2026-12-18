package com.amy.app.ui.screens;

import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.AppointmentRequest;
import com.amy.app.data.Models.Designer;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Models.Favorite;
import com.amy.app.data.Models.PortfolioItem;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Models.Review;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Fonts;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** One designer: portrait, work, reviews and the consultation request form. */
public class DesignerScreen extends Screen {

    private static final String[] SLOTS = {"09:00", "10:30", "12:00", "14:00", "15:30", "17:00"};
    private static final int[] DURATIONS = {60, 90, 120};

    private String id;
    private Designer d;
    private List<Review> reviews;
    private List<Project> projects; // null while loading
    private boolean favorite = false;
    private AuthState state;
    private AmyUser user;

    private String mode = "video";
    private LocalDate date = LocalDate.now().plusDays(1);
    private String time = "10:30";
    private int duration = 60;
    private String project = "";
    private String message = "";
    private boolean busy = false;
    private String note;
    private boolean formSet = false;

    private LinearLayout content, heroText, bookBox;

    @Override
    protected View build() {
        id = param("id");
        Shell.Page page = Shell.page(this, "designers", false, true);
        content = page.content;
        heroText = null;
        bookBox = null;
        state = Session.currentState();
        user = Session.currentUser();
        observe(Session.state(), s -> {
            boolean changed = s != state;
            state = s;
            if (s == AuthState.READY) checkFavorite();
            if (changed || projects == null) loadProjects();
            paintBook();
        });
        observe(Session.user(), u -> {
            boolean changed = u != user;
            user = u;
            if (changed) loadProjects();
            paintBook();
        });
        loadDesigner();
        Work.run(this, () -> Net.get(Net.api().reviews("designer", id, 3)).items, list -> {
            reviews = list;
            paintBook();
        }, null);
        return page.root;
    }

    private boolean canBook() {
        return state != AuthState.READY || (user != null && "client".equals(user.role));
    }

    private void loadDesigner() {
        content.removeAllViews();
        content.addView(Ui.loading(ctx()));
        Work.run(this, () -> Net.get(Net.api().designer(id)), designer -> {
            d = designer;
            if (!formSet && "in_person".equals(d.profile().formats)) mode = "in_person";
            formSet = true;
            paint();
        }, problem -> {
            Context c = ctx();
            content.removeAllViews();
            content.addView(Ui.problem(c, problem, this::loadDesigner));
            LinearLayout back = Ui.lineLink(c, "See all designers", v -> Nav.go("designers"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(c, Ui.GUTTER), 0, Ui.dp(c, Ui.GUTTER), 0);
            content.addView(back, lp);
        });
    }

    private void loadProjects() {
        AuthState s = state;
        AmyUser u = user;
        Work.run(this, () -> {
            List<Project> out = new ArrayList<>();
            if (s == AuthState.READY && u != null && "client".equals(u.role)) {
                List<Project> list = Net.get(Net.api().projects());
                if (list != null) out.addAll(list);
            }
            return out;
        }, (List<Project> list) -> {
            projects = list;
            project = list.isEmpty() ? "" : list.get(0).id;
            paintBook();
        }, null);
    }

    private void checkFavorite() {
        Work.run(this, () -> {
            try {
                List<Favorite> list = Net.get(Net.api().favorites("designer"));
                if (list != null) for (Favorite f : list) if (id.equals(f.targetId)) return true;
            } catch (Exception ignored) {
                // not known: keep "not saved"
            }
            return false;
        }, on -> {
            favorite = on;
            paintHeroText();
        }, null);
    }

    private void paint() {
        Context c = ctx();
        content.removeAllViews();
        DesignerProfile p = d.profile();
        int gutter = Ui.dp(c, Ui.GUTTER);

        // Hero
        PhotoView portrait = new PhotoView(c).mood(Mood.moodFor(d.id)).credit("Portrait — " + d.name + " in the studio");
        portrait.url(d.avatarUrl);
        content.addView(portrait, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 520)));
        heroText = Ui.column(c, 22);
        heroText.setPadding(gutter, Ui.dp(c, 40), gutter, Ui.dp(c, 40));
        content.addView(heroText);
        paintHeroText();

        // Selected work
        if (p.portfolio != null && !p.portfolio.isEmpty()) {
            LinearLayout work = Ui.column(c, 28);
            work.setPadding(gutter, 0, gutter, Ui.dp(c, 56));
            LinearLayout head = Ui.row(c, 0);
            head.setGravity(Gravity.BOTTOM);
            head.addView(Ui.title(c, "Selected", "work", 44, Ui.INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            int n = p.portfolio.size();
            head.addView(Ui.caps(c, n + " " + (n == 1 ? "project" : "projects"), Ui.TEXT_MUTED));
            work.addView(head);
            for (int i = 0; i < n; i++) {
                PortfolioItem w = p.portfolio.get(i);
                String firstLine = (w.description == null ? "" : w.description).split("\\r?\\n", -1)[0];
                String[] parts = firstLine.split(Pattern.quote(" · "), -1);
                LinearLayout item = Ui.column(c, 10);
                item.addView(Ui.photo(c, w.imageUrls == null || w.imageUrls.isEmpty() ? null : w.imageUrls.get(0), Mood.moodFor(w.id), i % 3 == 0 ? 420 : 320));
                LinearLayout r = Ui.row(c, 0);
                r.setGravity(Gravity.BOTTOM);
                r.addView(Ui.display(c, w.title, 22), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                r.addView(Ui.caps(c, parts.length > 2 ? parts[2] : "", Ui.TEXT_MUTED));
                item.addView(r);
                List<String> bits = new ArrayList<>();
                if (parts.length > 0 && !parts[0].trim().isEmpty()) bits.add(parts[0]);
                if (parts.length > 1) bits.add(parts[1]);
                String line = String.join(" · ", bits);
                if (!line.trim().isEmpty()) item.addView(Ui.muted(c, line, 13));
                work.addView(item);
            }
            content.addView(work);
        }

        // Booking
        bookBox = Ui.column(c, 0);
        content.addView(bookBox);
        paintBook();
    }

    private void paintHeroText() {
        if (heroText == null || d == null || getContext() == null) return;
        Context c = ctx();
        heroText.removeAllViews();
        DesignerProfile p = d.profile();
        String[] name = DesignersScreen.splitName(d.name);
        String city = p.city == null ? "" : p.city;

        LinearLayout crumbs = Ui.row(c, 0);
        TextView designers = Ui.caps(c, "Designers", Ui.TEXT_MUTED);
        designers.setOnClickListener(v -> Nav.go("designers"));
        crumbs.addView(designers);
        crumbs.addView(Ui.caps(c, " — " + city, Ui.TEXT_MUTED));
        heroText.addView(crumbs);
        heroText.addView(Ui.caps(c, "Interior designer · " + city));
        heroText.addView(Ui.title(c, name[0], name[1], 60, Ui.INK, true));
        if (!blank(p.tagline)) {
            TextView tagline = Ui.displayItalic(c, p.tagline, 24, Ui.INK);
            ShopScreen.lineHeight(tagline, 30);
            heroText.addView(tagline);
        }
        if (!blank(p.bio)) heroText.addView(Ui.paragraph(c, p.bio));

        LinearLayout stats = new LinearLayout(c);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setBackground(ShopScreen.lines(c, Ui.LINE, Color.TRANSPARENT));
        stats.setPadding(0, Ui.dp(c, 22), 0, Ui.dp(c, 22));
        stats.addView(stat(c, "Rating", p.ratingCount > 0 ? String.format("%.1f", p.ratingAvg) : "—",
                p.ratingCount + " " + (p.ratingCount == 1 ? "review" : "reviews")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View practice;
        if (p.yearsOfPractice != null) {
            practice = stat(c, "Practice", p.yearsOfPractice + " yrs", p.studioName != null ? p.studioName : "projects shown");
        } else {
            practice = stat(c, "Practice", String.valueOf(p.portfolio == null ? 0 : p.portfolio.size()), !blank(p.studioName) ? p.studioName : "projects shown");
        }
        stats.addView(practice, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(stat(c, "From", p.hourlyRateCents != null ? String.valueOf(p.hourlyRateCents / 100) : "—", "TND per hour"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heroText.addView(stats, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Flow specialties = Ui.flow(c, 8, 8);
        if (p.specialties != null) {
            for (String s : p.specialties) {
                TextView t = Ui.caps(c, s, Ui.INK, 9);
                t.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
                t.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
                specialties.addView(t);
            }
        }
        heroText.addView(specialties);

        TextView fav = Ui.body(c, favorite ? "♥ In your favorites" : "♡ Keep in favorites", 14, Ui.INK);
        fav.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        fav.setOnClickListener(v -> toggleFavorite());
        fav.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        heroText.addView(fav);
    }

    private void toggleFavorite() {
        if (state != AuthState.READY) {
            Nav.go("login");
            return;
        }
        boolean on = !favorite;
        favorite = on;
        paintHeroText();
        Work.action(this, () -> {
            if (on) Net.get(Net.api().addFavorite("designer", id));
            else Net.get(Net.api().removeFavorite("designer", id));
        }, null, problem -> {
            favorite = !on;
            paintHeroText();
        });
    }

    private void paintBook() {
        if (bookBox == null || d == null || getContext() == null) return;
        Context c = ctx();
        bookBox.removeAllViews();
        DesignerProfile p = d.profile();
        String first = DesignersScreen.splitName(d.name)[0];

        LinearLayout col = Ui.column(c, 24);
        col.setBackgroundColor(Ui.NIGHT);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64));
        col.addView(Ui.caps(c, "A first conversation", Ui.BONE_SOFT));
        col.addView(Ui.title(c, "Request a", "consultation", 48, Ui.BONE, true));
        col.addView(Ui.paragraph(c, "We discuss your space, your budget and a direction. Link an Amy project and " + first
                + " will study your moodboard beforehand. Nothing is charged when you send a request.", Ui.alpha(Ui.BONE, 0.75f), 15));
        if (reviews != null) {
            for (Review r : reviews) {
                String[] rn = DesignersScreen.splitName(r.author != null ? r.author.name : "A client");
                LinearLayout item = Ui.column(c, 10);
                item.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
                item.setPadding(0, Ui.dp(c, 20), 0, 0);
                TextView quote = Ui.displayItalic(c, "“" + r.comment + "”", 22, Ui.BONE);
                ShopScreen.lineHeight(quote, 28);
                item.addView(quote);
                String who = !rn[1].isEmpty() ? rn[0] + " " + rn[1].charAt(0) + "." : rn[0];
                item.addView(Ui.caps(c, who + " — completed consultation", Ui.BONE_SOFT));
                col.addView(item);
            }
        }
        if (!canBook()) {
            col.addView(Ui.paragraph(c, "Consultations are booked from a client account.", Ui.alpha(Ui.BONE, 0.75f), 15));
            bookBox.addView(col);
            return;
        }

        LinearLayout form = Ui.column(c, 22);
        form.setBackground(Ui.border(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        Ui.pad(form, 20);

        form.addView(darkLabel(c, "Format"));
        LinearLayout formats = Ui.row(c, 10);
        if (!"in_person".equals(p.formats)) formats.addView(chip(c, "Online", "video".equals(mode), () -> {
            mode = "video";
            paintBook();
        }));
        if (!"video".equals(p.formats)) formats.addView(chip(c, "At home", "in_person".equals(mode), () -> {
            mode = "in_person";
            paintBook();
        }));
        form.addView(formats);

        form.addView(darkLabel(c, "Date"));
        TextView day = Ui.body(c, date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)), 15, Ui.BONE);
        day.setBackground(Ui.underline(c, Ui.alpha(Ui.BONE, 0.3f), Color.TRANSPARENT));
        day.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        day.setOnClickListener(v -> {
            DatePickerDialog dialog = new DatePickerDialog(c, (picker, y, m, dd) -> {
                date = LocalDate.of(y, m + 1, dd);
                paintBook();
            }, date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
            dialog.getDatePicker().setMinDate(System.currentTimeMillis() + 86_400_000L);
            dialog.show();
        });
        form.addView(day, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        form.addView(darkLabel(c, "Time"));
        Flow slots = Ui.flow(c, 8, 8);
        for (String s : SLOTS) slots.addView(chip(c, s, s.equals(time), () -> {
            time = s;
            paintBook();
        }));
        form.addView(slots);

        form.addView(darkLabel(c, "Duration"));
        Flow durations = Ui.flow(c, 8, 8);
        for (int m : DURATIONS) {
            String cost = p.hourlyRateCents != null ? Fmt.price(p.hourlyRateCents * m / 60) : "price on request";
            durations.addView(chip(c, m + " min — " + cost, duration == m, () -> {
                duration = m;
                paintBook();
            }));
        }
        form.addView(durations);

        if (projects != null && !projects.isEmpty()) {
            form.addView(darkLabel(c, "Project"));
            Flow list = Ui.flow(c, 8, 8);
            for (Project pr : projects) {
                list.addView(chip(c, pr.name + (pr.room != null ? " — " + pr.room : ""), pr.id.equals(project), () -> {
                    project = pr.id;
                    paintBook();
                }));
            }
            list.addView(chip(c, "No project", project.isEmpty(), () -> {
                project = "";
                paintBook();
            }));
            form.addView(list);
        }

        form.addView(darkLabel(c, "Message"));
        EditText input = new EditText(c);
        input.setTypeface(Fonts.jost());
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setTextColor(Ui.BONE);
        input.setHintTextColor(Ui.BONE_SOFT);
        input.setHint("What would you like to change?");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        input.setBackground(Ui.border(c, Ui.alpha(Ui.BONE, 0.3f), Color.TRANSPARENT));
        Ui.pad(input, 12);
        input.setText(message);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) {}
            @Override public void afterTextChanged(Editable s) { message = s.toString(); }
        });
        form.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 110)));

        if (note != null) form.addView(Ui.body(c, note, 14, Ui.ADMIN_GOLD));
        TextView send = Ui.button(c, busy ? "Sending…" : "Send request", Ui.Kind.LIGHT, false, v -> send());
        send.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.enable(send, !busy);
        form.addView(send);
        col.addView(form);
        bookBox.addView(col);
    }

    private void send() {
        if (state != AuthState.READY) {
            Nav.go("login");
            return;
        }
        Instant starts = date.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant();
        if (starts.toEpochMilli() <= System.currentTimeMillis()) {
            note = "Please choose a date in the future.";
            paintBook();
            return;
        }
        busy = true;
        note = null;
        paintBook();
        AppointmentRequest request = new AppointmentRequest();
        request.designer = id;
        request.project = project.isEmpty() ? null : project;
        request.startsAt = starts.toString();
        request.durationMinutes = duration;
        request.mode = mode;
        request.message = message.trim();
        Work.run(this, () -> Net.get(Net.api().book(request)), done -> {
            busy = false;
            Nav.replace("appointments?sent=1");
        }, problem -> {
            note = problem;
            busy = false;
            paintBook();
        });
    }

    private static View stat(Context c, String label, String big, String small) {
        LinearLayout col = Ui.column(c, 6);
        col.addView(Ui.caps(c, label, Ui.TEXT_MUTED));
        col.addView(Ui.display(c, big, 32));
        col.addView(Ui.muted(c, small, 12));
        return col;
    }

    private static TextView darkLabel(Context c, String text) {
        return Ui.caps(c, text, Ui.BONE_SOFT);
    }

    private static TextView chip(Context c, String text, boolean on, Runnable onClick) {
        TextView t = Ui.body(c, text, 13, on ? Ui.INK : Ui.BONE);
        t.setLineSpacing(0, 1f);
        t.setBackground(Ui.border(c, on ? Ui.BONE : Ui.alpha(Ui.BONE, 0.3f), on ? Ui.BONE : Ui.NIGHT));
        t.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10));
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
