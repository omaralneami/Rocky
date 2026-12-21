package com.rocky.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlayerActivity extends Activity {
    public static final String EXTRA_URL = "video_url";
    public static final String EXTRA_COOKIE = "video_cookie";
    public static final String EXTRA_USER_AGENT = "video_user_agent";
    private ExoPlayer player;
    private PlayerView playerView;
    private DefaultTrackSelector trackSelector;

    private static class Choice {
        final Tracks.Group group; final int index;
        Choice(Tracks.Group g, int i) { group=g; index=i; }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();
        String url=getIntent().getStringExtra(EXTRA_URL);
        if (url==null || url.trim().isEmpty()) { finish(); return; }

        FrameLayout root=new FrameLayout(this);
        playerView=new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        root.addView(playerView,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout menu=new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        Button quality=new Button(this); quality.setText("الجودة");
        Button subtitles=new Button(this); subtitles.setText("الترجمة");
        menu.addView(quality); menu.addView(subtitles);
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);
        mp.setMargins(0,16,16,0); root.addView(menu,mp);
        quality.setOnClickListener(v->showTracks(C.TRACK_TYPE_VIDEO));
        subtitles.setOnClickListener(v->showTracks(C.TRACK_TYPE_TEXT));
        setContentView(root);

        String ua=getIntent().getStringExtra(EXTRA_USER_AGENT);
        if (ua==null || ua.isEmpty()) ua="Rocky Android TV";
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
            .setUserAgent(ua).setAllowCrossProtocolRedirects(true);
        String cookie=getIntent().getStringExtra(EXTRA_COOKIE);
        if (cookie!=null && !cookie.isEmpty())
            http.setDefaultRequestProperties(java.util.Collections.singletonMap("Cookie",cookie));

        trackSelector=new DefaultTrackSelector(this);
        player=new ExoPlayer.Builder(this).setTrackSelector(trackSelector)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(this).setDataSourceFactory(http)).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                Toast.makeText(PlayerActivity.this,"تعذر تشغيل الفيديو أو الترميز غير مدعوم",Toast.LENGTH_LONG).show();
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare(); player.play(); playerView.requestFocus();
    }

    private void showTracks(int type) {
        if (player==null) return;
        List<Choice> choices=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        labels.add(type==C.TRACK_TYPE_VIDEO ? "تلقائي (Auto)" : "إيقاف الترجمة");
        for (Tracks.Group group:player.getCurrentTracks().getGroups()) {
            if (group.getType()!=type) continue;
            for (int i=0;i<group.length;i++) {
                if (!group.isTrackSupported(i)) continue;
                Format f=group.getTrackFormat(i);
                String label;
                if (type==C.TRACK_TYPE_VIDEO) {
                    label=f.height>0 ? f.height+"p"+(f.width>0?" ("+f.width+"x"+f.height+")":"") : "دقة فيديو";
                    if (f.bitrate>0) label+=String.format(Locale.US," - %.1f Mbps",f.bitrate/1000000f);
                } else {
                    label=f.label;
                    if (label==null || label.trim().isEmpty()) label=f.language;
                    if (label==null || label.trim().isEmpty()) label="ترجمة "+(choices.size()+1);
                    else if (f.language!=null && !label.equals(f.language)) label+=" ("+f.language+")";
                }
                choices.add(new Choice(group,i)); labels.add(label);
            }
        }
        if (choices.isEmpty()) {
            String msg=type==C.TRACK_TYPE_VIDEO
                ? "المصدر لا يوفر جودات منفصلة؛ الجودة يحددها الموقع."
                : "لا توجد ترجمة مدمجة في هذا البث. الترجمة الخارجية تحتاج أن يوفر الموقع رابطها.";
            new AlertDialog.Builder(this).setTitle(type==C.TRACK_TYPE_VIDEO?"جودة الفيديو":"الترجمة")
                .setMessage(msg).setPositiveButton("حسناً",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(type==C.TRACK_TYPE_VIDEO?"اختيار الجودة":"اختيار الترجمة")
            .setItems(labels.toArray(new String[0]),(dialog,which)->{
                TrackSelectionParameters.Builder b=trackSelector.buildUponParameters().clearOverridesOfType(type);
                if (type==C.TRACK_TYPE_VIDEO) {
                    b.setTrackTypeDisabled(type,false);
                    if (which>0) {
                        Choice c=choices.get(which-1);
                        b.addOverride(new TrackSelectionOverride(c.group.getMediaTrackGroup(),c.index));
                    }
                } else if (which==0) {
                    b.setTrackTypeDisabled(type,true);
                } else {
                    Choice c=choices.get(which-1);
                    b.setTrackTypeDisabled(type,false)
                        .addOverride(new TrackSelectionOverride(c.group.getMediaTrackGroup(),c.index));
                }
                trackSelector.setParameters(b.build());
            }).show();
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            |View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            |View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            |View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if(focus) hideSystemUI(); }
    @Override public void onBackPressed() { releasePlayer(); super.onBackPressed(); }
    @Override protected void onStop() { super.onStop(); releasePlayer(); }
    private void releasePlayer() { if(player!=null) { playerView.setPlayer(null); player.release(); player=null; } }
}
