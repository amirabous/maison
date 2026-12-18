package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import com.amy.app.data.Models.Appointment;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.List;

import static com.amy.app.ui.screens.DesignerDashScreen.clientOf;
import static com.amy.app.ui.screens.DesignerDashScreen.designerLinks;
import static com.amy.app.ui.screens.DesignerDashScreen.notice;
import static com.amy.app.ui.screens.DesignerDashScreen.projectRow;

/** The boards clients shared with the designer, view only (Kotlin: DesignerSpace.kt → ClientProjectsScreen). */
public class ClientProjectsScreen extends Screen {
    private List<Project> projects; // null until loaded
    private List<Appointment> appointments = new ArrayList<>();
    private boolean loading = false;
    private String failed;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            loading = true;
            Work.run(this, () -> {
                List<Project> p = Net.get(Net.api().projects());
                List<Appointment> a = Net.get(Net.api().appointments(100)).items;
                return new Object[]{p, a};
            }, result -> {
                @SuppressWarnings("unchecked") List<Project> p = (List<Project>) result[0];
                @SuppressWarnings("unchecked") List<Appointment> a = (List<Appointment>) result[1];
                projects = p;
                appointments = a;
                loading = false;
                refresh();
            }, m -> {
                failed = m;
                loading = false;
                refresh();
            });
        }
        int open = 0;
        for (Appointment a : appointments) if ("requested".equals(a.status)) open++;
        page = Shell.space(this, "Designer studio", designerLinks(open), "designer/projects", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, "Shared with you · view only", Ui.TEXT_MUTED));
        head.addView(Ui.title(c, "Client", "projects", 40));
        if (failed != null) head.addView(notice(c, false, failed));
        page.content.addView(head);

        LinearLayout list = Shell.block(c, 0);
        if (projects == null) {
            if (loading) list.addView(Ui.muted(c, "Loading…"));
        } else if (projects.isEmpty()) {
            list.addView(Ui.muted(c, "No board is shared with you yet. When a client links a project to a consultation and you accept it, the board appears here."));
        } else {
            for (Project p : projects) list.addView(projectRow(c, p, clientOf(appointments, p.id), true));
        }
        page.content.addView(list);
        return page.root;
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
