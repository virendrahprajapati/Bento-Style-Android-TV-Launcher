package com.virendra.bentotv;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

/**
 * Top-of-screen animated AI Talk / Gemini answer overlay.
 * Always draws ABOVE the launcher so answers and waiting animations are never hidden behind Home.
 */
final class AiTalkDialog extends Dialog {
    interface Actions {
        void onAskAgain();
        void onSearchYouTube(String query);
    }

    private final Actions actions;
    private AiOrbView orbView;
    private AiWaveView waveView;
    private TextView statusLabel;
    private TextView queryLabel;
    private TextView answerLabel;
    private LinearLayout buttonsRow;
    private TextView btnAskAgain;
    private TextView btnYouTube;
    private String currentQuery = "";

    AiTalkDialog(@NonNull Context context, Actions actions) {
        super(context, android.R.style.Theme_Translucent_NoTitleBar);
        this.actions = actions;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.65f;
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = dp(24);
            lp.width = dp(680);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        setCancelable(true);
        setCanceledOnTouchOutside(true);
        setContentView(buildContent());
    }

    private View buildContent() {
        Context ctx = getContext();
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bento_card_light_bg);
        card.setElevation(dp(18));
        card.setPadding(dp(24), dp(18), dp(24), dp(18));

        // Header row: animated AI orb + wave + status
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        orbView = new AiOrbView(ctx, null);
        orbView.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
        orbView.setFocusedState(true);
        header.addView(orbView);

        LinearLayout headerText = new LinearLayout(ctx);
        headerText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        htlp.setMarginStart(dp(14));
        headerText.setLayoutParams(htlp);

        statusLabel = new TextView(ctx);
        statusLabel.setText("AI Talk · Waiting for answer...");
        statusLabel.setTextColor(0xFF80D8FF);
        statusLabel.setTextSize(13f);
        headerText.addView(statusLabel);

        queryLabel = new TextView(ctx);
        queryLabel.setTextColor(Color.WHITE);
        queryLabel.setTextSize(18f);
        queryLabel.setMaxLines(2);
        queryLabel.setPadding(0, dp(2), 0, 0);
        headerText.addView(queryLabel);
        header.addView(headerText);

        waveView = new AiWaveView(ctx, null);
        waveView.setLayoutParams(new LinearLayout.LayoutParams(dp(116), dp(26)));
        waveView.setFocusedState(true);
        header.addView(waveView);

        card.addView(header);

        // Answer body
        answerLabel = new TextView(ctx);
        answerLabel.setTextColor(0xEBFFFFFF);
        answerLabel.setTextSize(15f);
        answerLabel.setLineSpacing(dp(3), 1f);
        answerLabel.setMaxLines(6);
        answerLabel.setPadding(0, dp(14), 0, dp(14));
        answerLabel.setVisibility(View.GONE);
        card.addView(answerLabel);

        // Action pills
        buttonsRow = new LinearLayout(ctx);
        buttonsRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonsRow.setGravity(Gravity.END);
        buttonsRow.setVisibility(View.GONE);

        btnYouTube = makePill("Search YouTube", v -> {
            dismiss();
            if (actions != null) actions.onSearchYouTube(currentQuery);
        });
        LinearLayout.LayoutParams ytLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        ytLp.setMarginEnd(dp(10));
        btnYouTube.setLayoutParams(ytLp);
        buttonsRow.addView(btnYouTube);

        btnAskAgain = makePill("Ask again", v -> {
            dismiss();
            if (actions != null) actions.onAskAgain();
        });
        btnAskAgain.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
        buttonsRow.addView(btnAskAgain);

        TextView btnClose = makePill("Close", v -> dismiss());
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        clLp.setMarginStart(dp(10));
        btnClose.setLayoutParams(clLp);
        buttonsRow.addView(btnClose);

        card.addView(buttonsRow);
        return card;
    }

    private TextView makePill(String text, View.OnClickListener click) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[0]},
                new int[]{0xFF101820, Color.WHITE}));
        tv.setGravity(Gravity.CENTER);
        tv.setBackgroundResource(R.drawable.bento_mini_pill_bg);
        tv.setPadding(dp(16), 0, dp(16), 0);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setOnClickListener(click);
        return tv;
    }

    void showWaiting(String status, String query) {
        currentQuery = query != null ? query : "";
        if (!isShowing()) show();
        if (statusLabel != null) {
            statusLabel.setText(status);
            statusLabel.setTextColor(0xFF80D8FF);
        }
        if (queryLabel != null) queryLabel.setText(currentQuery.isEmpty() ? "Speak your question or command..." : currentQuery);
        if (answerLabel != null) answerLabel.setVisibility(View.GONE);
        if (buttonsRow != null) buttonsRow.setVisibility(View.GONE);
        if (orbView != null) {
            orbView.setActive(true);
            orbView.setFocusedState(true);
        }
        if (waveView != null) {
            waveView.setActive(true);
            waveView.setFocusedState(true);
        }
    }

    void showAnswer(String query, String answer, boolean isActionConfirmation) {
        currentQuery = query != null ? query : "";
        if (!isShowing()) show();
        if (statusLabel != null) {
            statusLabel.setText(isActionConfirmation ? "AI Talk · Done" : "AI Talk · Answer");
            statusLabel.setTextColor(isActionConfirmation ? 0xFF69F0AE : 0xFFFFD54F);
        }
        if (queryLabel != null) queryLabel.setText(currentQuery);
        if (answerLabel != null) {
            answerLabel.setText(answer);
            answerLabel.setVisibility(answer != null && !answer.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (orbView != null) orbView.setFocusedState(false);
        if (waveView != null) waveView.setFocusedState(false);
        if (buttonsRow != null) {
            buttonsRow.setVisibility(isActionConfirmation ? View.GONE : View.VISIBLE);
            if (!isActionConfirmation && btnAskAgain != null) {
                btnAskAgain.post(btnAskAgain::requestFocus);
            }
        }
        if (isActionConfirmation && answerLabel != null) {
            answerLabel.postDelayed(() -> {
                if (isShowing()) dismiss();
            }, 2000);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (orbView != null) orbView.setActive(false);
        if (waveView != null) waveView.setActive(false);
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            dismiss();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return Math.round(v * getContext().getResources().getDisplayMetrics().density);
    }
}
