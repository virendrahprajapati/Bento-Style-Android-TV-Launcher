package com.virendra.bentotv;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * Full-screen "FOR YOU" movie/show recommendations screen.
 * Displays Top picks, daily Today's Trending, genre rows, World's Top Rated (IMDb),
 * and a bottom Watched row (long-press OK on any poster to mark Watched / Unwatched).
 */
public final class ForYouActivity extends Activity {
    private ScrollView scrollView;
    private View backdrop;
    private TextView providerBadge, titleView, metaView, overviewView, emptyView;
    private ProgressBar progress;
    private View row1Header, rowTrendingHeader, row2Header, row3Header, row4Header, rowWatchedHeader;
    private TextView row1Count, rowTrendingTitle, rowTrendingCount, row2Title, row2Count,
            row3Title, row3Count, row4Title, row4Count, rowWatchedTitle, rowWatchedCount;
    private RecyclerView row1List, rowTrendingList, row2List, row3List, row4List, rowWatchedList;
    private TasteStore taste;
    private MediaRepository.ForYouData baseData;
    private PopupWindow openMenu;
    private boolean suppressFocusScroll;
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
        rowTrendingHeader = findViewById(R.id.fyRowTrendingHeader);
        rowTrendingTitle = findViewById(R.id.fyRowTrendingTitle);
        rowTrendingCount = findViewById(R.id.fyRowTrendingCount);
        rowTrendingList = findViewById(R.id.fyRowTrendingList);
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
        rowWatchedHeader = findViewById(R.id.fyRowWatchedHeader);
        rowWatchedTitle = findViewById(R.id.fyRowWatchedTitle);
        rowWatchedCount = findViewById(R.id.fyRowWatchedCount);
        rowWatchedList = findViewById(R.id.fyRowWatchedList);

        applyBackdrop(currentTint);
        providerBadge.setVisibility(View.INVISIBLE);

