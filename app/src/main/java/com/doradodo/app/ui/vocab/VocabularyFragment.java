package com.doradodo.app.ui.vocab;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.doradodo.app.R;
import com.doradodo.app.ui.common.PullToRefresh;
import com.doradodo.app.ui.ds.DsFragment;
import com.doradodo.app.ui.ds.Ui;

import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/** Vocabulary home: review card, hot packs and the first word packs. */
@AndroidEntryPoint
public class VocabularyFragment extends DsFragment {

    private static final int GOAL_BLUE = 0xFF1CB0F6;
    private static final int GOAL_SHADOW = 0x401CAFF7;

    private Ui.Screen screen;
    private TextView streakText;
    private SwipeRefreshLayout refresh;
    private VocabViewModel viewModel;
    @Nullable private VocabViewModel.Library current;
    @Nullable private VocabViewModel.DailyGoal goal;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        screen = new Ui.Screen(c, 110);

        LinearLayout header = Ui.row(c);
        TextView title = Ui.text(c, c.getString(R.string.vocab_title), 26, 700, Ui.INK);
        header.addView(title, Ui.weight(1f));
        LinearLayout streak = Ui.row(c);
        streak.setBackground(Ui.shape(c, Ui.AMBER_TINT, 999));
        streak.setPadding(Ui.dp(c, 11), Ui.dp(c, 7), Ui.dp(c, 11), Ui.dp(c, 7));
        streak.addView(Ui.icon(c, R.drawable.ic_ds_fire, 16, Ui.AMBER));
        streakText = Ui.text(c, "", 13, 700, Ui.AMBER_INK);
        LinearLayout.LayoutParams sp = Ui.wrap();
        sp.leftMargin = Ui.dp(c, 6);
        streak.addView(streakText, sp);
        header.addView(streak, Ui.wrap());
        screen.top.addView(header, Ui.matchWidth());
        screen.top.setPadding(Ui.dp(c, 20), Ui.dp(c, 24), Ui.dp(c, 20), Ui.dp(c, 4));

