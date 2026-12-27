package com.limelight.preferences;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.TwoStatePreference;

import com.limelight.QuickMenu;
import com.limelight.R;
import com.limelight.look.Block;
import com.limelight.look.Look;
import com.limelight.look.LookSamples;
import com.limelight.overlay.Ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shows the settings as cards. What is used often is in front, the rest folds out below it in the same card, and
 * shortcuts lead to related settings elsewhere. Wide screens get a list of all pages at the side.
 */
@SuppressLint("ViewConstructor")
final class SettingsBoard extends FrameLayout {
    static final String MAIN_PAGE = "main", LINK = "open.";
    private static final String PINNED = "pinned", TIP_SEEN = "settings_hold_tip_seen";
    /** Folded out sections stay so until the app is closed. */
    private static final Set<String> unfolded = new HashSet<>();

    private static final class Section {
        final String key;
        final CharSequence title;
        final List<Preference> front = new ArrayList<>(), more = new ArrayList<>();
        final List<Preference> related = new ArrayList<>();

        Section(String key, CharSequence title) {
            this.key = key;
            this.title = title;
        }

        boolean isAllAdvanced() {
            return front.isEmpty();
        }
    }

    private final StreamSettings.SettingsFragment host;
    private Ui ui;
    private String page;
    private String query = "";
    private boolean wide;
    /** Room for the search next to the title, as on a phone held sideways. */
    private boolean sideways;
    private String shape = "";
    /** Pages to go back to, and how far each page was scrolled. */
    private final Deque<String> trail = new ArrayDeque<>();
    private final Map<String, Integer> positions = new HashMap<>();
    private final Map<String, Row> rows = new HashMap<>();

    private TextView title;
    private ImageView back;
    private EditText search;
    private ScrollView scroll;
    private Columns body;
    private LinearLayout rail;

    SettingsBoard(StreamSettings.SettingsFragment host, String page) {
        super(host.requireContext());
        this.host = host;
        this.page = page;
        setFocusableInTouchMode(true);
    }

    String page() {
        return page;
    }

    // ---- Frame ----

    private boolean isWide() {
        return getWidth() >= getResources().getDisplayMetrics().density * 840;
    }

    private boolean isSideways() {
        return getWidth() >= getResources().getDisplayMetrics().density * 560;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (ui == null || isWide() != wide || isSideways() != sideways) {
            // Views can't be changed while they are being laid out
            post(this::rebuild);
        }
    }

    /** Builds everything anew, for another look or another shape of the window. */
    void rebuild() {
        if (getWidth() == 0 || !host.isAdded()) return;
        if (scroll != null) positions.put(page, scroll.getScrollY());
        boolean typing = search != null && search.hasFocus();
        ui = new Ui(getContext());
        wide = isWide();
        sideways = isSideways();
        rows.clear();
        shape = "";
        removeAllViews();

        LinearLayout column = ui.column();
        addView(column);
        LinearLayout header = ui.row();
        header.setPadding(ui.dp(wide ? 24 : 12), ui.dp(8), ui.dp(wide ? 24 : 16), ui.dp(4));
        back = ui.iconButton(R.drawable.ic_set_back, ui.string(R.string.set_back), Ui.TEXT, this::goBack);
        header.addView(back, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(48)));
        title = ui.text("", 24, Ui.TEXT);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(ui.dp(8), 0, ui.dp(12), 0);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        column.addView(header);