        MediaRepository.fetchForYou(taste, data -> {
            if (isFinishing() || isDestroyed()) return;
            progress.setVisibility(View.GONE);
            if (data == null || (data.topPicks.isEmpty() && data.trendingRow.isEmpty()
                    && data.watchedRow.isEmpty())) {
                titleView.setText("No recommendations yet");
                emptyView.setVisibility(View.VISIBLE);
                return;
            }
            baseData = data;
            renderRows(null, 0, -1, 0, 0);
        });
    }

    @Override
    protected void onDestroy() {
        if (openMenu != null) {
            openMenu.dismiss();
            openMenu = null;
        }
        super.onDestroy();
    }

    /** Binds all rows filtered against TasteStore watched list, preserving focus position when toggled. */
    private void renderRows(RecyclerView preferredRow, int preferredPos,
                            int savedScrollY, int savedFirstVis, int savedOffset) {
        if (baseData == null) return;
        final boolean restoring = preferredRow != null;
        if (restoring) {
            suppressFocusScroll = true;
            if (scrollView != null) scrollView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }

        List<MediaItem> topPicks = taste.filterOutWatched(baseData.topPicks);
        List<MediaItem> trending = taste.filterOutWatched(baseData.trendingRow);
        List<MediaItem> row2 = taste.filterOutWatched(baseData.secondRow);
        List<MediaItem> row3 = taste.filterOutWatched(baseData.thirdRow);
        List<MediaItem> row4 = taste.filterOutWatched(baseData.fourthRow);
        List<MediaItem> watched = taste.getWatchedItems();

        boolean topIsRow1 = !topPicks.isEmpty();
        boolean topIsTrending = !topIsRow1 && !trending.isEmpty();
        boolean hasWatched = !watched.isEmpty();
        boolean lastIsRow4 = !hasWatched && !row4.isEmpty();
        boolean lastIsRow3 = !hasWatched && !lastIsRow4 && !row3.isEmpty();
        boolean lastIsRow2 = !hasWatched && !lastIsRow4 && !lastIsRow3 && !row2.isEmpty();

        bindRow(row1Header, row1List, null, row1Count, null, topPicks, topIsRow1, false, false);
        bindRow(rowTrendingHeader, rowTrendingList, rowTrendingTitle, rowTrendingCount,
                "Today's Trending", trending, topIsTrending, false, false);
        bindRow(row2Header, row2List, row2Title, row2Count,
                baseData.secondRowTitle, row2, false, lastIsRow2, false);
        bindRow(row3Header, row3List, row3Title, row3Count,
                baseData.thirdRowTitle, row3, false, lastIsRow3, false);
        bindRow(row4Header, row4List, row4Title, row4Count,
                baseData.fourthRowTitle, row4, false, lastIsRow4, false);
        bindRow(rowWatchedHeader, rowWatchedList, rowWatchedTitle, rowWatchedCount,
                "Watched", watched, false, hasWatched, true);

        RecyclerView targetRow = resolveTargetRow(preferredRow);
        if (targetRow == null) {
            if (restoring && scrollView != null) {
                scrollView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                suppressFocusScroll = false;
            }
            return;
        }

        int count = targetRow.getAdapter() != null ? targetRow.getAdapter().getItemCount() : 0;
        if (count == 0) {
            if (restoring && scrollView != null) {
                scrollView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                suppressFocusScroll = false;
            }
            return;
        }
        int targetPos = Math.max(0, Math.min(preferredPos, count - 1));

        // Initial load sets hero immediately before focus settles.
        if (!restoring) {
            PosterAdapter pa = (PosterAdapter) targetRow.getAdapter();
            if (pa != null && targetPos < pa.items.size()) showHero(pa.items.get(targetPos));
        } else if (targetRow == preferredRow && targetRow.getLayoutManager() instanceof LinearLayoutManager) {
            LinearLayoutManager lm = (LinearLayoutManager) targetRow.getLayoutManager();
            int safeFirst = Math.max(0, Math.min(savedFirstVis, count - 1));
            lm.scrollToPositionWithOffset(safeFirst, savedOffset);
        } else {
            targetRow.scrollToPosition(targetPos);
        }

        targetRow.post(() -> {
            if (restoring && scrollView != null) {
                scrollView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                if (savedScrollY >= 0) scrollView.scrollTo(0, savedScrollY);
            }
            focusRowPosition(targetRow, targetPos, 0);
            targetRow.post(() -> {
                if (restoring && savedScrollY >= 0 && scrollView != null) {
                    scrollView.scrollTo(0, savedScrollY);
                }
                suppressFocusScroll = false;
            });
        });
    }

    private RecyclerView resolveTargetRow(RecyclerView preferred) {
        if (hasItems(preferred)) return preferred;
        RecyclerView[] order = {row1List, rowTrendingList, row2List, row3List, row4List, rowWatchedList};
        if (preferred != null) {
            int idx = -1;
            for (int i = 0; i < order.length; i++) {
                if (order[i] == preferred) {
                    idx = i;
                    break;
                }
            }
            for (int i = idx - 1; i >= 0; i--) {
                if (hasItems(order[i])) return order[i];
            }
            for (int i = idx + 1; i < order.length; i++) {
                if (hasItems(order[i])) return order[i];
            }
        }
        for (RecyclerView rv : order) {
            if (hasItems(rv)) return rv;
        }
        return null;
    }

    private static boolean hasItems(RecyclerView rv) {
        return rv != null && rv.getVisibility() == View.VISIBLE
                && rv.getAdapter() != null && rv.getAdapter().getItemCount() > 0;
    }

    private void focusRowPosition(RecyclerView rv, int pos, int attempt) {
        RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(pos);
        if (vh != null) {
            vh.itemView.requestFocus();
            return;
        }
        if (attempt < 5) {
            rv.scrollToPosition(pos);
            rv.postOnAnimation(() -> focusRowPosition(rv, pos, attempt + 1));
        }
    }

    private void bindRow(View header, RecyclerView list, TextView titleTv, TextView countTv,
                         String title, List<MediaItem> items,
                         boolean isTopRow, boolean isBottomRow, boolean isWatchedRow) {
        if (items == null || items.isEmpty()) {
            header.setVisibility(View.GONE);
            list.setVisibility(View.GONE);
            list.setAdapter(null);
            return;
        }
        header.setVisibility(View.VISIBLE);
        list.setVisibility(View.VISIBLE);
        if (titleTv != null && title != null) titleTv.setText(title);
        countTv.setText(String.valueOf(items.size()));
        if (list.getLayoutManager() == null) {
            list.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        }
        list.setAdapter(new PosterAdapter(list, items, isTopRow, isBottomRow, isWatchedRow));
    }

    private void showPosterMenu(RecyclerView rowList, int pos, View anchor, MediaItem item, boolean inWatchedRow) {
        if (openMenu != null) {
            openMenu.dismiss();
            openMenu = null;
        }
        float d = getResources().getDisplayMetrics().density;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.glass_panel);
        int pad = Math.round(8 * d);
        panel.setPadding(pad, pad, pad, pad);
        panel.setElevation(Math.round(14 * d));

        PopupWindow popup = new PopupWindow(panel,
                Math.round(230 * d), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setOnDismissListener(() -> {
            if (openMenu == popup) openMenu = null;
        });

        final long openedAtMs = android.os.SystemClock.elapsedRealtime();
        final boolean[] sawFreshDown = {false};
        View.OnKeyListener ignoreLongPressTail = (v, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER
                    && keyCode != KeyEvent.KEYCODE_NUMPAD_ENTER) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() > 0
                        || android.os.SystemClock.elapsedRealtime() - openedAtMs < 350) {
                    return true;
                }
                sawFreshDown[0] = true;
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                if (!sawFreshDown[0]) return true;
                sawFreshDown[0] = false;
                return false;
            }
            return false;
        };

        TextView toggleBtn = makeMenuRow(inWatchedRow ? "↺  Move back (Unwatch)" : "✓  Mark as Watched", d, v -> {
            if (android.os.SystemClock.elapsedRealtime() - openedAtMs < 350) return;
            popup.dismiss();
            int savedScrollY = scrollView != null ? scrollView.getScrollY() : 0;
            int firstVis = 0;
            int offset = 0;
            if (rowList.getLayoutManager() instanceof LinearLayoutManager) {
                LinearLayoutManager lm = (LinearLayoutManager) rowList.getLayoutManager();
                firstVis = Math.max(0, lm.findFirstVisibleItemPosition());
                View firstView = lm.findViewByPosition(firstVis);
                if (firstView != null) offset = lm.getDecoratedLeft(firstView) - rowList.getPaddingLeft();
            }
            if (inWatchedRow) {
                taste.unmarkWatched(item.id);
                Toast.makeText(this, "Removed \"" + item.title + "\" from Watched", Toast.LENGTH_SHORT).show();
            } else {
                taste.markWatched(item);
                Toast.makeText(this, "Moved \"" + item.title + "\" to Watched", Toast.LENGTH_SHORT).show();
            }
            renderRows(rowList, pos, savedScrollY, firstVis, offset);
        });
        TextView watchBtn = makeMenuRow("▶  Watch now", d, v -> {
            if (android.os.SystemClock.elapsedRealtime() - openedAtMs < 350) return;
            popup.dismiss();
            OttLauncher.open(this, item);
        });
        toggleBtn.setOnKeyListener(ignoreLongPressTail);
        watchBtn.setOnKeyListener(ignoreLongPressTail);
        panel.addView(toggleBtn);
        panel.addView(watchBtn);

        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int ph = panel.getMeasuredHeight();
        int rootH = getWindow().getDecorView().getHeight();
        int yOff = (loc[1] + anchor.getHeight() + ph + Math.round(12 * d) > rootH)
                ? -(anchor.getHeight() + ph + Math.round(8 * d))
                : Math.round(8 * d);
        popup.showAsDropDown(anchor, 0, yOff, Gravity.START);
        openMenu = popup;
        toggleBtn.post(toggleBtn::requestFocus);
    }

    private TextView makeMenuRow(String text, float d, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14f);
        tv.setTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[0]},
                new int[]{0xFF101820, Color.WHITE}));
        tv.setBackgroundResource(R.drawable.bento_mini_pill_bg);
        tv.setPadding(Math.round(16 * d), Math.round(10 * d), Math.round(16 * d), Math.round(10 * d));
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(4 * d);
        tv.setLayoutParams(lp);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setOnClickListener(click);
        return tv;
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
        overviewView.setText(item.overview.isEmpty()
                ? "Popular Hindi & regional pick available on " + item.providerName + "."
                : item.overview);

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
        private final RecyclerView host;
        private final List<MediaItem> items;
        private final boolean isTopRow;
        private final boolean isBottomRow;
        private final boolean isWatchedRow;

        PosterAdapter(RecyclerView host, List<MediaItem> items,
                      boolean isTopRow, boolean isBottomRow, boolean isWatchedRow) {
            this.host = host;
            this.items = items;
            this.isTopRow = isTopRow;
            this.isBottomRow = isBottomRow;
            this.isWatchedRow = isWatchedRow;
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
            h.itemView.setAlpha(isWatchedRow ? 0.78f : 1f);
            MediaCache.get(ForYouActivity.this).load(h.img, item.posterUrl);
            h.itemView.setContentDescription(item.title + ", " + item.providerName);
            h.itemView.setOnFocusChangeListener((v, focused) -> {
                v.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f)
                        .setDuration(140).start();
                v.setAlpha(focused ? 1f : (isWatchedRow ? 0.78f : 1f));
                if (focused) {
                    showHero(item);
                    if (isTopRow && !suppressFocusScroll && scrollView != null) {
                        scrollView.smoothScrollTo(0, 0);
                    }
                }
            });
            // Keep D-pad focus locked inside the row at its left/right edges (no jump to upper row).
            h.itemView.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                int pos = h.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && pos == 0) return true;
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && pos == items.size() - 1) return true;
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP && isTopRow) return true;
                return keyCode == KeyEvent.KEYCODE_DPAD_DOWN && isBottomRow;
            });
            h.itemView.setOnClickListener(v -> OttLauncher.open(ForYouActivity.this, item));
            h.itemView.setOnLongClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                showPosterMenu(host, pos == RecyclerView.NO_POSITION ? 0 : pos, v, item, isWatchedRow);
                return true;
            });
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
