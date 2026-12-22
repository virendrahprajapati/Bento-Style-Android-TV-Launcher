package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * Full-screen "FOR YOU" movie/show recommendations screen.
 * Displays Hindi, Gujarati, and Hindi-dubbed titles ranked by TasteStore,
 * with live OTT badges, IMDb ratings, synopsis, and one-click OTT deep-link launch.
 */
public final class ForYouActivity extends Activity {
    private ScrollView scrollView;
    private View backdrop;
    private TextView providerBadge, titleView, metaView, overviewView, emptyView;
    private ProgressBar progress;
    private View row1Header, row2Header, row3Header, row4Header;
    private TextView row1Count, row2Title, row2Count, row3Title, row3Count, row4Title, row4Count;
    private RecyclerView row1List, row2List, row3List, row4List;
    private TasteStore taste;
    private int currentTint = 0xFF282032;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_for_you);
        taste = new TasteStore(this);

        scrollView = findViewById(R.id.fyScroll);
        backdrop = findViewById(R.id.fyBackdrop);
        providerBadge = findViewById(R.id.fyProvider);
        titleView = findViewById(R.id.fyTitle);
        metaView = findViewById(R.id.fyMeta);
        overviewView = findViewById(R.id.fyOverview);
        emptyView = findViewById(R.id.fyEmpty);
        progress = findViewById(R.id.fyProgress);

        row1Header = findViewById(R.id.fyRow1Header);
        row1Count = findViewById(R.id.fyRow1Count);
        row1List = findViewById(R.id.fyRow1List);
        row2Header = findViewById(R.id.fyRow2Header);
        row2Title = findViewById(R.id.fyRow2Title);
        row2Count = findViewById(R.id.fyRow2Count);
        row2List = findViewById(R.id.fyRow2List);
        row3Header = findViewById(R.id.fyRow3Header);
        row3Title = findViewById(R.id.fyRow3Title);
        row3Count = findViewById(R.id.fyRow3Count);
        row3List = findViewById(R.id.fyRow3List);
        row4Header = findViewById(R.id.fyRow4Header);
        row4Title = findViewById(R.id.fyRow4Title);
        row4Count = findViewById(R.id.fyRow4Count);
        row4List = findViewById(R.id.fyRow4List);

        applyBackdrop(currentTint);
        providerBadge.setVisibility(View.INVISIBLE);

        MediaRepository.fetchForYou(taste, data -> {
            if (isFinishing() || isDestroyed()) return;
            progress.setVisibility(View.GONE);
            if (data == null || data.topPicks.isEmpty()) {
                titleView.setText("No recommendations yet");
                emptyView.setVisibility(View.VISIBLE);
                return;
            }
            bindRow(row1Header, row1List, null, row1Count, null, data.topPicks, true);
            bindRow(row2Header, row2List, row2Title, row2Count, data.secondRowTitle, data.secondRow, false);
            bindRow(row3Header, row3List, row3Title, row3Count, data.thirdRowTitle, data.thirdRow, false);
            bindRow(row4Header, row4List, row4Title, row4Count, data.fourthRowTitle, data.fourthRow, false);

            showHero(data.topPicks.get(0));
            row1List.post(() -> {
                RecyclerView.ViewHolder vh = row1List.findViewHolderForAdapterPosition(0);
                if (vh != null) vh.itemView.requestFocus();
            });
        });
    }

    private void bindRow(View header, RecyclerView list, TextView titleTv, TextView countTv,
                         String title, List<MediaItem> items, boolean scrollTopOnFocus) {
        if (items == null || items.isEmpty()) {
            header.setVisibility(View.GONE);
            list.setVisibility(View.GONE);
            return;
        }
        header.setVisibility(View.VISIBLE);
        list.setVisibility(View.VISIBLE);
        if (titleTv != null && title != null) titleTv.setText(title);
        countTv.setText(String.valueOf(items.size()));
        list.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        list.setAdapter(new PosterAdapter(items, scrollTopOnFocus));
    }

    private void showHero(MediaItem item) {
        if (item == null) return;
        providerBadge.setVisibility(View.VISIBLE);
        providerBadge.setText(item.providerName);
        GradientDrawable badge = new GradientDrawable();
        badge.setColor(item.providerColor);
        badge.setCornerRadius(14f * getResources().getDisplayMetrics().density);
        providerBadge.setBackground(badge);

        titleView.setText(item.title);
        metaView.setText(item.metaLine());
        overviewView.setText(item.overview.isEmpty() ? "Popular Hindi & regional pick available on " + item.providerName + "." : item.overview);

        MediaCache.get(this).fetchColor(item.posterUrl, color -> {
            if (isFinishing() || isDestroyed()) return;
            currentTint = color;
            applyBackdrop(color);
        });
    }

    private void applyBackdrop(int tint) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{tint, 0xFF1A1622, 0xFF0E0D14});
        backdrop.setBackground(gd);
    }

    private final class PosterAdapter extends RecyclerView.Adapter<PosterAdapter.VH> {
        private final List<MediaItem> items;
        private final boolean scrollTopOnFocus;

        PosterAdapter(List<MediaItem> items, boolean scrollTopOnFocus) {
            this.items = items;
            this.scrollTopOnFocus = scrollTopOnFocus;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_poster_card, parent, false);
            v.setClipToOutline(true);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            MediaItem item = items.get(position);
            h.rating.setText(item.shortRating());
            h.rating.setVisibility(item.imdbScore > 0 ? View.VISIBLE : View.GONE);
            MediaCache.get(ForYouActivity.this).load(h.img, item.posterUrl);
            h.itemView.setContentDescription(item.title + ", " + item.providerName);
            h.itemView.setOnFocusChangeListener((v, focused) -> {
                v.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f)
                        .setDuration(140).start();
                if (focused) {
                    showHero(item);
                    if (scrollTopOnFocus && scrollView != null) {
                        scrollView.smoothScrollTo(0, 0);
                    }
                }
            });
            h.itemView.setOnClickListener(v -> OttLauncher.open(ForYouActivity.this, item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class VH extends RecyclerView.ViewHolder {
            final ImageView img;
            final TextView rating;

            VH(View itemView) {
                super(itemView);
                img = itemView.findViewById(R.id.posterImage);
                rating = itemView.findViewById(R.id.posterRating);
            }
        }
    }
}