        search = ui.field(query, ui.string(R.string.set_search));
        search.setSelectAllOnFocus(false);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        Drawable lens = ui.icon(R.drawable.ic_set_search, Ui.HINT);
        lens.setBounds(0, 0, ui.dp(20), ui.dp(20));
        search.setCompoundDrawables(lens, null, null, null);
        search.setCompoundDrawablePadding(ui.dp(10));
        GradientDrawable box = Ui.round(Look.alpha(Look.now.field, .92), ui.dp(22));
        box.setStroke(ui.dp(1), Look.alpha(Look.now.line, .8));
        search.setBackground(box);
        if (sideways) {
            header.addView(search, new LinearLayout.LayoutParams(ui.dp(wide ? 340 : 300), ui.dp(44)));
        } else {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(44));
            params.setMargins(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(8));
            column.addView(search, params);
        }
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (query.contentEquals(s)) return;
                query = s.toString();
                show();
                scroll.scrollTo(0, 0);
            }
        });

        LinearLayout panes = ui.row();
        panes.setGravity(Gravity.TOP);
        column.addView(panes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        rail = null;
        if (wide) {
            rail = ui.column();
            rail.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            rail.setBackground(new Block(rail, Block.CARD, -1, 0));
            ScrollView side = pane();
            side.addView(rail);
            side.setPadding(ui.dp(24), ui.dp(8), ui.dp(12), ui.dp(32));
            panes.addView(side, new LinearLayout.LayoutParams(ui.dp(300), ViewGroup.LayoutParams.MATCH_PARENT));
        }
        scroll = pane();
        body = new Columns();
        scroll.addView(body);
        scroll.setPadding(ui.dp(wide ? 12 : 14), ui.dp(8), ui.dp(wide ? 24 : 14), ui.dp(40));
        panes.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        show();
        restorePosition();
        if (typing) {
            search.requestFocus();
            search.setSelection(search.length());
        } else {
            // Or the keyboard would open with the page
            requestFocus();
        }
    }

    private ScrollView pane() {
        // The edges fade at the borders of the view, not at those of its padding
        ScrollView pane = new ScrollView(ui.context) {
            @Override
            protected boolean isPaddingOffsetRequired() {
                return true;
            }

            @Override
            protected int getTopPaddingOffset() {
                return -getPaddingTop();
            }

            @Override
            protected int getBottomPaddingOffset() {
                return getPaddingBottom();
            }
        };
        pane.setClipToPadding(false);
        pane.setVerticalScrollBarEnabled(false);
        pane.setVerticalFadingEdgeEnabled(true);
        pane.setFadingEdgeLength(ui.dp(14));
        return pane;
    }

    private void restorePosition() {
        Integer position = positions.get(page);
        int y = position == null || !query.isEmpty() ? 0 : position;
        body.post(() -> scroll.scrollTo(0, y));
    }

    // ---- What to show ----

    private boolean isAvailable(PreferenceCategory category, Preference preference) {
        return category.isVisible() && preference.isVisible();
    }

    private Preference rootOf(Preference preference) {
        for (Preference p = preference; ; ) {
            Preference master = host.masterOf(p);
            if (master == null) return p;
            p = master;
        }
    }

    private List<Section> plan() {
        List<Section> sections = new ArrayList<>();
        String[] words = StreamSettings.SettingsFragment.searchable(query).trim().split("\\s+");
        if (!words[0].isEmpty()) {
            findAll(words, sections);
            return sections;
        }
        if (page.equals(MAIN_PAGE)) {
            Section pinned = new Section(PINNED, ui.string(R.string.set_pinned));
            for (String key : SettingsPlan.pinned(getContext())) {
                Preference preference = host.findPreference(key);
                if (preference != null && isAvailable((PreferenceCategory) preference.getParent(), preference)) pinned.front.add(preference);
            }
            if (!pinned.front.isEmpty()) sections.add(pinned);
        }
        List<Section> folded = new ArrayList<>();
        host.forEachCategory(category -> {
            if (!StreamSettings.SettingsFragment.pageOf(category).equals(page)) return;
            Section section = new Section(category.getKey(), category.getTitle());
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference p = category.getPreference(i);
                // The list at the side already has the pages
                if (!isAvailable(category, p) || !host.applies(p) || wide && p.getKey().startsWith(LINK)) continue;
                boolean advanced = SettingsPlan.isAdvanced(getContext(), rootOf(p).getKey());
                (advanced ? section.more : section.front).add(p);
            }
            for (String key : SettingsPlan.related(section.key)) {
                Preference p = host.findPreference(key);
                if (p != null && isAvailable((PreferenceCategory) p.getParent(), p)) section.related.add(p);
            }
            if (!section.front.isEmpty()) sections.add(section);
            else if (!section.more.isEmpty()) folded.add(section);
        });
        sections.addAll(folded);
        return sections;
    }

    private void findAll(String[] words, List<Section> sections) {
        host.forEachCategory(category -> {
            Preference link = host.findPreference(LINK + StreamSettings.SettingsFragment.pageOf(category));
            if (link != null && !link.isVisible()) return;
            Set<Preference> found = new HashSet<>();
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference p = category.getPreference(i);
                if (!isAvailable(category, p) || p.getKey().startsWith(LINK) || !matches(p, words)) continue;
                found.add(p);
                // A detail that is switched off comes with the setting that switches it on
                for (Preference q = p; q != null && !host.applies(q); q = host.masterOf(q)) {
                    if (host.masterOf(q) != null) found.add(host.masterOf(q));
                }
            }
            if (found.isEmpty()) return;
            // Results say where the setting lives
            Section section = new Section(category.getKey(), link == null ? category.getTitle() :
                    getContext().getString(R.string.set_search_section, link.getTitle(), category.getTitle()));
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                if (found.contains(category.getPreference(i))) section.front.add(category.getPreference(i));
            }
            sections.add(section);
        });
    }

    private static boolean matches(Preference preference, String[] words) {
        String text = preference.getTitle() + " " + preference.getSummary() + " " + preference.getKey();
        if (preference instanceof ListPreference) text += " " + ((ListPreference) preference).getEntry();
        text = StreamSettings.SettingsFragment.searchable(text);
        for (String word : words) {
            if (!text.contains(word)) return false;
        }
        return true;
    }

    /** Brings the page up to date. Only what has changed is built anew. */
    void show() {
        if (ui == null || !host.isAdded()) return;
        boolean searching = !query.trim().isEmpty();
        List<Section> sections = plan();

        StringBuilder now = new StringBuilder(searching ? "?" : page);
        for (Section section : sections) {
            now.append('\n').append(section.key).append(unfolded.contains(section.key) ? '+' : '-').append(section.title);
            for (Preference p : section.front) now.append(',').append(p.getKey());
            now.append('/');
            for (Preference p : section.more) now.append(',').append(p.getKey());
        }
        boolean tip = !searching && page.equals(MAIN_PAGE) && !Look.preferences(getContext()).getBoolean(TIP_SEEN, false);
        now.append(tip);
        if (!now.toString().equals(shape)) {
            shape = now.toString();
            Set<String> before = new HashSet<>(rows.keySet());
            View focus = findFocus();
            body.removeAllViews();
            boolean label = false;
            for (Section section : sections) {
                if (section.isAllAdvanced() && !label && !searching) {
                    label = true;
                    if (sections.get(0) != section) body.add(label(ui.string(R.string.set_advanced_sections)), null);
                }
                body.add(card(section, before), section.key);
            }
            if (sections.isEmpty()) body.add(empty(), "empty");
            if (tip) body.add(tip(), "tip");
            // A gamepad keeps its place when details appear
            if (focus != null && focus != search && focus.isAttachedToWindow()) focus.requestFocus();
        }
        for (Row row : rows.values()) row.update();

        boolean main = page.equals(MAIN_PAGE);
        Preference link = host.findPreference(LINK + page);
        title.setText(main && !wide || link == null && !main ? ui.string(R.string.set_title) :
                searching ? ui.string(R.string.set_found) : main ? ui.string(R.string.set_common) : link.getTitle());
        back.setVisibility(main && !searching && !wide ? GONE : VISIBLE);
        if (!wide) search.setVisibility(main || searching ? VISIBLE : GONE);
        host.setBackEnabled(!main || searching);
        if (rail != null) fillRail(searching);
    }

    private View label(String text) {
        TextView view = ui.text(text, 13, Look.now.text2);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), 0);
        return view;
    }

    private View empty() {
        LinearLayout card = blank();
        TextView words = ui.text(getContext().getString(R.string.set_no_result, query.trim()), 15, Ui.TEXT);
        words.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
        card.addView(words);
        return card;
    }

    private View tip() {
        LinearLayout card = blank();
        LinearLayout row = ui.row();
        ImageView hand = new ImageView(ui.context);
        hand.setImageDrawable(ui.icon(R.drawable.ic_set_touch, Ui.ACCENT));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
        size.rightMargin = ui.dp(14);
        row.addView(hand, size);
        row.addView(ui.text(ui.string(R.string.set_hold_tip), 13.5f, Look.now.text2));
        row.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
        card.addView(row);
        return card;
    }

    private void fillRail(boolean searching) {
        rail.removeAllViews();
        addPlace(MAIN_PAGE, R.drawable.ic_settings, ui.string(R.string.set_common), !searching && page.equals(MAIN_PAGE));
        host.forEachCategory(category -> {
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference p = category.getPreference(i);
                if (!p.getKey().startsWith(LINK) || !isAvailable(category, p)) continue;
                String target = p.getKey().substring(LINK.length());
                addPlace(target, 0, p.getTitle().toString(), !searching && page.equals(target));
            }
        });
    }

    private void addPlace(String target, int icon, String name, boolean chosen) {
        int color = chosen ? Look.now.onChosen : Ui.TEXT;
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(46));
        row.setPadding(ui.dp(12), ui.dp(6), ui.dp(10), ui.dp(6));
        row.setBackground(chosen ? new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Look.alpha(Ui.FILL, .2)),
                Ui.round(Look.now.chosen, ui.dp(14)), null) : Block.touch(row, 14));
        ui.ring(row, ui.dp(14));
        ImageView image = new ImageView(ui.context);
        Drawable drawable = icon != 0 ? ui.icon(icon, 0) : host.findPreference(LINK + target).getIcon().getConstantState().newDrawable().mutate();
        drawable.setTint(chosen ? Look.now.onChosen : Ui.ACCENT);
        image.setImageDrawable(drawable);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
        size.rightMargin = ui.dp(14);
        row.addView(image, size);
        TextView words = ui.text(name, 14.5f, color);
        if (chosen) words.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.setSelected(chosen);
        row.setOnClickListener(v -> {
            clearSearch();
            trail.clear();
            go(target, null);
        });
        rail.addView(row);
    }

    // ---- Going around ----

    /** Opens a page. Back leads to where the user was. */
    void open(String target) {
        if (!target.equals(page) && !page.equals(MAIN_PAGE)) trail.push(page);
        go(target, null);
    }

    private void go(String target, Preference focus) {
        if (scroll != null) positions.put(page, scroll.getScrollY());
        boolean other = !target.equals(page);
        page = target;
        if (other && !target.equals(MAIN_PAGE)) positions.remove(target);
        if (other) rows.clear();
        show();
        if (other) {
            body.setAlpha(0);
            body.animate().alpha(1).setDuration(160).start();
        }
        if (focus == null) {
            if (other) restorePosition();
            return;
        }
        body.post(() -> point(focus));
    }

    /** Leads to one setting, wherever it is, and lights it up. */
    void jump(Preference wanted) {
        // A detail that is switched off isn't there to be seen
        Preference target = wanted;
        while (!host.applies(target)) target = host.masterOf(target);
        PreferenceCategory category = (PreferenceCategory) target.getParent();
        if (SettingsPlan.isAdvanced(getContext(), rootOf(target).getKey())) unfolded.add(category.getKey());
        String to = StreamSettings.SettingsFragment.pageOf(category);
        boolean searched = !query.isEmpty();
        clearSearch();
        if (!to.equals(page) && !searched) trail.push(page);
        go(to, target);
    }

    private void point(Preference preference) {
        Row row = rows.get(((PreferenceCategory) preference.getParent()).getKey() + '/' + preference.getKey());
        if (row == null || !row.view.isAttachedToWindow()) return;
        View view = row.view;
        Rect place = new Rect(0, 0, view.getWidth(), view.getHeight());
        scroll.offsetDescendantRectToMyCoords(view, place);
        scroll.scrollTo(0, Math.max(0, place.top - Math.max(ui.dp(24), (scroll.getHeight() - place.height()) / 3)));
        GradientDrawable light = Ui.round(Ui.FILL, ui.dp(12));
        light.setBounds(0, 0, view.getWidth(), view.getHeight());
        light.setAlpha(0);
        view.getOverlay().add(light);
        ValueAnimator flash = ValueAnimator.ofInt(0, 90, 60, 90, 0);
        flash.setDuration(1600);
        flash.addUpdateListener(a -> {
            light.setAlpha((int) a.getAnimatedValue());
            view.invalidate();
        });
        flash.start();
        if (!view.isInTouchMode()) view.requestFocus();
    }

    private void clearSearch() {
        if (query.isEmpty()) return;
        query = "";
        search.setText("");
        search.clearFocus();
        ((InputMethodManager) getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(getWindowToken(), 0);
        requestFocus();
    }

    /** Leaves the search or the page. Returns false on the main page. */
    boolean goBack() {
        if (ui == null) return false;
        if (!query.isEmpty()) {
            clearSearch();
            show();
            restorePosition();
            return true;
        }
        if (page.equals(MAIN_PAGE) && trail.isEmpty()) {
            if (wide) host.requireActivity().onBackPressed();
            return false;
        }
        go(trail.isEmpty() ? MAIN_PAGE : trail.pop(), null);
        return true;
    }

    // ---- Cards ----

    private LinearLayout blank() {
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        card.setBackground(new Block(card, Block.CARD, -1, 0));
        return card;
    }

    private View card(Section section, Set<String> before) {
        LinearLayout card = blank();
        boolean open = unfolded.contains(section.key);
        if (section.isAllAdvanced()) {
            card.addView(fold(section, section.title.toString(), getResources().getQuantityString(R.plurals.set_count, section.more.size(), section.more.size()), open));
            if (open) addRows(card, section, section.more, before);
        } else {
            TextView name = ui.text(section.title.toString(), 13, Ui.ACCENT);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(4));
            if (android.os.Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
            card.addView(name);
            addRows(card, section, section.front, before);
            if (!section.more.isEmpty()) {
                card.addView(line());
                card.addView(fold(section, ui.string(R.string.set_advanced), names(section.more), open));
                if (open) addRows(card, section, section.more, before);
            }
        }
        if (!section.related.isEmpty() && (open || !section.isAllAdvanced())) card.addView(related(section.related));
        return card;
    }

    private static String names(List<Preference> preferences) {
        StringBuilder text = new StringBuilder();
        for (Preference p : preferences) text.append(text.length() == 0 ? "" : ", ").append(p.getTitle());
        return text.toString();
    }

    private View line() {
        View line = new View(ui.context);
        line.setBackgroundColor(Look.alpha(Ui.TEXT, .09));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, ui.dp(.8f)));
        params.setMargins(ui.dp(4), ui.dp(3), ui.dp(4), ui.dp(3));
        line.setLayoutParams(params);
        return line;
    }

    /** Opens and closes the advanced part of a card. */
    private View fold(Section section, String name, String hint, boolean open) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(44));
        row.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        row.setBackground(Block.touch(row, 12));
        ui.ring(row, ui.dp(12));
        LinearLayout words = ui.column();
        TextView first = ui.text(name, section.isAllAdvanced() ? 15 : 14, section.isAllAdvanced() ? Ui.TEXT : Look.now.text2);
        words.addView(first);
        if (!open) {
            TextView second = ui.text(hint, 12.5f, Ui.HINT);
            second.setSingleLine();
            second.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(second);
        }
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView arrow = new ImageView(ui.context);
        arrow.setImageDrawable(ui.icon(R.drawable.ic_set_down, Ui.HINT));
        arrow.setRotation(open ? 180 : 0);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
        size.leftMargin = ui.dp(10);
        row.addView(arrow, size);
        row.setContentDescription(name + ", " + ui.string(open ? R.string.set_fold_in : R.string.set_fold_out));
        row.setOnClickListener(v -> {
            if (!unfolded.remove(section.key)) unfolded.add(section.key);
            show();
        });
        return row;
    }

    private View related(List<Preference> preferences) {
        LinearLayout column = ui.column();
        column.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        TextView label = ui.text(ui.string(R.string.set_related), 12, Ui.HINT);
        label.setPadding(0, 0, 0, ui.dp(6));
        column.addView(label);
        Ui.Flow flow = new Ui.Flow(ui.context, ui.dp(6));
        for (Preference preference : preferences) {
            TextView chip = ui.text(preference.getTitle().toString(), 12.5f, Look.now.text2);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setSingleLine();
            // After the line above, which would replace it
            chip.setMinHeight(ui.dp(36));
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setPadding(ui.dp(12), 0, ui.dp(8), 0);
            Drawable arrow = ui.icon(R.drawable.ic_set_next, Ui.ACCENT);
            arrow.setBounds(0, 0, ui.dp(14), ui.dp(14));
            chip.setCompoundDrawables(null, null, arrow, null);
            chip.setCompoundDrawablePadding(ui.dp(4));
            chip.setBackground(Block.pressable(chip, Block.TILE, 18, 0));
            ui.ring(chip, ui.dp(18));
            chip.setOnClickListener(v -> jump(preference));
            flow.addView(chip);
        }
        column.addView(flow);
        return column;
    }

    private void addRows(LinearLayout card, Section section, List<Preference> preferences, Set<String> before) {
        boolean first = true;
        for (Preference preference : preferences) {
            String key = section.key + '/' + preference.getKey();
            Row row = rows.get(key);
            if (row == null) {
                row = new Row(preference);
                rows.put(key, row);
            }
            ViewGroup parent = (ViewGroup) row.view.getParent();
            if (parent != null) parent.removeView(row.view);
            boolean detail = host.masterOf(preference) != null && preferences.contains(host.masterOf(preference));
            if (!first && !detail) card.addView(line());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.leftMargin = detail ? ui.dp(18) : 0;
            card.addView(row.view, params);
            if (!before.isEmpty() && !before.contains(key)) {
                row.view.setAlpha(0);
                row.view.animate().alpha(1).setDuration(200).start();
            }
            first = false;
        }
    }

    // ---- One setting ----

    private final class Row {
        final Preference preference;
        final LinearLayout view;
        private final TextView name, hint;
        private TextView value;
        private Ui.Toggle toggle;
        private SeekBar bar;
        private FrameLayout slot;
        private int shownChoice = -2;
        private boolean dragging;

        @SuppressLint("ClickableViewAccessibility")
        Row(Preference preference) {
            this.preference = preference;
            boolean link = preference.getKey().startsWith(LINK);
            view = ui.column();
            view.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
            view.setBackground(Block.touch(view, 12));
            LinearLayout top = ui.row();
            top.setMinimumHeight(ui.dp(link ? 44 : 36));
            view.addView(top);

            if (preference.getIcon() != null) {
                ImageView image = new ImageView(ui.context);
                image.setImageDrawable(preference.getIcon().getConstantState().newDrawable().mutate());
                image.getDrawable().setTint(Look.now.onChosen);
                image.setBackground(Ui.round(Look.now.chosen, ui.dp(12)));
                image.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38));
                size.rightMargin = ui.dp(14);
                top.addView(image, size);
            }
            LinearLayout words = ui.column();
            name = ui.text("", 15, Ui.TEXT);
            words.addView(name);
            if (preference instanceof ListPreference && !isShort((ListPreference) preference)) {
                value = ui.text("", 13.5f, Ui.ACCENT);
                words.addView(value);
            }
            hint = ui.text("", 12.5f, Ui.HINT);
            words.addView(hint);
            top.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            if (preference instanceof TwoStatePreference) {
                toggle = new Ui.Toggle(ui.context, ((TwoStatePreference) preference).isChecked());
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(44), ui.dp(26));
                size.leftMargin = ui.dp(14);
                top.addView(toggle, size);
                view.setAccessibilityDelegate(new AccessibilityDelegate() {
                    @Override
                    public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName("android.widget.Switch");
                        info.setCheckable(true);
                        info.setChecked(((TwoStatePreference) preference).isChecked());
                    }
                });
            } else if (preference instanceof SeekBarPreference) {
                addSlider(top);
            } else if (preference instanceof ListPreference) {
                if (value == null) {
                    top.setMinimumHeight(ui.dp(26));
                    addSlot();
                }
                else addArrow(top, R.drawable.ic_set_down);
            } else if (preference.getKey().equals(Look.PALETTE) || preference.getKey().equals(Look.ACCENT) || preference.getKey().equals(Look.BLOCK)) {
                // Tapping a sample stores it, and that brings up the new look
                Runnable nothing = () -> {
                };
                addSlot();
                slot.addView(preference.getKey().equals(Look.PALETTE) ? LookSamples.palettes(ui, nothing) :
                        preference.getKey().equals(Look.ACCENT) ? LookSamples.accents(ui, nothing) : LookSamples.blocks(ui, nothing));
            } else {
                addArrow(top, R.drawable.ic_set_next);
            }

            if (slot == null && bar == null) {
                view.setOnClickListener(v -> host.click(preference));
                view.setFocusable(true);
                ui.ring(view, ui.dp(12));
            }
            view.setOnLongClickListener(v -> {
                hold(preference);
                return true;
            });
        }

        private void addArrow(LinearLayout top, int icon) {
            ImageView arrow = new ImageView(ui.context);
            arrow.setImageDrawable(ui.icon(icon, Ui.HINT));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
            size.leftMargin = ui.dp(12);
            top.addView(arrow, size);
        }

        private void addSlot() {
            slot = new FrameLayout(ui.context);
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wide.topMargin = ui.dp(4);
            view.addView(slot, wide);
        }

        private void addSlider(LinearLayout top) {
            SeekBarPreference number = (SeekBarPreference) preference;
            value = ui.text("", 13.5f, Ui.ACCENT);
            value.setGravity(Gravity.CENTER);
            value.setMinHeight(ui.dp(34));
            value.setPadding(ui.dp(10), 0, ui.dp(10), 0);
            value.setBackground(Block.pressable(value, Block.TILE, 12, 0));
            ui.ring(value, ui.dp(12));
            value.setOnClickListener(v -> type(number));
            LinearLayout.LayoutParams right = Ui.wrap();
            right.leftMargin = ui.dp(10);
            top.addView(value, right);
            bar = ui.bar();
            bar.setMax(steps(number));
            bar.setContentDescription(preference.getTitle());
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    value.setText(number.format(valueAt(number, progress)));
                    if (!dragging) number.choose(valueAt(number, progress));
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    dragging = true;
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    dragging = false;
                    number.choose(valueAt(number, seekBar.getProgress()));
                }
            });
            view.addView(bar);
        }

        void update() {
            boolean on = preference.isEnabled();
            name.setText(preference.getTitle());
            setOrHide(hint, preference.getSummary());
            view.setEnabled(on);
            name.setAlpha(on ? 1 : .45f);
            hint.setAlpha(on ? 1 : .6f);
            if (toggle != null) {
                toggle.setEnabled(on);
                boolean checked = ((TwoStatePreference) preference).isChecked();
                if (toggle.isAttachedToWindow() && toggle.isShown()) toggle.set(checked);
                else toggle.put(checked);
            } else if (bar != null) {
                bar.setEnabled(on);
                value.setEnabled(on);
                if (!dragging) {
                    SeekBarPreference number = (SeekBarPreference) preference;
                    value.setText(number.format(number.getValue()));
                    bar.setProgress(progressOf(number, number.getValue()));
                }
            } else if (preference instanceof ListPreference) {
                ListPreference list = (ListPreference) preference;
                if (value != null) {
                    CharSequence entry = list.getEntry();
                    setOrHide(value, entry == null ? list.getValue() : entry);
                    return;
                }
                int choice = list.findIndexOfValue(list.getValue());
                if (choice == shownChoice) return;
                shownChoice = choice;
                String[] names = new String[list.getEntries().length];
                for (int i = 0; i < names.length; i++) names[i] = list.getEntries()[i].toString();
                slot.removeAllViews();
                slot.addView(ui.choices(names, choice, index -> {
                    shownChoice = index;
                    host.choose(list, index);
                }));
            }
        }
    }

    private static void setOrHide(TextView view, CharSequence text) {
        view.setVisibility(TextUtils.isEmpty(text) ? GONE : VISIBLE);
        view.setText(text);
    }

    /** Few and short enough to stand side by side. */
    private static boolean isShort(ListPreference list) {
        CharSequence[] names = list.getEntries();
        if (names == null || names.length > 4) return false;
        int letters = 0;
        for (CharSequence name : names) letters += name.length() + 4;
        return letters <= 44;
    }

    // Large ranges get finer steps at their lower end, where they matter most

    private static boolean isCurved(SeekBarPreference p) {
        return p.min >= 0 && (p.max - p.min) / p.step > 400 && p.divisor > 1;
    }

    private static int steps(SeekBarPreference p) {
        return isCurved(p) ? 200 : Math.max(1, (p.max - p.min) / p.step);
    }

    private static int valueAt(SeekBarPreference p, int progress) {
        if (!isCurved(p)) return Math.min(p.max, p.min + progress * p.step);
        double share = progress / 200.0, value = p.min + (p.max - p.min) * share * share;
        // Whole units look better than halves once they are small steps
        int step = value > 20 * p.divisor ? Math.max(p.step, p.divisor) : p.step;
        return Math.max(p.min, Math.min(p.max, (int) Math.round(value / step) * step));
    }

    private static int progressOf(SeekBarPreference p, int value) {
        double share = Math.max(0, Math.min(1, (value - p.min) / (double) (p.max - p.min)));
        return (int) Math.round(isCurved(p) ? 200 * Math.sqrt(share) : steps(p) * share);
    }

    private void type(SeekBarPreference number) {
        if (number.typing != null) {
            number.typing.run();
            return;
        }
        String now = number.divisor == 1 ? String.valueOf(number.getValue()) : String.valueOf(number.getValue() / (float) number.divisor);
        ui.askText(number.getTitle().toString(), getContext().getString(R.string.set_type_range, number.format(number.min), number.format(number.max)), now, "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL, text -> {
                    try {
                        int value = Math.round(Float.parseFloat(text.replace(',', '.')) * number.divisor);
                        number.choose(Math.max(number.min, Math.min(number.max, value)));
                    } catch (NumberFormatException ignored) {
                        // Nothing usable was typed, so nothing changes
                    }
                });
    }

    // ---- Holding a setting ----

    private void hold(Preference preference) {
        Look.preferences(getContext()).edit().putBoolean(TIP_SEEN, true).apply();
        String key = preference.getKey();
        PreferenceCategory category = (PreferenceCategory) preference.getParent();
        AlertDialog[] dialog = new AlertDialog[1];
        LinearLayout list = ui.column();
        if (!TextUtils.isEmpty(preference.getSummary()) && !key.startsWith(LINK)) list.addView(ui.note(preference.getSummary().toString()));

        list.addView(ui.toggle(R.drawable.ic_set_pin, ui.string(R.string.set_pin), ui.string(R.string.set_pin_hint), SettingsPlan.isPinned(getContext(), key), on -> {
            SettingsPlan.switchPin(getContext(), key);
            show();
        }));
        if (host.masterOf(preference) == null && !category.getKey().startsWith(MAIN_PAGE + ".")) {
            list.addView(ui.toggle(R.drawable.ic_set_down, ui.string(R.string.set_put_away), ui.string(R.string.set_put_away_hint), SettingsPlan.isAdvanced(getContext(), key), on -> {
                SettingsPlan.switchPlace(getContext(), key);
                if (on) unfolded.add(category.getKey());
                show();
            }));
        }
        QuickMenu.Item item = SettingsPlan.MENU.get(key);
        if (item != null) {
            list.addView(ui.toggle(R.drawable.ic_set_menu, ui.string(R.string.set_in_menu), getContext().getString(R.string.set_in_menu_hint, ui.string(item.title)),
                    QuickMenu.load(getContext()).quick.contains(item), on -> QuickMenu.place(getContext(), item, on)));
        }
        String usual = host.usualValue(preference);
        if (usual != null) {
            list.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.set_reset), usual, Ui.TEXT, () -> {
                dialog[0].dismiss();
                host.reset(preference);
            }));
        }
        List<Preference> near = new ArrayList<>();
        if (!query.isEmpty() || !StreamSettings.SettingsFragment.pageOf(category).equals(page)) near.add(preference);
        for (String other : SettingsPlan.related(category.getKey())) {
            Preference p = host.findPreference(other);
            if (p != null && p != preference && isAvailable((PreferenceCategory) p.getParent(), p)) near.add(p);
        }
        if (!near.isEmpty() && !key.startsWith(LINK)) {
            list.addView(ui.heading(ui.string(R.string.set_related)));
            for (Preference p : near) {
                list.addView(ui.entry(R.drawable.ic_set_next, p == preference ? ui.string(R.string.set_show_place) : p.getTitle().toString(), null, Ui.TEXT, () -> {
                    dialog[0].dismiss();
                    jump(p);
                }));
            }
        }
        dialog[0] = ui.card(host.requireActivity(), preference.getTitle().toString(), null, list, null, 440);
    }

    // ---- Cards side by side ----

    private static final class Place extends MarginLayoutParams {
        final String key;
        int column = -1;

        Place(String key) {
            super(MATCH_PARENT, WRAP_CONTENT);
            this.key = key;
        }
    }

    /** One column on phones, two where there is room. A card stays in its column when others grow. */
    private final class Columns extends ViewGroup {
        private final Map<String, Integer> known = new HashMap<>();
        private int columns;

        Columns() {
            super(ui.context);
            setClipChildren(false);
        }

        /** @param key null for a label across all columns */
        void add(View view, String key) {
            addView(view, new Place(key));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int now = width >= ui.dp(700) ? 2 : 1;
            if (now != columns) known.clear();
            columns = now;
            setMeasuredDimension(width, arrange(width, false));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            arrange(r - l, true);
        }

        private int arrange(int width, boolean place) {
            int gap = ui.dp(14), room = Math.min(width, ui.dp(columns == 2 ? 1240 : 720));
            int one = (room - gap * (columns - 1)) / columns, left = (width - room) / 2;
            int[] y = new int[columns];
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                Place params = (Place) child.getLayoutParams();
                boolean across = params.key == null;
                if (!place) {
                    child.measure(MeasureSpec.makeMeasureSpec(across ? room : one, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                }
                int column = 0, height = child.getMeasuredHeight();
                if (across) {
                    int lowest = 0;
                    for (int bottom : y) lowest = Math.max(lowest, bottom);
                    if (place) child.layout(left, lowest, left + room, lowest + height);
                    java.util.Arrays.fill(y, lowest + height + gap / 2);
                    continue;
                }
                // Search results are other cards under the same names
                String name = page + '/' + query + '/' + params.key;
                Integer before = known.get(name);
                if (before != null && before < columns) {
                    column = before;
                } else {
                    for (int k = 1; k < columns; k++) {
                        if (y[k] < y[column]) column = k;
                    }
                    known.put(name, column);
                }
                int x = left + column * (one + gap);
                if (place) child.layout(x, y[column], x + one, y[column] + height);
                y[column] += height + gap;
            }
            int bottom = 0;
            for (int end : y) bottom = Math.max(bottom, end);
            return bottom;
        }
    }
}
