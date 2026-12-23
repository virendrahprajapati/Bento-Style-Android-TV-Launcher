package com.virendra.bentotv;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen "DISCOVER" swipe deck.
 * Always fetches a fresh batch of un-swiped Hindi, Gujarati, and Hindi-dubbed titles.
 * Likes and passes persist in TasteStore so For You recommendations continuously adapt.
 */
public final class SwipeActivity extends Activity {
    private static final int DECK_SIZE = 12;

    private View backdrop;
    private TextView counterView, providerView, titleView, metaView, overviewView, frontRating;
    private LinearLayout progressSegments;
    private ProgressBar loading;
    private View actions;
    private TextView btnPass, btnWatch, btnLike;
    private View cardFront, cardNext, cardThird;
    private ImageView imgFront, imgNext, imgThird;

    private TasteStore taste;
    private final List<MediaItem> deck = new ArrayList<>();
    private int index = 0;
    private boolean animating = false;
    private boolean doneState = false;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_swipe);
        taste = new TasteStore(this);

        backdrop = findViewById(R.id.swBackdrop);
        counterView = findViewById(R.id.swCounter);
        progressSegments = findViewById(R.id.swProgressSegments);
        providerView = findViewById(R.id.swProvider);
        titleView = findViewById(R.id.swTitle);
        metaView = findViewById(R.id.swMeta);
        overviewView = findViewById(R.id.swOverview);
        loading = findViewById(R.id.swLoading);
        actions = findViewById(R.id.swActions);
        btnPass = findViewById(R.id.swBtnPass);
        btnWatch = findViewById(R.id.swBtnWatch);
        btnLike = findViewById(R.id.swBtnLike);
        cardFront = findViewById(R.id.swCardFront);
        cardNext = findViewById(R.id.swCardNext);
        cardThird = findViewById(R.id.swCardThird);
        imgFront = findViewById(R.id.swImgFront);
        imgNext = findViewById(R.id.swImgNext);
        imgThird = findViewById(R.id.swImgThird);
        frontRating = findViewById(R.id.swFrontRating);

        cardFront.setClipToOutline(true);
        cardNext.setClipToOutline(true);
        cardThird.setClipToOutline(true);

        applyBackdrop(0xFF33262B);
        buildSegments(DECK_SIZE);

        View.OnFocusChangeListener scaleFocus = (v, focused) -> v.animate()
                .scaleX(focused ? 1.07f : 1f).scaleY(focused ? 1.07f : 1f)
                .setDuration(130).start();
        btnPass.setOnFocusChangeListener(scaleFocus);
        btnWatch.setOnFocusChangeListener(scaleFocus);
        btnLike.setOnFocusChangeListener(scaleFocus);

        btnPass.setOnClickListener(v -> swipe(false));
        btnLike.setOnClickListener(v -> swipe(true));
        btnWatch.setOnClickListener(v -> {
            if (doneState) {
                loadFreshDeck();
            } else if (index < deck.size()) {
                OttLauncher.open(this, deck.get(index));
            }
        });

        loadFreshDeck();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                return true; // Keep remote locked cleanly on the card controls.
            }
            if (!doneState && !animating && index < deck.size()) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    pulseButton(btnPass);
                    swipe(false);
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    pulseButton(btnLike);
                    swipe(true);
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                    pulseButton(btnWatch);
                    OttLauncher.open(this, deck.get(index));
                    return true;
                }
            } else if (doneState && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
                loadFreshDeck();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void pulseButton(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(90)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    private void loadFreshDeck() {
        doneState = false;
        index = 0;
        deck.clear();
        loading.setVisibility(View.VISIBLE);
        actions.setVisibility(View.INVISIBLE);
        providerView.setVisibility(View.INVISIBLE);
        counterView.setText("DISCOVER  ·  LOADING");
        titleView.setText("Finding fresh picks...");
        metaView.setText("");
        overviewView.setText("");
        cardFront.setVisibility(View.INVISIBLE);
        cardNext.setVisibility(View.INVISIBLE);
        cardThird.setVisibility(View.INVISIBLE);

        MediaRepository.fetchSwipeDeck(taste, DECK_SIZE, items -> {
            if (isFinishing() || isDestroyed()) return;
            loading.setVisibility(View.GONE);
            if (items == null || items.isEmpty()) {
                counterView.setText("DISCOVER  ·  OFFLINE");
                titleView.setText("No titles loaded");
                overviewView.setText("Check your TV internet connection and press Back to retry.");
                return;
            }
            deck.addAll(items);
            buildSegments(deck.size());
            actions.setVisibility(View.VISIBLE);
            btnPass.setVisibility(View.VISIBLE);
            btnLike.setVisibility(View.VISIBLE);
            btnWatch.setText("▶  Watch now");
            showCurrentCard();
            btnWatch.requestFocus();
        });
    }

    private void showCurrentCard() {
        if (index >= deck.size()) {
            showDoneState();
            return;
        }
        MediaItem cur = deck.get(index);
        counterView.setText("DISCOVER  ·  " + (index + 1) + " OF " + deck.size());
        updateSegments(index, deck.size());

        providerView.setVisibility(View.VISIBLE);
        providerView.setText(cur.providerName);
        GradientDrawable badge = new GradientDrawable();
        badge.setColor(cur.providerColor);
        badge.setCornerRadius(14f * getResources().getDisplayMetrics().density);
        providerView.setBackground(badge);

        titleView.setText(cur.title);
        metaView.setText(cur.metaLine());
        overviewView.setText(cur.overview.isEmpty() ? "Available to stream on " + cur.providerName + "." : cur.overview);
        frontRating.setText(cur.shortRating());
        frontRating.setVisibility(cur.imdbScore > 0 ? View.VISIBLE : View.GONE);

        cardFront.setVisibility(View.VISIBLE);
        cardFront.setTranslationX(-18f * getResources().getDisplayMetrics().density);
        cardFront.setRotation(0f);
        cardFront.setAlpha(1f);

        MediaCache cache = MediaCache.get(this);
        cache.load(imgFront, cur.posterLargeUrl, color -> {
            if (!isFinishing() && !isDestroyed()) applyBackdrop(color);
        });

        if (index + 1 < deck.size()) {
            cardNext.setVisibility(View.VISIBLE);
            cache.load(imgNext, deck.get(index + 1).posterUrl);
        } else {
            cardNext.setVisibility(View.INVISIBLE);
        }
        if (index + 2 < deck.size()) {
            cardThird.setVisibility(View.VISIBLE);
            cache.load(imgThird, deck.get(index + 2).posterUrl);
        } else {
            cardThird.setVisibility(View.INVISIBLE);
        }
    }

    private void swipe(boolean liked) {
        if (animating || doneState || index >= deck.size()) return;
        animating = true;
        MediaItem item = deck.get(index);
        if (liked) {
            taste.recordLike(item);
            Toast.makeText(this, "♥ Liked " + item.title, Toast.LENGTH_SHORT).show();
        } else {
            taste.recordPass(item);
        }

        float dir = liked ? 1f : -1f;
        cardFront.animate()
                .translationX(dir * 520f)
                .rotation(dir * 12f)
                .alpha(0f)
                .setDuration(220)
                .withEndAction(() -> {
                    index++;
                    animating = false;
                    showCurrentCard();
                }).start();
    }

    private void showDoneState() {
        doneState = true;
        updateSegments(deck.size(), deck.size());
        counterView.setText("DISCOVER  ·  ALL DONE");
        providerView.setVisibility(View.INVISIBLE);
        titleView.setText("Taste saved!");
        metaView.setText("Your For You picks are now updated.");
        overviewView.setText("Load another fresh batch anytime to keep refining your Hindi & Gujarati recommendations.");
        cardFront.setVisibility(View.INVISIBLE);
        cardNext.setVisibility(View.INVISIBLE);
        cardThird.setVisibility(View.INVISIBLE);
        btnPass.setVisibility(View.INVISIBLE);
        btnLike.setVisibility(View.INVISIBLE);
        btnWatch.setText("Load 12 more");
        btnWatch.requestFocus();
    }

    private void buildSegments(int count) {
        progressSegments.removeAllViews();
        progressSegments.setWeightSum(Math.max(1, count));
        int gap = Math.round(3f * getResources().getDisplayMetrics().density);
        for (int i = 0; i < count; i++) {
            View seg = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(0, 0, i == count - 1 ? 0 : gap, 0);
            seg.setLayoutParams(lp);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(4f * getResources().getDisplayMetrics().density);
            bg.setColor(0x40FFFFFF);
            seg.setBackground(bg);
            progressSegments.addView(seg);
        }
    }

    private void updateSegments(int current, int total) {
        int count = progressSegments.getChildCount();
        for (int i = 0; i < count; i++) {
            View seg = progressSegments.getChildAt(i);
            GradientDrawable bg = (GradientDrawable) seg.getBackground();
            bg.setColor(i <= current && current < total ? 0xFFFFFFFF : (i < current ? 0xFFFFFFFF : 0x40FFFFFF));
        }
    }

    private void applyBackdrop(int tint) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{tint, 0xFF1D181A, 0xFF100E10});
        backdrop.setBackground(gd);
    }
}