        refresh = PullToRefresh.wrap(c, screen.root, screen.scroll, this::reload);
        return refresh;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(VocabViewModel.class);
        viewModel.user().observe(getViewLifecycleOwner(), user -> {
            int n = user == null ? 0 : user.streakCount;
            streakText.setText(getString(R.string.vocab_streak, n));
        });
        viewModel.library().observe(getViewLifecycleOwner(), library -> {
            current = library;
            bind(library);
            PullToRefresh.finish(refresh, true, null);
        });
        viewModel.dailyGoal().observe(getViewLifecycleOwner(), g -> {
            goal = g;
            if (current != null) {
                bind(current);
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.load();
    }

    private void reload() {
        viewModel.load();
    }

    private void bind(VocabViewModel.Library library) {
        Context c = requireContext();
        LinearLayout body = screen.body;
        body.removeAllViews();

        // Review card
        LinearLayout review = Ui.column(c);
        review.setBackground(Ui.shape(c, Ui.GREEN, 20));
        review.setElevation(Ui.dp(c, 4));
        review.addView(Ui.headerImage(c, R.drawable.art_review, 88, 20));
        LinearLayout reviewBody = Ui.column(c);
        reviewBody.setPadding(Ui.dp(c, 18), Ui.dp(c, 16), Ui.dp(c, 18), Ui.dp(c, 18));
        review.addView(reviewBody, Ui.matchWidth());
        LinearLayout label = Ui.row(c);
        label.setGravity(Gravity.BOTTOM);
        TextView small = Ui.text(c, c.getString(R.string.vocab_review_caps) + " ", 12, 600, 0xD9FFFFFF);
        small.setLetterSpacing(0.05f);
        label.addView(small, Ui.wrap());
        label.addView(Ui.text(c, Ui.plural(c, R.plurals.plural_words, library.dueCount), 20, 700, Color.WHITE), Ui.wrap());
        reviewBody.addView(label, Ui.wrap());
        TextView reviewNow = Ui.text(c, library.dueCount == 0 ? c.getString(R.string.vocab_nothing_due) : c.getString(R.string.vocab_review_now), 14, 700, Ui.GREEN_INK);
        reviewNow.setGravity(Gravity.CENTER);
        reviewNow.setBackground(Ui.shape(c, Color.WHITE, 12));
        reviewNow.setMinHeight(Ui.dp(c, 44));
        reviewNow.setClickable(true);
        reviewNow.setOnClickListener(v -> {
            if (library.dueCount > 0) {
                go(R.id.action_vocab_to_practice, packArgs(null));
            } else if (!library.packs.isEmpty()) {
                go(R.id.action_vocab_to_pack, packArgs(library.packs.get(0).id));
            }
        });
        Ui.add(reviewBody, reviewNow, 14);
        body.addView(review, Ui.matchWidth());

        if (goal != null) {
            Ui.add(body, goalCard(c, goal), 12);
        }

        if (library.packs.isEmpty()) {
            return;
        }

        // Hot packs: the packs with the most words still to learn.
        List<VocabViewModel.Pack> hot = new ArrayList<>(library.packs);
        hot.sort((a, b) -> (b.total() - b.learned) - (a.total() - a.learned));
        LinearLayout hotHeader = Ui.row(c);
        hotHeader.addView(Ui.icon(c, R.drawable.ic_ds_fire, 18, Ui.ORANGE));
        LinearLayout.LayoutParams tp = Ui.weight(1f);
        tp.leftMargin = Ui.dp(c, 6);
        hotHeader.addView(Ui.text(c, c.getString(R.string.vocab_hot_packs), 18, 700, Ui.INK), tp);
        hotHeader.addView(seeAll(c));
        Ui.add(body, hotHeader, 22);

        LinearLayout hotRow = Ui.row(c);
        hotRow.setBaselineAligned(false);
        hotRow.setWeightSum(2f);
        for (int i = 0; i < Math.min(2, hot.size()); i++) {
            VocabViewModel.Pack pack = hot.get(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i == 1) {
                p.leftMargin = Ui.dp(c, 8);
            }
            hotRow.addView(hotCard(c, pack, i), p);
        }
        Ui.add(body, hotRow, 10);

        // Word packs
        LinearLayout packsHeader = Ui.row(c);
        packsHeader.addView(Ui.text(c, c.getString(R.string.vocab_word_packs), 18, 700, Ui.INK), Ui.weight(1f));
        packsHeader.addView(seeAll(c));
        Ui.add(body, packsHeader, 22);
        // Grid: 2 columns, 1 row.
        LinearLayout packsRow = Ui.row(c);
        packsRow.setBaselineAligned(false);
        packsRow.setWeightSum(2f);
        for (int i = 0; i < Math.min(2, library.packs.size()); i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i == 1) {
                p.leftMargin = Ui.dp(c, 8);
            }
            packsRow.addView(packCard(c, library.packs.get(i)), p);
        }
        Ui.add(body, packsRow, 12);
    }

    /** Today's study minutes against the daily target, under the review card. */
    private View goalCard(Context c, VocabViewModel.DailyGoal goal) {
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.shape(c, GOAL_BLUE, 22));
        card.setElevation(Ui.dp(c, 4));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            card.setOutlineSpotShadowColor(GOAL_SHADOW);
        }
        card.setPadding(Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 31));

        LinearLayout top = Ui.row(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = new FrameLayout(c);
        badge.setBackground(Ui.shape(c, 0x40FFFFFF, 26));
        badge.addView(Ui.icon(c, R.drawable.ic_ds_target, 24, Color.WHITE),
                new FrameLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24), Gravity.CENTER));
        top.addView(badge, new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52)));

        LinearLayout texts = Ui.column(c);
        TextView label = Ui.text(c, c.getString(R.string.vocab_daily_goal), 13, 600, 0xE6FFFFFF);
        label.setLetterSpacing(0.08f);
        texts.addView(label, Ui.wrap());
        texts.addView(Ui.text(c, c.getString(R.string.vocab_goal_words, goal.words, goal.targetWords),
                24, 700, Color.WHITE), Ui.wrap());
        LinearLayout.LayoutParams tp = Ui.weight(1f);
        tp.leftMargin = Ui.dp(c, 15);
        top.addView(texts, tp);

        top.addView(Ui.icon(c, R.drawable.ic_ds_chevron, 20, Color.WHITE));
        card.addView(top, Ui.matchWidth());

        View bar = Ui.progress(c, goal.percent(), Color.WHITE);
        bar.setBackground(Ui.shape(c, 0x59FFFFFF, 999));
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 10)));
        Ui.add(card, bar, 12);
        return card;
    }

    private TextView seeAll(Context c) {
        TextView t = Ui.text(c, c.getString(R.string.vocab_see_all), 13, 600, Ui.GREEN);
        t.setMinHeight(Ui.dp(c, 44));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v -> go(R.id.action_vocab_to_all_packs, null));
        return t;
    }

    private View hotCard(Context c, VocabViewModel.Pack pack, int position) {
        int[] tone = Ui.TONES[position == 0 ? 2 : 1];
        int tint = tone[1];
        int ink = tone[2];
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.shape(c, tint, 16));
        card.addView(Ui.headerImage(c, PackArt.resolve(c, pack.id), 56, 16));
        LinearLayout content = Ui.column(c);
        content.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
        card.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        card.setClickable(true);
        card.setOnClickListener(v -> go(R.id.action_vocab_to_pack, packArgs(pack.id)));
        TextView name = Ui.text(c, pack.title, 14, 700, ink);
        name.setMaxLines(3);
        content.addView(name, Ui.matchWidth());
        TextView sub = Ui.text(c, c.getString(R.string.vocab_to_go, pack.total() - pack.learned), 11, 400, ink);
        Ui.add(content, sub, 3);
        View grow = new View(c);
        content.addView(grow, new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout foot = Ui.row(c);
        foot.addView(Ui.text(c, Ui.plural(c, R.plurals.plural_words, pack.total()), 10, 600, ink), Ui.weight(1f));
        TextView go = Ui.text(c, c.getString(R.string.vocab_practice_now), 11, 700, ink);
        go.setBackground(Ui.shape(c, Color.WHITE, 999));
        go.setPadding(Ui.dp(c, 8), Ui.dp(c, 5), Ui.dp(c, 8), Ui.dp(c, 5));
        go.setSingleLine(true);
        go.setOnClickListener(v -> go(R.id.action_vocab_to_practice, packArgs(pack.id)));
        foot.addView(go, Ui.wrap());
        Ui.add(content, foot, 10);
        return card;
    }

    private View packCard(Context c, VocabViewModel.Pack pack) {
        int[] tone = Ui.TONES[pack.tone];
        LinearLayout card = Ui.card(c, 0, 18);
        card.addView(Ui.headerImage(c, PackArt.resolve(c, pack.id), 72, 18));
        LinearLayout content = Ui.column(c);
        content.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 16));
        card.addView(content, Ui.matchWidth());
        card.setClickable(true);
        card.setOnClickListener(v -> go(R.id.action_vocab_to_pack, packArgs(pack.id)));
        // Two cards share a row, so the title, count and chips each get their own line.
        TextView title = Ui.text(c, pack.title, 16, 700, Ui.INK);
        title.setMaxLines(2);
        content.addView(title, Ui.matchWidth());
        Ui.add(content, Ui.text(c, c.getString(R.string.vocab_learned_of, pack.learned, pack.total()), 12, 400, Ui.MUTED), 4);
        Ui.add(content, Ui.progress(c, pack.percent(), tone[0]), 10);
        LinearLayout chips = Ui.row(c);
        for (int i = 0; i < Math.min(1, pack.words.size()); i++) {
            LinearLayout.LayoutParams p = Ui.wrap();
            p.rightMargin = Ui.dp(c, 6);
            chips.addView(Ui.pill(c, pack.words.get(i).term, tone[1], tone[2], 12), p);
        }
        if (pack.total() > 1) {
            chips.addView(Ui.pill(c, c.getString(R.string.vocab_more, pack.total() - 1), Ui.CHIP, Ui.MUTED, 12), Ui.wrap());
        }
        Ui.add(content, chips, 12);
        return card;
    }
}
