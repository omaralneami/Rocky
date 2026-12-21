package com.rocky.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Locale;

public class PlayerActivity extends Activity {
    public static final String EXTRA_URL = "video_url";
    public static final String EXTRA_COOKIE = "video_cookie";
    public static final String EXTRA_USER_AGENT = "video_user_agent";
    public static final String EXTRA_QUALITIES = "video_qualities";
    public static final String EXTRA_SUBTITLES = "video_subtitles";

    private ExoPlayer player;
    private PlayerView playerView;
    private DefaultTrackSelector trackSelector;
    private String cookie = "";
    private String userAgent = "Rocky Android TV";
    private String currentUrl = "";
    private JSONArray qualities = new JSONArray();
    private JSONArray subtitles = new JSONArray();
    private int selectedSubtitle = -1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();
        currentUrl = getIntent().getStringExtra(EXTRA_URL);
        cookie = getIntent().getStringExtra(EXTRA_COOKIE);
        userAgent = getIntent().getStringExtra(EXTRA_USER_AGENT);
        if (cookie == null) cookie = "";
        if (userAgent == null || userAgent.isEmpty()) userAgent = "Rocky Android TV";
        try { qualities = new JSONArray(getIntent().getStringExtra(EXTRA_QUALITIES)); } catch (Exception ignored) {}
        try { subtitles = new JSONArray(getIntent().getStringExtra(EXTRA_SUBTITLES)); } catch (Exception ignored) {}
        if (currentUrl == null || currentUrl.trim().isEmpty()) { finish(); return; }

        FrameLayout root = new FrameLayout(this);
        playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        playerView.setControllerShowTimeoutMs(3000);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        root.addView(playerView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        Button quality = new Button(this); quality.setText("الجودة");
        Button subtitle = new Button(this); subtitle.setText("الترجمة");
        menu.addView(quality); menu.addView(subtitle);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        mp.setMargins(0, 12, 12, 0); root.addView(menu, mp);
        menu.setVisibility(View.GONE);
        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility ->
            menu.setVisibility(visibility == View.VISIBLE ? View.VISIBLE : View.GONE));
        quality.setOnClickListener(v -> { playerView.showController(); showQualityDialog(); });
        subtitle.setOnClickListener(v -> { playerView.showController(); showSubtitleDialog(); });
        setContentView(root);

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent).setAllowCrossProtocolRedirects(true);
        if (!cookie.isEmpty()) http.setDefaultRequestProperties(Collections.singletonMap("Cookie", cookie));
        trackSelector = new DefaultTrackSelector(this);
        player = new ExoPlayer.Builder(this).setTrackSelector(trackSelector)
            .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                Toast.makeText(PlayerActivity.this, "تعذر تشغيل الفيديو؛ تحقق من الاتصال أو صلاحية الرابط", Toast.LENGTH_LONG).show();
            }
        });
        player.setMediaItem(buildMediaItem(currentUrl));
        player.prepare(); player.play(); playerView.requestFocus();
    }

    private MediaItem buildMediaItem(String url) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(url);
        if (selectedSubtitle >= 0 && selectedSubtitle < subtitles.length()) {
            JSONObject sub = subtitles.optJSONObject(selectedSubtitle);
            if (sub != null) {
                String subUrl = sub.optString("url", "");
                if (!subUrl.isEmpty()) {
                    String lang = sub.optString("language", "und");
                    String label = sub.optString("label", lang);
                    MediaItem.SubtitleConfiguration config = new MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                        .setMimeType(MimeTypes.TEXT_VTT).setLanguage(lang).setLabel(label)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build();
                    builder.setSubtitleConfigurations(Collections.singletonList(config));
                }
            }
        }
        return builder.build();
    }

    private void switchSource(String url) {
        if (player == null || url == null || url.isEmpty()) return;
        long position = player.getCurrentPosition();
        boolean wasPlaying = player.isPlaying();
        currentUrl = url;
        player.setMediaItem(buildMediaItem(url), position);
        player.prepare();
        if (wasPlaying) player.play();
    }

    private void showQualityDialog() {
        List<String> labels = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        Uri base = Uri.parse(currentUrl);
        String origin = base.getScheme() + "://" + base.getAuthority();
        for (int i = 0; i < qualities.length(); i++) {
            JSONObject q = qualities.optJSONObject(i);
            if (q == null) continue;
            String guid = q.optString("guid", "");
            String res = q.optString("res", q.optString("name", "جودة"));
            if (guid.isEmpty()) continue;
            labels.add(res);
            urls.add(origin + "/v/" + Uri.encode(guid) + ".mp4");
        }
        if (labels.isEmpty()) {
            showEmbeddedTracks(C.TRACK_TYPE_VIDEO, "المصدر لا يوفّر قائمة جودات منفصلة.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("اختيار الجودة")
            .setItems(labels.toArray(new String[0]), (d, which) -> switchSource(urls.get(which)))
            .setNegativeButton("إلغاء", null).show();
    }

    private void showSubtitleDialog() {
        List<String> labels = new ArrayList<>();
        List<Integer> indexes = new ArrayList<>();
        labels.add("إيقاف الترجمة"); indexes.add(-1);
        for (int i = 0; i < subtitles.length(); i++) {
            JSONObject s = subtitles.optJSONObject(i);
            if (s == null || s.optString("url", "").isEmpty()) continue;
            String label = s.optString("label", s.optString("language", "ترجمة"));
            labels.add(label); indexes.add(i);
        }
        if (labels.size() == 1) {
            showEmbeddedTracks(C.TRACK_TYPE_TEXT, "لا توجد ترجمة خارجية؛ سيتم فحص الترجمات المدمجة إن وجدت.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("اختيار الترجمة")
            .setItems(labels.toArray(new String[0]), (d, which) -> {
                selectedSubtitle = indexes.get(which);
                switchSource(currentUrl);
            }).setNegativeButton("إلغاء", null).show();
    }

    private void showEmbeddedTracks(int type, String emptyMessage) {
        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> trackIndexes = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add(type == C.TRACK_TYPE_TEXT ? "إيقاف الترجمة" : "تلقائي");
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                groups.add(group); trackIndexes.add(i);
                androidx.media3.common.Format f = group.getTrackFormat(i);
                String label = f.label != null ? f.label : f.language;
                labels.add(label == null ? "مسار " + labels.size() : label);
            }
        }
        if (labels.size() == 1) {
            new AlertDialog.Builder(this).setMessage(emptyMessage).setPositiveButton("حسناً", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("المسارات المدمجة").setItems(labels.toArray(new String[0]), (d, which) -> {
            TrackSelectionParameters.Builder b = trackSelector.buildUponParameters().clearOverridesOfType(type);
            if (which == 0) b.setTrackTypeDisabled(type, true);
            else {
                int index = which - 1;
                b.setTrackTypeDisabled(type, false).addOverride(new TrackSelectionOverride(groups.get(index).getMediaTrackGroup(), trackIndexes.get(index)));
            }
            trackSelector.setParameters(b.build());
        }).show();
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) hideSystemUI(); }
    @Override public void onBackPressed() { releasePlayer(); super.onBackPressed(); }
    @Override protected void onStop() { super.onStop(); releasePlayer(); }
    private void releasePlayer() { if (player != null) { playerView.setPlayer(null); player.release(); player = null; } }
}