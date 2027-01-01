package app.frequencymobile.radio;

import static app.frequencymobile.radio.RadioGraphic.Icon.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

@OptIn(markerClass = UnstableApi.class)
public final class MainActivity extends Activity {
    private static final int PICTURES_REQUEST = 41;
    private static final String PICTURES_FOR = "pictures_for";
    private static final String CHANGELOG_DISMISSED = "changelog_dismissed_release";
    // Bump this when publishing new notes without changing the Android version code.
    private static final int CHANGELOG_REVISION = 6;
    private static final String GAME_HINT_SEEN = "game_hint_seen";
    private static final String SOURCE_HINT_DISABLED = "source_hint_disabled";
    private static final int SURFACE = 0xff191f2b;
    private static final int RAISED = 0xff242d40;
    private static final int LINE = 0xff323c50;
    private static final int TEXT = 0xfff5f7ff;
    private static final int MUTED = 0xffa7b3c8;
    private static final int ICE = 0xffc1d9fc;
    private static final int INK = 0xff131f33;
    private static final int CHARCOAL = 0xff161313;
    private static final int GALLERY_PANEL = 0xff272321;
    private static final int GALLERY_EDGE = 0xff423a36;
    private static final int WARM_TEXT = 0xffffefdd;
    private static final int WARM_MUTED = 0xffc9b9ae;
    private static final int CORAL = 0xffff836d;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    /** Two lines below a game logo, in dp. */
    private static final int CAPTION_HEIGHT = 32;

    private final List<Tile> visibleTiles = new ArrayList<>();
    private final List<GameCard> visibleGameCards = new ArrayList<>();
    private Catalog catalog;
    private List<Catalog.Station> shownAvailable = java.util.Collections.emptyList();
    private List<Catalog.Station> shownStations = java.util.Collections.emptyList();
    private boolean shownCatalogueRestoring;
    private final Runnable discoveryListener = this::refreshDiscovery;
    private SharedPreferences preferences;
    private Set<String> favourites;
    private View gameHint;
    private Catalog.Game game;
    /** Game whose scenes are behind the game selection, or null for a plain background. */
    private Catalog.Game backdropGame;
    private final LivingBackdrop gamesScene = new LivingBackdrop(0x59100a14);
    private boolean browsingFavourites;
    private boolean browsingGames;
    private int gamesScroll;
    private int savedFavouritesScroll;
    private Bundle stationScrolls = new Bundle();
    private Catalog.Station pendingTune;
    private boolean pendingFavouriteTune;
    private Toast orderToast;
    private int pendingDirection;
    private boolean unavailable;
    private LinearLayout root, header, content, tabs;
    private ScrollView scroll;
    private TextView discoveryFooter;
    private TextView findRadiosDisplay, findRadiosStatus;
    private StationScale findRadiosScale;
    private Controls mini;
    private Controls expanded;
    // Sheets and the full-screen radio have separate lifetimes; settings sit above the radio.
    private Dialog radioDialog;
    private Dialog openDialog;
    private Dialog gameDialog;
    private LivingBackdrop gameScene;
    /** Station or set the open picture selection is for. Survives a restart of the screen. */
    private String picturesFor;
    private AlertDialog settingsChoiceDialog;
    private AlertDialog recordingDialog;
    private AlertDialog changelogDialog;
    private PopupWindow controlHint;
    private View hintAnchor;
    private String hintMessage;
    private final ReleaseCheck updates = new ReleaseCheck(this);
    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;

    private final Player.Listener playerListener = new Player.Listener() {
        @Override public void onEvents(Player player, Player.Events events) {
            updatePlayback();
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener = (prefs, key) -> {
        if (RadioService.FAVOURITES_KEY.equals(key)) refreshFavourites();
        else if (StationExclusions.KEY.equals(key)) {
            if (catalog.excluded(pendingTune)) pendingTune = null;
            renderContent(scroll.getScrollY());
            updatePlayback();
        } else if (GameVisibility.KEY.equals(key)) {
            renderContent(scroll.getScrollY());
        } else if (ShuffleScope.KEY.equals(key)) updateShuffleIndicators();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        catalog = Catalog.get(this);
        preferences = getSharedPreferences(RadioService.PREFS, MODE_PRIVATE);
        favourites = new HashSet<>(preferences.getStringSet(RadioService.FAVOURITES_KEY, java.util.Collections.emptySet()));
        game = findGame(preferences.getString("game", Catalog.DEFAULT_GAME));
        browsingGames = true;
        if (state != null) {
            browsingFavourites = state.getBoolean("favourites_tab");
            browsingGames = state.getBoolean("games_page");
            gamesScroll = state.getInt("games_scroll");
            savedFavouritesScroll = state.getInt("favourites_scroll");
            Bundle saved = state.getBundle("station_scrolls");
            if (saved != null) stationScrolls = saved;
        }

        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setNavigationBarContrastEnforced(false);
        }
        root = vertical();
        root.setBackgroundColor(CHARCOAL);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var padding = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
                return WindowInsets.CONSUMED;
            }
            return insets;
        });
        setContentView(root);

        header = vertical();
        root.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content = vertical();
        content.setPadding(dp(12), dp(6), dp(12), dp(16));
        scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        tabs = horizontal();
        tabs.setPadding(dp(14), 0, dp(14), 0);
        root.addView(tabs, new LinearLayout.LayoutParams(MATCH, dp(58 + growth(13))));
        discoveryFooter = newDiscoveryFooter();
        discoveryFooter.setTextColor(WARM_MUTED);
        discoveryFooter.setBackground(background(GALLERY_PANEL, 6, 0));
        root.addView(discoveryFooter, new LinearLayout.LayoutParams(MATCH, WRAP));
        mini = new Controls(false);
        LinearLayout.LayoutParams miniMargin = new LinearLayout.LayoutParams(MATCH, dp(64 + growth(28)));
        miniMargin.setMargins(dp(12), dp(6), dp(12), dp(2));
        root.addView(mini.container, root.indexOfChild(tabs), miniMargin);
        renderTabs();
        renderContent(savedScroll());
        updatePlayback();
        if (state != null && state.getBoolean("now_playing")) root.post(this::showNowPlaying);
        if (state == null) playFromSearch(getIntent());
        root.post(this::showFirstSteps);
    }

    /** Asks once which games to show, then shows what is new. */
    private void showFirstSteps() {
        if (isFinishing() || isDestroyed()) return;
        if (GameVisibility.chosen(preferences)) {
            showChangelog();
            return;
        }
        if (openDialog == null) showGameChooser(() -> {
            GameVisibility.setChosen(preferences);
            showChangelog();
        });
    }

    private void showChangelog() {
        String release = BuildConfig.VERSION_CODE + ":" + CHANGELOG_REVISION;
        if (isFinishing() || isDestroyed() || release.equals(preferences.getString(CHANGELOG_DISMISSED, ""))) return;

        Runnable acknowledge = () -> preferences.edit().putString(CHANGELOG_DISMISSED, release).apply();
        changelogDialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.changelog_title, BuildConfig.VERSION_NAME))
                .setMessage(R.string.changelog_details)
                .setPositiveButton(R.string.changelog_dismiss, (dialog, which) -> acknowledge.run())
                .setOnCancelListener(dialog -> acknowledge.run())
                .create();
        changelogDialog.setCanceledOnTouchOutside(false);
        changelogDialog.setOnDismissListener(dialog -> changelogDialog = null);
        changelogDialog.show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        playFromSearch(intent);
    }

    private void playFromSearch(Intent intent) {
        if (!android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.equals(intent.getAction())) return;
        String query = intent.getStringExtra(android.app.SearchManager.QUERY);
        catalog.discovery.localCatalogue().addListener(() -> {
            if (!isDestroyed() && !isFinishing() && intent == getIntent()) playRestoredSearch(query);
        }, this::runOnUiThread);
    }

    private void playRestoredSearch(String query) {
        Catalog.Station station = new RadioLibrary(this, catalog)
                .stationForSearch(query == null ? "" : query, currentStation());
        if (station == null) Toast.makeText(this, R.string.no_matching_station, Toast.LENGTH_SHORT).show();
        else tune(station);
    }

    @Override protected void onStart() {
        super.onStart();
        updates.start();
        BackdropPictures.onChange(this::updatePictures);
        BackdropPictures.start(this);
        updatePictures();
        updateMotion();
        catalog.discovery.addDiscoveryListener(discoveryListener);
        catalog.discovery.setInUse(this, true);
        refreshDiscovery();
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener);
        updateShuffleIndicators();
        refreshFavourites();
        unavailable = false;
        SessionToken token = new SessionToken(this, new ComponentName(this, RadioService.class));
        ListenableFuture<MediaController> request = new MediaController.Builder(this, token)
                .setListener(new MediaController.Listener() {
                    @Override public void onExtrasChanged(MediaController player, Bundle extras) {
                        if (player == controller) updatePlayback();
                    }
                })
                .buildAsync();
        controllerFuture = request;
        request.addListener(() -> {
            if (controllerFuture != request) return;
            try {
                controller = request.get();
            } catch (Exception error) {
                unavailable = true;
            }
            if (controller != null) {
                controller.addListener(playerListener);
                if (pendingDirection != 0) {
                    step(pendingDirection > 0);
                } else if (pendingTune != null) {
                    Catalog.Station station = pendingTune;
                    pendingTune = null;
                    tune(station, pendingFavouriteTune);
                }
            }
            updatePlayback();
        }, command -> root.post(command));
    }

    @Override protected void onStop() {
        BackdropPictures.onChange(null);
        dismissControlHint();
        if (recordingDialog != null) recordingDialog.dismiss();
        preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        catalog.discovery.removeDiscoveryListener(discoveryListener);
        catalog.discovery.setInUse(this, false);
        if (controller != null) controller.removeListener(playerListener);
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        controller = null;
        controllerFuture = null;
        updates.stop();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        rememberScroll();
        state.putBoolean("favourites_tab", browsingFavourites);
        state.putBoolean("games_page", browsingGames);
        state.putInt("games_scroll", gamesScroll);
        state.putInt("favourites_scroll", savedFavouritesScroll);
        state.putBundle("station_scrolls", stationScrolls);
        state.putBoolean("now_playing", expanded != null);
        state.putString(PICTURES_FOR, picturesFor);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        updates.destroy();
        if (changelogDialog != null) changelogDialog.dismiss();
        if (settingsChoiceDialog != null) settingsChoiceDialog.dismiss();
        if (recordingDialog != null) recordingDialog.dismiss();
        if (openDialog != null) openDialog.dismiss();
        if (radioDialog != null) radioDialog.dismiss();
        if (gameDialog != null) gameDialog.dismiss();
        super.onDestroy();
    }

    private Catalog.Game findGame(String id) {
        for (Catalog.Game entry : catalog.games) if (entry.id.equals(id)) return entry;
        return catalog.station(Catalog.DEFAULT_STATION).game;
    }

    @Override public void onBackPressed() {
        if (!browsingGames && openDialog == null && radioDialog == null) showTab(false);
        else super.onBackPressed();
    }

    private void renderTabs() {
        tabs.removeAllViews();
        addTab(getString(R.string.games), GAMEPAD, !browsingFavourites, () -> showTab(false));
        addTab(getString(R.string.favourites), HEART, browsingFavourites, () -> showTab(true));
    }

    private void addTab(String name, RadioGraphic.Icon icon, boolean selected, Runnable action) {
        LinearLayout tab = vertical();
        tab.setGravity(Gravity.CENTER);
        int tint = selected ? CORAL : WARM_MUTED;
        tab.addView(new RadioGraphic(this, icon, tint, 21),
                new LinearLayout.LayoutParams(dp(28), dp(24)));
        TextView label = text(name, 11, selected ? WARM_TEXT : tint, selected);
        label.setGravity(Gravity.CENTER);
        tab.addView(label);
        View underline = new View(this);
        underline.setBackground(background(selected ? CORAL : Color.TRANSPARENT, 2, 0));
        LinearLayout.LayoutParams marker = new LinearLayout.LayoutParams(dp(35), dp(2));
        marker.topMargin = dp(4);
        tab.addView(underline, marker);
        tab.setSelected(selected);
        clickable(tab, name, action, 0, 14, 0);
        tabs.addView(tab, new LinearLayout.LayoutParams(0, MATCH, 1));
    }

    private void showTab(boolean favouritesTab) {
        if (favouritesTab ? browsingFavourites : browsingGames) return;
        rememberScroll();
        browsingFavourites = favouritesTab;
        browsingGames = !favouritesTab;
        renderTabs();
        renderContent(savedScroll());
        updatePlayback();
    }

    private void rememberScroll() {
        int position = scroll.getScrollY();
        if (browsingGames) gamesScroll = position;
        else if (browsingFavourites) savedFavouritesScroll = position;
        else stationScrolls.putInt(game.id, position);
    }

    private int savedScroll() {
        if (browsingGames) return gamesScroll;
        if (browsingFavourites) return savedFavouritesScroll;
        return stationScrolls.getInt(game.id);
    }

    private void showRadioSettings() {
        if (expanded != null && radioDialog != null) showSettings();
    }

    private void showSettings() {
        if (openDialog != null || isFinishing() || isDestroyed()) return;
        LinearLayout page = vertical();
        LinearLayout title = horizontal();
        title.setPadding(0, 0, 0, dp(6));
        title.addView(text(getString(R.string.settings), 24, TEXT, true), new LinearLayout.LayoutParams(0, WRAP, 1));
        title.addView(text(BuildConfig.VERSION_NAME, 13, MUTED, false));
        page.addView(title);

        LinearLayout controls = vertical();
        addPlaybackSetting(controls, R.string.tuning_effect_heading, TuningEffect.values(),
                TuningEffect.selected(preferences), effect -> effect.label, effect -> effect.save(preferences));
        addPlaybackSetting(controls, R.string.background_heading, BackgroundMode.values(),
                BackgroundMode.selected(preferences), mode -> mode.label, mode -> {
                    mode.save(preferences);
                    updateMotion();
                });
        addPlaybackSetting(controls, R.string.car_columns_heading, CarCarousel.values(),
                CarCarousel.selected(preferences), option -> option.label, option -> option.save(preferences));
        addPlaybackSetting(controls, R.string.buffer_heading, BufferAhead.values(),
                BufferAhead.selected(preferences), ahead -> ahead.label, ahead -> ahead.save(preferences));
        addPlaybackSetting(controls, R.string.ahead_network_heading, AheadNetwork.values(),
                AheadNetwork.selected(preferences), network -> network.label, network -> network.save(preferences));
        addPlaybackSetting(controls, R.string.after_pause_heading, AfterPause.values(),
                AfterPause.selected(preferences), mode -> mode.label, mode -> mode.save(preferences));
        addDataModeSetting(controls, false);
        addDataModeSetting(controls, true);

        LinearLayout library = vertical();
        TextView sources = text(getString(R.string.radio_library), 17, TEXT, true);
        sources.setPadding(0, dp(8), 0, dp(2));
        library.addView(sources);
        TextView status = text(catalog.discovery.discoveryStatus(), 14, MUTED, false);
        status.setMaxLines(2);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(0, 0, 0, dp(4));
        library.addView(status);
        TextView scan = settingsAction(getString(catalog.discovery.scanRequested()
                ? R.string.check_stations : R.string.scan), () -> {
            openDialog.dismiss();
            catalog.discovery.requestScan();
        });
        TextView discovery = settingsAction(getString(R.string.discovery_details), () -> {
            openDialog.dismiss();
            showDiscoveryDetails();
        });
        addSettingsPair(library, scan, discovery);
        addSettingsPair(library,
                settingsAction(getString(R.string.playback_details), this::showPlaybackDetails),
                settingsInfoAction(R.string.android_auto_heading, R.string.android_auto_setup));
        addSettingsPair(library,
                settingsInfoAction(R.string.credits_heading,
                        R.string.credit_original_project, R.string.credit_licence, R.string.credit_fm_sweep),
                settingsAction(getString(R.string.check_updates), () -> updates.checkNow(true)));
        addSettingsPair(library, settingsAction(getString(R.string.games_shown_heading), () -> {
            openDialog.dismiss();
            showGameChooser(this::showSettings);
        }), settingsAction(getString(R.string.pictures_heading), this::showPictureSettings));

        var screen = getResources().getConfiguration();
        if (screen.screenWidthDp >= 560 && screen.screenHeightDp < 460) {
            addSettingsPair(page, controls, library);
        } else {
            page.addView(controls);
            page.addView(library);
        }
        ScrollView settings = new ScrollView(this);
        settings.addView(page);
        showSheet(settings);
    }

    /** Asks whether the pictures are for one station or for all. */
    private void showPictureSettings() {
        // With the dial open, that is the station in front, even before it plays.
        Catalog.Station station = expanded != null && radioDialog != null && expanded.centred != null
                ? expanded.centred : currentStation();
        if (station == null) {
            showPictures(null);
            return;
        }
        CharSequence[] scopes = {getString(R.string.pictures_for, station.name), getString(R.string.pictures_for_all)};
        showSettingsChoice(new AlertDialog.Builder(this)
                .setTitle(R.string.pictures_heading)
                .setItems(scopes, (dialog, choice) -> {
                    settingsChoiceDialog = null;
                    showPictures(choice == 0 ? station : null);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** @param station null for all stations without pictures of their own */
    private void showPictures(Catalog.Station station) {
        String key = BackdropPictures.key(station);
        String details = getString(R.string.pictures_details, BackdropPictures.LIMIT) + "\n\n"
                + getString(station == null ? R.string.pictures_details_all : R.string.pictures_details_station);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(station == null ? getString(R.string.pictures_for_all) : getString(R.string.pictures_for, station.name))
                .setMessage(details)
                .setPositiveButton(R.string.pictures_choose, (dialog, which) -> choosePictures(key))
                .setNegativeButton(android.R.string.cancel, null);
        if (BackdropPictures.has(key)) {
            builder.setNeutralButton(R.string.pictures_remove, (dialog, which) -> BackdropPictures.remove(this, key));
        }
        showSettingsChoice(builder);
    }

    private void choosePictures(String key) {
        picturesFor = key;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), PICTURES_REQUEST);
        } catch (android.content.ActivityNotFoundException missing) {
            Toast.makeText(this, R.string.pictures_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICTURES_REQUEST || result != RESULT_OK || data == null || picturesFor == null) return;
        List<android.net.Uri> chosen = new ArrayList<>();
        android.content.ClipData several = data.getClipData();
        if (several != null) for (int i = 0; i < several.getItemCount(); i++) chosen.add(several.getItemAt(i).getUri());
        else if (data.getData() != null) chosen.add(data.getData());
        BackdropPictures.replace(this, picturesFor, chosen, count -> {
            if (count == 0 && !isDestroyed()) Toast.makeText(this, R.string.pictures_failed, Toast.LENGTH_SHORT).show();
        });
    }

    /** Gives every backdrop the pictures of the station it stands for. */
    private void updatePictures() {
        Catalog.Station station = currentStation();
        show(gamesScene, station);
        if (gameScene != null) show(gameScene, station);
        if (expanded != null) show(expanded.scene, expanded.centred == null ? station : expanded.centred);
    }

    private void show(LivingBackdrop scene, Catalog.Station station) {
        List<android.graphics.Bitmap> pictures = BackdropPictures.of(this, station);
        // The backdrop stays as it is until they have been read.
        if (pictures != null) scene.setPictures(pictures);
    }

    private void addDataModeSetting(LinearLayout page, boolean metered) {
        int title = metered ? R.string.data_metered_heading : R.string.data_wifi_heading;
        String key = PreloadPolicy.Profile.key(metered);
        PreloadPolicy.Profile selected = PreloadPolicy.Profile.selected(metered, preferences.getString(key, null));
        addSettingsSummary(page, title, selected.label, value -> {
            PreloadPolicy.Profile current = PreloadPolicy.Profile.selected(metered, preferences.getString(key, null));
            LinearLayout choices = vertical();
            choices.setPadding(dp(20), dp(8), dp(20), dp(8));
            choices.addView(text(getString(R.string.data_estimate_note), 14, MUTED, false));
            android.widget.RadioGroup group = new android.widget.RadioGroup(this);
            group.setOrientation(android.widget.RadioGroup.VERTICAL);
            PreloadPolicy.Profile[] profiles = PreloadPolicy.Profile.values();
            int[] ids = new int[profiles.length];
            for (PreloadPolicy.Profile profile : profiles) {
                android.widget.RadioButton radio = new android.widget.RadioButton(this);
                int id = View.generateViewId();
                ids[profile.ordinal()] = id;
                radio.setId(id);
                radio.setText(profile.option);
                radio.setTextColor(TEXT);
                radio.setTextSize(15);
                radio.setMinHeight(dp(56));
                group.addView(radio);
            }
            group.check(ids[current.ordinal()]);
            choices.addView(group);
            ScrollView scroll = new ScrollView(this);
            scroll.addView(choices);
            showSettingsChoice(new AlertDialog.Builder(this).setTitle(title)
                    .setView(scroll)
                    .setPositiveButton(R.string.data_apply, (dialog, which) -> {
                        int checked = group.getCheckedRadioButtonId();
                        for (PreloadPolicy.Profile profile : profiles) {
                            if (ids[profile.ordinal()] != checked) continue;
                            preferences.edit().putString(key, profile.name()).apply();
                            value.setText(profile.label);
                            break;
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null));
        });
    }

    private <T extends Enum<T>> void addPlaybackSetting(LinearLayout page, int title, T[] options, T selected,
            ToIntFunction<T> label, Consumer<T> save) {
        String[] names = new String[options.length];
        for (T option : options) names[option.ordinal()] = getString(label.applyAsInt(option));
        addSettingsSummary(page, title, label.applyAsInt(selected), value -> {
            int checked = java.util.Arrays.asList(names).indexOf(value.getText().toString());
            showSettingsChoice(new AlertDialog.Builder(this).setTitle(title)
                    .setSingleChoiceItems(names, checked, (dialog, choice) -> {
                        save.accept(options[choice]);
                        value.setText(names[choice]);
                        dialog.dismiss();
                    }).setNegativeButton(android.R.string.cancel, null));
        });
    }

    private TextView addSettingsSummary(LinearLayout page, int title, int selected, Consumer<TextView> action) {
        LinearLayout row = horizontal();
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(8), dp(4), dp(8), dp(4));
        row.addView(text(getString(title), 16, TEXT, true), new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView value = text(getString(selected), 14, ICE, false);
        value.setGravity(Gravity.END);
        row.addView(value);
        clickable(row, null, () -> action.accept(value), SURFACE, 8, 0);
        page.addView(row);
        return value;
    }

    private void addSettingsPair(LinearLayout parent, View start, View end) {
        LinearLayout row = horizontal();
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, WRAP, 1);
        first.setMarginEnd(dp(6));
        row.addView(start, first);
        row.addView(end, new LinearLayout.LayoutParams(0, WRAP, 1));
        parent.addView(row);
    }

    private TextView settingsAction(String label, Runnable action) {
        TextView row = text(label, 14, ICE, true);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setPadding(dp(8), dp(3), dp(8), dp(3));
        clickable(row, label, action, SURFACE, 8, 0);
        return row;
    }

    private TextView settingsInfoAction(int title, int... messages) {
        String label = getString(title);
        return settingsAction(label, () -> showSettingsInfo(label, messages));
    }

    private void showSettingsInfo(String title, int... messages) {
        openDialog.dismiss();
        LinearLayout page = vertical();
        page.addView(text(title, 24, TEXT, true));
        for (int message : messages) {
            TextView body = text("", 14, MUTED, false);
            body.setText(getText(message));
            body.setLinkTextColor(ICE);
            if (body.getUrls().length > 0) {
                body.setMovementMethod(LinkMovementMethod.getInstance());
            }
            body.setPadding(0, dp(8), 0, 0);
            page.addView(body);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        showSheet(scroll, this::showSettings);
    }

    private void showDiscoveryDetails() {
        LinearLayout page = vertical();
        page.addView(text(getString(R.string.radio_library), 24, TEXT, true));
        ScrollView details = new ScrollView(this);
        details.addView(text(catalog.discovery.discoveryReport(false), 14, TEXT, false));
        int height = Math.min(370, getResources().getConfiguration().screenHeightDp / 2);
        page.addView(details, new LinearLayout.LayoutParams(MATCH, dp(height)));
        TextView copy = text(getString(R.string.copy_report), 15, ICE, true);
        copy.setGravity(Gravity.CENTER);
        page.addView(copy, new LinearLayout.LayoutParams(MATCH, dp(48)));
        clickable(copy, getString(R.string.copy_report), () -> {
            String report = catalog.discovery.discoveryReport(true);
            getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("GTA Radio discovery report", report));
            Toast.makeText(this, R.string.report_copied, Toast.LENGTH_SHORT).show();
        }, SURFACE, 8, 0);
        showSheet(page, this::showSettings);
    }

    private void showPlaybackDetails() {
        if (controller == null || openDialog == null) {
            Toast.makeText(this, R.string.playback_details_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        Dialog settings = openDialog;
        var request = controller.sendCustomCommand(RadioService.PLAYBACK_DETAILS, Bundle.EMPTY);
        request.addListener(() -> {
            if (openDialog != settings || isDestroyed()) return;
            try {
                SessionResult result = request.get();
                String report = result.extras.getString(RadioService.PLAYBACK_REPORT);
                if (report != null) {
                    settings.dismiss();
                    LinearLayout page = vertical();
                    page.addView(text(getString(R.string.playback_details), 24, TEXT, true));
                    ScrollView scroll = new ScrollView(this);
                    TextView details = text(report, 12, TEXT, false);
                    details.setTypeface(Typeface.MONOSPACE);
                    details.setTextIsSelectable(true);
                    details.setPadding(0, dp(9), 0, dp(9));
                    scroll.addView(details);
                    int height = Math.min(348, getResources().getConfiguration().screenHeightDp / 2);
                    page.addView(scroll, new LinearLayout.LayoutParams(MATCH, dp(height)));
                    TextView copy = text(getString(R.string.copy_report), 15, ICE, true);
                    copy.setGravity(Gravity.CENTER);
                    page.addView(copy, new LinearLayout.LayoutParams(MATCH, dp(48)));
                    clickable(copy, getString(R.string.copy_report), () -> {
                        getSystemService(ClipboardManager.class)
                                .setPrimaryClip(ClipData.newPlainText("Playback details", report));
                        Toast.makeText(this, R.string.report_copied, Toast.LENGTH_SHORT).show();
                    }, SURFACE, 8, 0);
                    showSheet(page, this::showSettings);
                    return;
                }
            } catch (Exception ignored) {
                // A disconnected player has no current report.
            }
            Toast.makeText(this, R.string.playback_details_unavailable, Toast.LENGTH_SHORT).show();
        }, root::post);
    }

    private void renderContent(int position) {
        dismissControlHint();
        content.removeAllViews();
        visibleTiles.clear();
        visibleGameCards.clear();
        findRadiosDisplay = null;
        findRadiosStatus = null;
        findRadiosScale = null;
        boolean restoring = catalog.discovery.catalogueRestoring();
        shownCatalogueRestoring = restoring;
        shownAvailable = catalog.visibleStations(catalog.stations);
        List<Catalog.Station> stations = stationsForPage(shownAvailable);
        shownStations = stations;
        renderHeader(restoring);
        if (browsingGames) {
            renderGames(restoring);
        } else if (browsingFavourites) {
            if (stations.isEmpty() && restoring) {
                content.addView(text(getString(R.string.loading_stations), 14, WARM_MUTED, false));
            } else if (stations.isEmpty()) {
                LinearLayout empty = vertical();
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(16), dp(24), dp(16), dp(24));
                empty.setBackground(background(GALLERY_PANEL, 18, GALLERY_EDGE));
                empty.addView(new RadioGraphic(this, HEART, CORAL, 26),
                        new LinearLayout.LayoutParams(dp(36), dp(42)));
                boolean haveSaved = !favourites.isEmpty();
                empty.addView(text(getString(haveSaved ? R.string.saved_unavailable : R.string.no_saved), 18,
                        WARM_TEXT, true));
                TextView hint = text(getString(haveSaved ? R.string.saved_unavailable_hint
                        : R.string.no_saved_hint), 14, WARM_MUTED, false);
                hint.setGravity(Gravity.CENTER);
                hint.setPadding(0, dp(6), 0, 0);
                empty.addView(hint);
                content.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
        } else if (stations.isEmpty()) {
            if (restoring) {
                content.addView(text(getString(R.string.loading_stations), 14, WARM_MUTED, false));
            } else if (shownAvailable.isEmpty() || !catalog.discovery.initialScanComplete()) {
                renderFindRadios();
            } else {
                TextView unavailable = text(getString(R.string.no_stations_for_game), 15, WARM_MUTED, false);
                unavailable.setPadding(dp(4), dp(12), dp(4), 0);
                content.addView(unavailable);
            }
        }
        int width = getResources().getConfiguration().screenWidthDp;
        int columns = width >= 750 ? 4 : width >= 560 ? 3 : 2;
        int height = browsingFavourites ? 119 + growth(46) : 110 + growth(31);
        renderGrid(stations.size(), columns, height, index -> {
            Tile tile = new Tile(stations.get(index));
            visibleTiles.add(tile);
            return tile.container;
        });
        updateDiscoveryFooters();
        updateGamesBackdrop();
        scroll.post(() -> scroll.scrollTo(0, position));
    }

    private void renderGrid(int size, int columns, int height, IntFunction<View> item) {
        int gap = dp(8);
        for (int first = 0; first < size; first += columns) {
            LinearLayout row = horizontal();
            row.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(MATCH, WRAP);
            rowParams.bottomMargin = gap;
            content.addView(row, rowParams);
            for (int column = 0; column < columns; column++) {
                LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, dp(height), 1);
                tileParams.setMarginStart(column == 0 ? 0 : gap);
                int index = first + column;
                row.addView(index < size ? item.apply(index) : new View(this), tileParams);
            }
        }
    }

    private void renderHeader(boolean restoring) {
        header.removeAllViews();
        LinearLayout actions = horizontal();
        actions.setPaddingRelative(dp(14), dp(2), dp(6), 0);
        boolean stationsPage = !browsingGames && !browsingFavourites;
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, WRAP, 1);
        if (stationsPage) {
            LinearLayout back = horizontal();
            back.addView(new RadioGraphic(this, BACK, WARM_TEXT, 20), new LinearLayout.LayoutParams(dp(22), MATCH));
            TextView label = text(getString(R.string.games), 16, WARM_TEXT, true);
            label.setPaddingRelative(0, 0, dp(10), 0);
            back.addView(label);
            clickable(back, getString(R.string.back_to_games), () -> showTab(false), Color.TRANSPARENT, 10, 0);
            actions.addView(back, new LinearLayout.LayoutParams(WRAP, dp(48 + growth(19))));
            actions.addView(new View(this), space);
        } else {
            TextView heading = text(getString(browsingGames ? R.string.choose_game : R.string.favourites), 30, WARM_TEXT, true);
            heading.setLetterSpacing(-.04f);
            singleLine(heading);
            if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
            actions.addView(heading, space);
        }
        if (browsingGames && !shownAvailable.isEmpty()) {
            actions.addView(gameSortButton(), new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        actions.addView(iconButton(SETTINGS, WARM_TEXT, getString(R.string.settings), this::showSettings, 0, 12),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        header.addView(actions, new LinearLayout.LayoutParams(MATCH, dp(stationsPage ? 50 + growth(19) : 62 + growth(35))));
        if (!stationsPage) return;

        LinearLayout summary = horizontal();
        summary.setPaddingRelative(dp(16), 0, dp(16), dp(10));
        ImageView badge = Artwork.image(this, game.art("badge"));
        LinearLayout.LayoutParams badgeSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        badgeSize.setMarginEnd(dp(12));
        summary.addView(badge, badgeSize);
        LinearLayout words = vertical();
        TextView title = text(game.name, 26, WARM_TEXT, true);
        title.setLetterSpacing(-.035f);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        words.addView(title);
        if (!restoring) {
            TextView count = text(stationCount(shownStations.size()), 14, WARM_MUTED, false);
            count.setPadding(0, dp(4), 0, 0);
            words.addView(count);
        }
        summary.addView(words, new LinearLayout.LayoutParams(0, WRAP, 1));
        bindGameOptions(summary, game);
        header.addView(summary, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    private View gameSortButton() {
        boolean oldest = catalog.oldestFirst();
        String order = getString(oldest ? R.string.games_oldest : R.string.games_newest);
        String other = getString(oldest ? R.string.games_newest : R.string.games_oldest);
        FrameLayout button = iconButton(SORT_GAMES, WARM_TEXT, getString(R.string.games_sort, order, other), () -> {
            catalog.toggleGameOrder();
            showOrder(other);
            renderContent(0);
            updatePlayback();
        }, 0, 12);
        // The icon lists the newest games on top.
        button.getChildAt(0).setScaleY(oldest ? -1 : 1);
        return button;
    }

    private void showOrder(String order) {
        if (orderToast != null) orderToast.cancel();
        orderToast = Toast.makeText(this, order, Toast.LENGTH_SHORT);
        orderToast.show();
    }

    private void renderGames(boolean restoring) {
        if (restoring) {
            content.addView(text(getString(R.string.loading_games), 14, WARM_MUTED, false));
            return;
        }
        if (shownAvailable.isEmpty()) {
            renderFindRadios();
            return;
        }
        List<Catalog.Game> entries = catalog.selectableGames();
        int width = getResources().getConfiguration().screenWidthDp;
        if (!preferences.getBoolean(GAME_HINT_SEEN, false)) renderGameHint();
        LinearLayout saved = horizontal();
        saved.setGravity(Gravity.CENTER);
        saved.addView(new RadioGraphic(this, HEART, Color.WHITE, 22), new LinearLayout.LayoutParams(dp(26), MATCH));
        TextView savedLabel = text(getString(R.string.favourites), 17, Color.WHITE, true);
        savedLabel.setPaddingRelative(dp(10), 0, 0, 0);
        saved.addView(savedLabel);
        clickable(saved, getString(R.string.favourites), this::openFavourites, 0x80d8485e, 14, 0x55ffffff);
        singleLine(savedLabel);
        LinearLayout play = horizontal();
        play.setGravity(Gravity.CENTER);
        TextView playLabel = text(getString(R.string.game_title), 17, Color.WHITE, true);
        singleLine(playLabel);
        play.addView(playLabel);
        clickable(play, getString(R.string.game_open), this::showSignalGame, 0x8c241c3a, 14, 0x55ffffff);
        LinearLayout top = horizontal();
        top.addView(saved, new LinearLayout.LayoutParams(0, MATCH, 1));
        LinearLayout.LayoutParams playSize = new LinearLayout.LayoutParams(0, MATCH, 1);
        playSize.setMarginStart(dp(8));
        top.addView(play, playSize);
        LinearLayout.LayoutParams topSize = new LinearLayout.LayoutParams(MATCH, dp(60));
        topSize.bottomMargin = dp(10);
        content.addView(top, topSize);
        int columns = gameColumns(width);
        int height = 112 + growth(CAPTION_HEIGHT);
        renderGrid(entries.size(), columns, height, index -> {
            Catalog.Game entry = entries.get(index);
            GameCard card = new GameCard(entry, availableIn(entry));
            visibleGameCards.add(card);
            return card.container;
        });
    }

    /** Explains the long press until the listener closes the tip or opens the menu. */
    private void renderGameHint() {
        LinearLayout hint = horizontal();
        hint.setBackground(background(GALLERY_PANEL, 12, CORAL));
        hint.setPaddingRelative(dp(14), dp(4), 0, dp(4));
        hint.addView(text(getString(R.string.game_hold_hint), 14, WARM_TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        hint.addView(iconButton(CLOSE, WARM_MUTED, getString(R.string.source_close_hint), () -> {
            preferences.edit().putBoolean(GAME_HINT_SEEN, true).apply();
            content.removeView(hint);
        }, 0, 18), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(MATCH, WRAP);
        size.bottomMargin = dp(10);
        gameHint = hint;
        content.addView(hint, size);
    }

    private List<Catalog.Game> shownGames() {
        List<Catalog.Game> games = new ArrayList<>();
        for (GameCard card : visibleGameCards) games.add(card.entry);
        return games;
    }

    private int availableIn(Catalog.Game entry) {
        int count = 0;
        for (Catalog.Station station : shownAvailable) if (station.game == entry) count++;
        return count;
    }

    private String stationCount(int count) {
        return getResources().getQuantityString(R.plurals.station_count, count, count);
    }

    private static int gameColumns(int width) { return width >= 840 ? 6 : width >= 560 ? 4 : 3; }

    /** Game logo and name, as shown in the game selection. */
    private FrameLayout gameFace(Catalog.Game entry, String caption) {
        FrameLayout face = new FrameLayout(this);
        ImageView logo = Artwork.image(this, entry.art("logo"));
        FrameLayout.LayoutParams logoSize = new FrameLayout.LayoutParams(MATCH, MATCH);
        logoSize.setMargins(dp(12), dp(12), dp(12), dp(CAPTION_HEIGHT + growth(CAPTION_HEIGHT) + 4));
        face.addView(logo, logoSize);
        TextView name = text(caption, 12, Color.WHITE, false);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams nameSize = new FrameLayout.LayoutParams(MATCH, dp(CAPTION_HEIGHT + growth(CAPTION_HEIGHT)), Gravity.BOTTOM);
        nameSize.setMargins(dp(4), 0, dp(4), dp(3));
        face.addView(name, nameSize);
        return face;
    }

    private void updateGamesBackdrop() {
        Catalog.Station station = currentStation();
        Catalog.Game shown = !browsingGames ? null : station == null ? game : station.game;
        if (shown == backdropGame) return;
        backdropGame = shown;
        if (shown == null) {
            root.setBackgroundColor(CHARCOAL);
            return;
        }
        root.setBackground(gamesScene);
        gamesScene.show(CarDialTheme.of(shown.id));
    }

    /** Moves the backdrop that is on show, unless the listener or the battery saver wants it still. */
    private void updateMotion() {
        boolean moves = BackgroundMode.selected(preferences) == BackgroundMode.MOVING
                && !getSystemService(android.os.PowerManager.class).isPowerSaveMode();
        gamesScene.setMoving(moves && radioDialog == null && gameDialog == null);
        if (expanded != null) expanded.scene.setMoving(moves);
        if (gameScene != null) gameScene.setMoving(moves);
    }

    /** Opens the game's carousel, or its station list if nothing can be played yet. */
    private void openGame(Catalog.Game entry) {
        if (currentStation() == null || catalog.availableStations(entry.stations).isEmpty()) {
            selectGame(entry);
            return;
        }
        game = entry;
        preferences.edit().putString("game", entry.id).apply();
        openDial(entry);
    }

    private void openFavourites() {
        boolean playable = !catalog.availableStations(catalog.favouriteStations(favourites)).isEmpty();
        if (!playable) Toast.makeText(this, R.string.dial_no_favourites, Toast.LENGTH_SHORT).show();
        else if (currentStation() != null) openDial(null);
        else showTab(true);
    }

    /** @param entry null for the favourites */
    private void openDial(Catalog.Game entry) {
        showNowPlaying();
        if (expanded != null) expanded.dialView.openDial(entry);
    }

    private void gameMenu(Catalog.Game entry) {
        dismissControlHint();
        preferences.edit().putBoolean(GAME_HINT_SEEN, true).apply();
        if (gameHint != null) content.removeView(gameHint);
        CharSequence[] actions = {getString(R.string.show_all_stations),
                explained(R.string.hide_game, R.string.hide_game_effect),
                explained(R.string.exclude_game, R.string.exclude_game_effect)};
        AlertDialog.Builder menu = new AlertDialog.Builder(this);
        var items = new android.widget.ArrayAdapter<>(menu.getContext(), android.R.layout.select_dialog_item, actions) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                View item = super.getView(position, recycled, parent);
                item.setPadding(item.getPaddingLeft(), dp(10), item.getPaddingRight(), dp(10));
                return item;
            }
        };
        menu.setTitle(entry.name)
                .setAdapter(items, (dialog, choice) -> {
                    if (choice == 0) selectGame(entry);
                    else if (choice == 1) toggleGame(entry);
                    else gameOptions(entry);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** A menu entry with a smaller line below that says what it does. */
    private CharSequence explained(int action, int effect) {
        String name = getString(action);
        var label = new android.text.SpannableString(name + "\n" + getString(effect));
        label.setSpan(new android.text.style.RelativeSizeSpan(.78f), name.length() + 1, label.length(), 0);
        label.setSpan(new android.text.style.ForegroundColorSpan(MUTED), name.length() + 1, label.length(), 0);
        return label;
    }

    /** @return whether the game is shown afterwards */
    private boolean toggleGame(Catalog.Game entry) {
        List<String> ids = new ArrayList<>();
        for (Catalog.Game each : catalog.games) ids.add(each.id);
        Set<String> before = GameVisibility.hidden(preferences);
        Set<String> after = GameVisibility.toggle(before, entry.id, ids);
        if (after.equals(before)) Toast.makeText(this, R.string.keep_one_game, Toast.LENGTH_SHORT).show();
        else GameVisibility.save(preferences, after);
        return !after.contains(entry.id);
    }

    /** Lets the listener pick the games that appear in the game selection. */
    private void showGameChooser(Runnable afterDismiss) {
        LinearLayout page = vertical();
        page.addView(text(getString(R.string.games_shown_heading), 24, TEXT, true));
        TextView hint = text(getString(R.string.games_shown_hint), 14, MUTED, false);
        hint.setPadding(0, dp(8), 0, dp(12));
        page.addView(hint);
        LinearLayout grid = vertical();
        int columns = getResources().getConfiguration().screenWidthDp >= 560 ? 4 : 3;
        for (int first = 0; first < catalog.games.size(); first += columns) {
            LinearLayout row = horizontal();
            for (int column = 0; column < columns; column++) {
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(104 + growth(CAPTION_HEIGHT)), 1);
                size.setMargins(column == 0 ? 0 : dp(8), 0, 0, dp(8));
                int index = first + column;
                row.addView(index < catalog.games.size() ? gameChoice(catalog.games.get(index)) : new View(this), size);
            }
            grid.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        ScrollView list = new ScrollView(this);
        list.addView(grid);
        int height = Math.min(448, Math.max(112, getResources().getConfiguration().screenHeightDp - 290));
        page.addView(list, new LinearLayout.LayoutParams(MATCH, dp(height)));
        TextView done = text(getString(R.string.done), 16, INK, true);
        done.setGravity(Gravity.CENTER);
        clickable(done, getString(R.string.done), () -> openDialog.dismiss(), ICE, 12, 0);
        LinearLayout.LayoutParams doneSize = new LinearLayout.LayoutParams(MATCH, dp(48));
        doneSize.topMargin = dp(8);
        page.addView(done, doneSize);
        showSheet(page, afterDismiss);
    }

    private View gameChoice(Catalog.Game entry) {
        FrameLayout card = new FrameLayout(this);
        FrameLayout face = gameFace(entry, entry.name);
        card.addView(face, new FrameLayout.LayoutParams(MATCH, MATCH));
        RadioGraphic check = new RadioGraphic(this, CHECK, INK, 15);
        check.setBackground(background(ICE, 11, 0));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.END);
        corner.setMargins(0, dp(5), dp(5), 0);
        card.addView(check, corner);
        Consumer<Boolean> show = visible -> {
            card.setBackground(withRipple(background(visible ? RAISED : 0x33000000, 12, visible ? ICE : LINE), 12));
            card.setContentDescription(getString(visible ? R.string.game_shown : R.string.game_hidden, entry.name));
            face.setAlpha(visible ? 1 : .35f);
            check.setVisibility(visible ? View.VISIBLE : View.GONE);
        };
        show.accept(!catalog.gameHidden(entry));
        card.setFocusable(true);
        card.setOnClickListener(view -> show.accept(toggleGame(entry)));
        return card;
    }

    private void gameOptions(Catalog.Game entry) {
        dismissControlHint();
        boolean restore = catalog.gameExcluded(entry);
        new AlertDialog.Builder(this)
                .setTitle(getString(restore ? R.string.restore_title : R.string.exclude_title, entry.name))
                .setMessage(restore ? R.string.restore_game_message : R.string.exclude_game_message)
                .setNegativeButton(restore ? R.string.keep_excluded : R.string.cancel, null)
                .setPositiveButton(restore ? R.string.restore_game : R.string.exclude_game,
                        (dialog, which) -> StationExclusions.setGame(preferences, entry.id, !restore))
                .show();
    }

    private void bindGameOptions(View view, Catalog.Game entry) {
        view.setOnLongClickListener(v -> { gameOptions(entry); return true; });
        if (!catalog.gameExcluded(entry)) return;
        android.graphics.ColorMatrix grey = new android.graphics.ColorMatrix();
        grey.setSaturation(0);
        android.graphics.Paint paint = new android.graphics.Paint();
        paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(grey));
        view.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
        view.setAlpha(.65f);
        view.setContentDescription(getString(R.string.excluded_tap_restore, entry.name));
        view.setOnClickListener(v -> gameOptions(entry));
    }

    private final class GameCard {
        final Catalog.Game entry;
        final FrameLayout container;
        private String description;
        private boolean active;

        GameCard(Catalog.Game entry, int count) {
            this.entry = entry;
            container = gameFace(entry, catalog.gameExcluded(entry) ? getString(R.string.excluded) : entry.name);
            count(count);
            container.setFocusable(true);
            container.setOnClickListener(ignored -> openGame(entry));
            paint();
            bindGameOptions(container, entry);
            if (!catalog.gameExcluded(entry)) {
                container.setOnLongClickListener(view -> { gameMenu(entry); return true; });
            }
        }

        private void paint() {
            container.setBackground(withRipple(background(active ? 0x4dffffff : 0x590c0a12, 14,
                    active ? 0xe6ffffff : 0x14ffffff), 14));
        }

        void count(int stations) {
            description = entry.name + ", " + stationCount(stations);
            if (!catalog.gameExcluded(entry)) describe();
        }

        private void describe() {
            container.setContentDescription(active ? description + ", " + getString(R.string.playing) : description);
        }

        void update(Catalog.Station station, boolean isPlaying) {
            boolean selected = isPlaying && station != null && station.game == entry;
            if (active == selected) return;
            active = selected;
            describe();
            paint();
        }
    }

    private void renderFindRadios() {
        RadioDiscovery discovery = catalog.discovery;
        RadioFaceplate material = new RadioFaceplate(this);
        LinearLayout card = vertical();
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(material.fascia());
        LinearLayout.LayoutParams cardSize = new LinearLayout.LayoutParams(MATCH, WRAP);
        cardSize.bottomMargin = dp(10);
        content.addView(card, cardSize);

        LinearLayout lcd = vertical();
        lcd.setPadding(dp(14), dp(10), dp(14), dp(4));
        lcd.setBackground(material.lcd());
        card.addView(lcd, new LinearLayout.LayoutParams(MATCH, WRAP));
        findRadiosDisplay = text("", 21, RadioFaceplate.DISPLAY_TEXT, true);
        findRadiosDisplay.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        lcd.addView(findRadiosDisplay);
        findRadiosStatus = text("", 13, RadioFaceplate.DETAIL_TEXT, false);
        findRadiosStatus.setPadding(0, dp(3), 0, dp(4));
        lcd.addView(findRadiosStatus);
        findRadiosScale = new StationScale(this, RadioFaceplate.DETAIL_TEXT, RadioFaceplate.ACCENT);
        lcd.addView(findRadiosScale, new LinearLayout.LayoutParams(MATCH, dp(18)));
        updateFindRadios();

        if (!discovery.scanRequested() || discovery.initialScanComplete()) {
            String label = getString(discovery.scanRequested() ? R.string.scan_again : R.string.scan);
            TextView button = text(label, 15, INK, true);
            button.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams buttonSize = new LinearLayout.LayoutParams(MATCH, dp(48));
            buttonSize.topMargin = dp(8);
            card.addView(button, buttonSize);
            clickable(button, label, () -> discovery.requestScan(), ICE, 9, 0);
        }
    }

    private void updateFindRadios() {
        if (findRadiosDisplay == null) return;
        RadioDiscovery discovery = catalog.discovery;
        RadioDiscovery.Progress progress = discovery.scanProgress();
        if (!discovery.scanRequested()) {
            findRadiosDisplay.setText(R.string.find_radios);
            findRadiosStatus.setText(R.string.find_radios_hint);
        } else if (discovery.initialScanComplete() && shownAvailable.isEmpty()) {
            findRadiosDisplay.setText(R.string.no_radios);
            findRadiosStatus.setText(discovery.discoveryStatus());
        } else {
            int count = shownAvailable.size();
            findRadiosDisplay.setText(getResources().getQuantityString(R.plurals.radios_found, count, count));
            String advice = discovery.discoveryAdvice();
            findRadiosStatus.setText(progress == null || progress.paused() ? discovery.discoveryStatus()
                    : getString(R.string.stations_checked, progress.checked(), progress.total())
                    + (advice == null ? "" : "\n" + advice));
        }
        findRadiosScale.position(progress == null ? 0 : progress.checked() / (float) Math.max(1, progress.total()));
    }

    private List<Catalog.Station> stationsForPage(List<Catalog.Station> available) {
        if (browsingGames) return Collections.emptyList();
        List<Catalog.Station> stations = new ArrayList<>();
        for (Catalog.Station station : available) {
            if (browsingFavourites ? favourites.contains(station.id) : station.game == game) {
                stations.add(station);
            }
        }
        return stations;
    }

    private void refreshDiscovery() {
        List<Catalog.Station> available = catalog.visibleStations(catalog.stations);
        boolean changed = !available.equals(shownAvailable);
        if (available.isEmpty() || shownAvailable.isEmpty()
                || shownCatalogueRestoring != catalog.discovery.catalogueRestoring()
                || (browsingGames && !shownGames().equals(catalog.selectableGames()))
                || !stationsForPage(available).equals(shownStations)
                || (findRadiosDisplay != null && catalog.discovery.initialScanComplete())) {
            renderContent(scroll.getScrollY());
        } else {
            shownAvailable = available;
            if (changed) for (GameCard card : visibleGameCards) card.count(availableIn(card.entry));
            updateFindRadios();
        }
        updateDiscoveryFooters();
        updatePlayback();
    }

    private TextView newDiscoveryFooter() {
        TextView footer = text("", 12, ICE, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(8), dp(5), dp(8), dp(5));
        footer.setBackground(background(SURFACE, 6, 0));
        footer.setVisibility(View.GONE);
        return footer;
    }

    private void updateDiscoveryFooters() {
        String progress = catalog.discovery.discoveryProgress();
        updateDiscoveryFooter(discoveryFooter, findRadiosDisplay == null ? progress : null);
        if (expanded != null) updateDiscoveryFooter(expanded.discoveryFooter, progress);
    }

    private void updateDiscoveryFooter(TextView footer, String progress) {
        if (footer == null) return;
        footer.setVisibility(progress == null ? View.GONE : View.VISIBLE);
        if (progress != null && !progress.contentEquals(footer.getText())) footer.setText(progress);
    }

    private final class Tile {
        final Catalog.Station station;
        final FrameLayout container = new FrameLayout(MainActivity.this);
        final LinearLayout labels = vertical();
        final View playing;
        final FrameLayout card = new FrameLayout(MainActivity.this);
        final FrameLayout heart = new FrameLayout(MainActivity.this);
        boolean active;

        Tile(Catalog.Station station) {
            this.station = station;
            container.setClipToOutline(true);
            String logoPath = station.logo();
            ImageView logo = Artwork.image(MainActivity.this, logoPath);
            container.setBackground(background(GALLERY_PANEL, 15, 0));
            View glass = new View(MainActivity.this);
            Artwork.load(MainActivity.this, logoPath, image ->
                    glass.setBackground(FrostedCard.station(station.id, image, accent(station.game))));
            container.addView(glass, new FrameLayout.LayoutParams(MATCH, MATCH));
            FrameLayout.LayoutParams logoSize = new FrameLayout.LayoutParams(MATCH, MATCH);
            logoSize.setMargins(dp(20), dp(20), dp(20), dp(browsingFavourites ? 38 + growth(46) : 25 + growth(31)));
            improveLogoContrast(logo, station, 6);
            if (station.darkLogo) {
                logo.setBackground(glassSurface(8, 0xe8e9ded7, 0xe0bbb5be, 0x60ffffff));
            }
            if (catalog.excluded(station)) {
                android.graphics.ColorMatrix grey = new android.graphics.ColorMatrix();
                grey.setSaturation(0);
                logo.setColorFilter(new android.graphics.ColorMatrixColorFilter(grey));
                logo.setAlpha(.55f);
            }
            card.addView(logo, logoSize);
            labels.setGravity(Gravity.BOTTOM);
            labels.setPadding(dp(11), 0, dp(6), dp(7));
            TextView name = text(station.name, 13, WARM_TEXT, true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(name);
            if (browsingFavourites) {
                TextView gameName = text(station.game.name, 11, WARM_MUTED, false);
                singleLine(gameName);
                LinearLayout gameBadge = horizontal();
                ImageView badge = Artwork.image(MainActivity.this, station.game.art("badge"));
                LinearLayout.LayoutParams badgeSize = new LinearLayout.LayoutParams(dp(16), dp(14));
                badgeSize.setMarginEnd(dp(5));
                gameBadge.addView(badge, badgeSize);
                gameBadge.addView(gameName, new LinearLayout.LayoutParams(0, WRAP, 1));
                labels.addView(gameBadge, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
            card.addView(labels, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
            clickable(card, stationDescription(), () -> selectStation(station, card), 0, 15, 0);
            card.setOnLongClickListener(view -> {
                showRecordingPicker(station, browsingFavourites);
                return true;
            });
            container.addView(card, new FrameLayout.LayoutParams(MATCH, MATCH));
            FrameLayout.LayoutParams heartParams = new FrameLayout.LayoutParams(dp(48), dp(48),
                    Gravity.TOP | Gravity.END);
            container.addView(heart, heartParams);
            if (catalog.excluded(station)) {
                TextView excluded = text(getString(R.string.excluded), 11, TEXT, true);
                excluded.setPadding(dp(7), dp(3), dp(7), dp(3));
                excluded.setBackground(background(0xdc232323, 8, 0));
                FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
                badge.setMargins(0, dp(7), dp(7), 0);
                container.addView(excluded, badge);
                heart.setVisibility(View.GONE);
            } else updateHeart(heart, station);
            playing = new RadioGraphic(MainActivity.this, LEVELS, accent(station.game), 19);
            playing.setVisibility(View.GONE);
            var playingParams = new FrameLayout.LayoutParams(dp(25), dp(25), Gravity.TOP | Gravity.START);
            playingParams.setMargins(dp(7), dp(8), 0, 0);
            container.addView(playing, playingParams);
            updateBackground(false);
        }

        void update(Catalog.Station current, boolean isPlaying) {
            boolean selected = current == station;
            if (active != selected) {
                active = selected;
                updateBackground(selected);
            }
            int visibility = selected && isPlaying ? View.VISIBLE : View.GONE;
            if (playing.getVisibility() != visibility) {
                playing.setVisibility(visibility);
                card.setContentDescription(stationDescription()
                        + (visibility == View.VISIBLE ? ", " + getString(R.string.playing) : ""));
            }
        }

        private String stationDescription() {
            if (catalog.excluded(station)) return getString(R.string.excluded_tap_restore, station.name);
            return browsingFavourites ? station.name + ", " + station.game.name : station.name;
        }

        private void updateBackground(boolean selected) {
            container.setForeground(background(Color.TRANSPARENT, 15,
                    selected ? accent(station.game) : 0x45f1ddd5));
        }
    }

    private void updateHeart(FrameLayout target, Catalog.Station station) {
        boolean saved = favourites.contains(station.id);
        target.removeAllViews();
        int color = saved ? accent(station.game) : WARM_MUTED;
        RadioGraphic icon = new RadioGraphic(this, saved ? HEART_FILLED : HEART, color, 18);
        target.addView(icon, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        clickable(target, favouriteDescription(station, saved), () -> toggleFavourite(station), 0, 24, 0);
    }

    private String favouriteDescription(Catalog.Station station, boolean saved) {
        return getString(saved ? R.string.remove_favourite_named : R.string.add_favourite_named, station.name);
    }

    private void toggleFavourite(Catalog.Station station) {
        RadioService.toggleFavourite(preferences, station.id);
    }

    private void refreshFavourites() {
        Set<String> saved = preferences.getStringSet(RadioService.FAVOURITES_KEY, java.util.Collections.emptySet());
        if (favourites.equals(saved)) return;
        Set<String> previous = favourites;
        favourites = new HashSet<>(saved);
        if (browsingFavourites) renderContent(scroll.getScrollY());
        else for (Tile tile : visibleTiles) {
            if (previous.contains(tile.station.id) != favourites.contains(tile.station.id)) updateHeart(tile.heart, tile.station);
        }
        updatePlayback();
    }

    private final class Controls {
        final LinearLayout container = vertical();
        final FrameLayout play = new FrameLayout(MainActivity.this);
        final TextView name = text("", 16, TEXT, true);
        final TextView status = text("", 12, MUTED, false);
        final FrameLayout artwork = new FrameLayout(MainActivity.this);
        final FrameLayout favourite = new FrameLayout(MainActivity.this);
        final boolean full;
        private TextView discoveryFooter;
        private RadioGraphic favouriteIcon;
        private boolean favouriteSaved;
        private RadioGraphic playIcon;
        private ShuffleButton shuffleButton;
        /** Set only for the full-screen radio. */
        private DialView dialView;
        /** In a view of its own, so that its motion never redraws the logos. */
        final LivingBackdrop scene = new LivingBackdrop(0);
        /** Station in front on the dial, which need not play yet. */
        private Catalog.Station centred;
        /** Loads the station for a trip and shows how far that has come. */
        private TextView loadLabel;
        private LinearLayout loadChip;
        private android.graphics.drawable.ClipDrawable loadFill;
        private GradientDrawable loadFillShape;
        Catalog.Station lastStation;

        Controls(boolean full) {
            this.full = full;
            if (full) makeDial();
            else makeMini();
            play.setOnLongClickListener(view -> {
                showRecordingPicker(currentStation(), preferences.getBoolean(RadioService.FAVOURITES_PLAYBACK, false));
                return true;
            });
        }

        private void makeMini() {
            container.setGravity(Gravity.CENTER_VERTICAL);
            container.setPadding(dp(9), 0, dp(3), 0);
            container.setBackground(glassSurface(13, 0xff332b28, 0xff24201f, GALLERY_EDGE));
            name.setTextColor(WARM_TEXT);
            status.setTextColor(WARM_MUTED);
            LinearLayout row = horizontal();
            LinearLayout open = horizontal();
            LinearLayout.LayoutParams art = new LinearLayout.LayoutParams(dp(43), dp(43));
            art.rightMargin = dp(10);
            open.addView(artwork, art);
            LinearLayout words = vertical();
            singleLine(name);
            singleLine(status);
            status.setPadding(0, dp(3), 0, 0);
            words.addView(name);
            words.addView(status);
            open.addView(words, new LinearLayout.LayoutParams(0, WRAP, 1));
            clickable(open, getString(R.string.open_player), MainActivity.this::showNowPlaying, 0, 12, 0);
            row.addView(open, new LinearLayout.LayoutParams(0, dp(56 + growth(28)), 1));
            shuffleButton = new ShuffleButton(new RadioGraphic(MainActivity.this, SHUFFLE,
                    WARM_TEXT, 22), MATCH, 0, 18, 0);
            row.addView(shuffleButton, new LinearLayout.LayoutParams(dp(44), dp(52)));
            row.addView(play, new LinearLayout.LayoutParams(dp(49), dp(52)));
            row.addView(iconButton(NEXT, WARM_TEXT, getString(R.string.next_station), () -> step(true), 0, 22),
                    new LinearLayout.LayoutParams(dp(48), dp(52)));
            container.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        private void makeDial() {
            dialView = new DialView(MainActivity.this, catalog, preferences, new DialView.Host() {
                @Override public void tune(Catalog.Station station, boolean fromFavourites) {
                    MainActivity.this.tune(station, fromFavourites);
                }
                @Override public void togglePlayback() { MainActivity.this.togglePlayback(play); }
                @Override public void chooseRecording(Catalog.Station station) {
                    showRecordingPicker(station, preferences.getBoolean(RadioService.FAVOURITES_PLAYBACK, false));
                }
                @Override public void chooseGame() {
                    if (radioDialog != null) radioDialog.dismiss();
                    showTab(false);
                }
                @Override public long bufferedMs() {
                    return controller == null ? 0 : controller.getTotalBufferedDuration();
                }
                @Override public void onCentred(Catalog.Station station) {
                    updateFavouriteKey(station);
                    updateLoadChip();
                    centred = station;
                    updatePictures();
                }
                @Override public void onDialShown(String dialId) {
                    colourLoadChip(dialId);
                    scene.show(CarDialTheme.of(dialId));
                }
            });
            makeLoadChip();
            LinearLayout keys = horizontal();
            shuffleButton = new ShuffleButton(new RadioGraphic(MainActivity.this, SHUFFLE, Color.WHITE, 22),
                    MATCH, 0, 14, 0);
            addDialKey(keys, shuffleButton, 1);
            addDialKey(keys, radioKey(PREVIOUS, getString(R.string.previous_station), () -> stepDial(-1), 22), 1);
            setRadioKey(play, getString(R.string.play), () -> dialView.playPause());
            play.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000),
                    background(Color.WHITE, 32, 0), null));
            keys.addView(play, new LinearLayout.LayoutParams(dp(64), dp(64)));
            addDialKey(keys, radioKey(NEXT, getString(R.string.next_station), () -> stepDial(1), 22), 1);
            setRadioKey(favourite, getString(R.string.favourite), () -> toggleFavourite(dialView.centred()));
            favourite.setOnLongClickListener(view -> {
                if (!dialView.toggleFavourites()) {
                    Toast.makeText(MainActivity.this, R.string.dial_no_favourites, Toast.LENGTH_SHORT).show();
                }
                return true;
            });
            addDialKey(keys, favourite, 1);
            addDialKey(keys, radioKey(SETTINGS, getString(R.string.settings), MainActivity.this::showRadioSettings, 21), 1);
            container.addView(keys, new LinearLayout.LayoutParams(MATCH, dp(68)));
        }

        /** Turns the dial to its neighbour, or follows the shuffle order if one is set. */
        private void stepDial(int direction) {
            if (shuffleScope() == ShuffleScope.SEQUENTIAL) dialView.step(direction);
            else step(direction > 0);
        }

        private void addDialKey(LinearLayout keys, View key, float weight) {
            key.setBackground(withRipple(background(Color.TRANSPARENT, 24, 0), 24));
            keys.addView(key, new LinearLayout.LayoutParams(0, dp(52), weight));
        }

        private void makeLoadChip() {
            loadChip = horizontal();
            loadChip.setGravity(Gravity.CENTER);
            loadChip.setPadding(dp(16), 0, dp(18), 0);
            loadChip.setMinimumWidth(dp(210));
            loadChip.addView(new RadioGraphic(MainActivity.this, DOWNLOAD, Color.WHITE, 18),
                    new LinearLayout.LayoutParams(dp(22), MATCH));
            loadLabel = text("", 14, Color.WHITE, false);
            loadLabel.setPaddingRelative(dp(8), 0, 0, 0);
            loadChip.addView(loadLabel);
            loadFillShape = background(ICE, 22, 0);
            loadFill = new android.graphics.drawable.ClipDrawable(loadFillShape, Gravity.START,
                    android.graphics.drawable.ClipDrawable.HORIZONTAL);
            loadChip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2affffff), new LayerDrawable(
                    new android.graphics.drawable.Drawable[]{background(0x73100c16, 22, 0x33ffffff), loadFill}),
                    background(Color.WHITE, 22, 0)));
            loadChip.setFocusable(true);
            loadChip.setOnClickListener(view -> loadForRoad());
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(WRAP, dp(48));
            size.gravity = Gravity.CENTER_HORIZONTAL;
            size.bottomMargin = dp(14);
            container.addView(loadChip, size);
            Runnable refresh = new Runnable() {
                @Override public void run() {
                    updateLoadChip();
                    loadChip.postDelayed(this, 3_000);
                }
            };
            loadChip.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { view.post(refresh); }
                @Override public void onViewDetachedFromWindow(View view) { view.removeCallbacks(refresh); }
            });
            updateLoadChip();
        }

        private void colourLoadChip(String dialId) {
            loadFillShape.setColor(CarDialTheme.of(dialId).accent & 0xffffff | 0xb0000000);
        }

        private void updateLoadChip() {
            Catalog.Station centred = dialView.centred();
            boolean loading = controller != null && centred != null && centred.id.equals(
                    controller.getSessionExtras().getString(RadioService.LOAD_AHEAD_STATION));
            long target = BufferAhead.minutes(BufferAhead.SIXTY.targetMs);
            long minutes = loading ? Math.min(target, BufferAhead.minutes(controller.getTotalBufferedDuration())) : 0;
            // Loading pauses at the target and resumes once a minute has been played.
            boolean ready = minutes >= target - 2;
            String label = !loading ? getString(R.string.load_for_road)
                    : ready ? getString(R.string.load_ready) : getString(R.string.load_progress, (int) minutes);
            loadFill.setLevel(ready ? 10_000 : (int) (10_000 * minutes / target));
            if (label.contentEquals(loadLabel.getText())) return;
            loadLabel.setText(label);
            loadChip.setContentDescription(label);
        }

        private void loadForRoad() {
            Catalog.Station centred = dialView.centred();
            if (centred == null) return;
            if (controller == null) {
                Toast.makeText(MainActivity.this, R.string.player_unavailable_toast, Toast.LENGTH_SHORT).show();
                return;
            }
            if (AheadNetwork.selected(preferences) == AheadNetwork.WIFI
                    && getSystemService(android.net.ConnectivityManager.class).isActiveNetworkMetered()) {
                Toast.makeText(MainActivity.this, R.string.load_needs_wifi, Toast.LENGTH_LONG).show();
                return;
            }
            Bundle arguments = new Bundle();
            arguments.putString(RadioService.STATION_ID, centred.id);
            arguments.putBoolean(RadioService.FAVOURITES_PLAYBACK, dialView.favourites());
            controller.sendCustomCommand(RadioService.LOAD_AHEAD, arguments);
        }

        private FrameLayout widthLimitedFrame(int maxWidth) {
            int limit = dp(maxWidth);
            return new FrameLayout(MainActivity.this) {
                @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    if (MeasureSpec.getSize(widthMeasureSpec) > limit) {
                        widthMeasureSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.EXACTLY);
                    }
                    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                }
            };
        }

        private FrameLayout fullScreen() {
            FrameLayout screen = new FrameLayout(MainActivity.this);
            screen.setBackgroundColor(Color.BLACK);
            View backdrop = new View(MainActivity.this);
            backdrop.setBackground(scene);
            screen.addView(backdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
            screen.addView(dialView, new FrameLayout.LayoutParams(MATCH, MATCH));

            FrameLayout overlay = new FrameLayout(MainActivity.this);
            screen.addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
            // Legacy immersive dialogs can report zero insets for transient bars.
            WindowInsets host = Build.VERSION.SDK_INT < 30 ? root.getRootWindowInsets() : null;
            int hostLeft = host == null ? 0 : Math.max(host.getStableInsetLeft(), host.getSystemWindowInsetLeft());
            int hostTop = host == null ? 0 : Math.max(host.getStableInsetTop(), host.getSystemWindowInsetTop());
            int hostRight = host == null ? 0 : Math.max(host.getStableInsetRight(), host.getSystemWindowInsetRight());
            int hostBottom = host == null ? 0 : Math.max(host.getStableInsetBottom(), host.getSystemWindowInsetBottom());
            overlay.setPadding(dp(16) + hostLeft, dp(12) + hostTop,
                    dp(16) + hostRight, dp(16) + hostBottom);
            overlay.setOnApplyWindowInsetsListener((view, insets) -> {
                int left, top, right, bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    var safe = insets.getInsetsIgnoringVisibility(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    left = safe.left;
                    top = safe.top;
                    right = safe.right;
                    bottom = safe.bottom;
                } else {
                    left = insets.getStableInsetLeft();
                    top = insets.getStableInsetTop();
                    right = insets.getStableInsetRight();
                    bottom = insets.getStableInsetBottom();
                }
                if (Build.VERSION.SDK_INT >= 28 && Build.VERSION.SDK_INT < 30
                        && insets.getDisplayCutout() != null) {
                    var cutout = insets.getDisplayCutout();
                    left = Math.max(left, cutout.getSafeInsetLeft());
                    top = Math.max(top, cutout.getSafeInsetTop());
                    right = Math.max(right, cutout.getSafeInsetRight());
                    bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                }
                view.setPadding(dp(16) + Math.max(left, hostLeft), dp(12) + Math.max(top, hostTop),
                        dp(16) + Math.max(right, hostRight), dp(16) + Math.max(bottom, hostBottom));
                return insets;
            });

            FrameLayout dock = widthLimitedFrame(520);
            dock.addView(container, new FrameLayout.LayoutParams(MATCH, WRAP));
            var dockPosition = new FrameLayout.LayoutParams(MATCH, WRAP,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            LinearLayout bottom = vertical();
            bottom.setGravity(Gravity.CENTER_HORIZONTAL);
            bottom.addView(dock, new LinearLayout.LayoutParams(MATCH, WRAP));
            discoveryFooter = newDiscoveryFooter();
            bottom.addView(discoveryFooter, new LinearLayout.LayoutParams(WRAP, WRAP));
            overlay.addView(bottom, dockPosition);
            bottom.addOnLayoutChangeListener((view, left, top, right, lower,
                    oldLeft, oldTop, oldRight, oldLower) -> dialView.setSafeArea(
                    overlay.getPaddingLeft() - dp(16), overlay.getPaddingTop(),
                    overlay.getWidth() - overlay.getPaddingRight() + dp(16), top - dp(8)));
            return screen;
        }

        private FrameLayout radioKey(RadioGraphic.Icon icon, String description, Runnable action, int size) {
            FrameLayout button = new FrameLayout(MainActivity.this);
            button.addView(new RadioGraphic(MainActivity.this, icon, Color.WHITE, size),
                    new FrameLayout.LayoutParams(MATCH, MATCH));
            setRadioKey(button, description, action);
            return button;
        }

        private void setRadioKey(FrameLayout button, String description, Runnable action) {
            button.setContentDescription(description);
            button.setFocusable(true);
            button.setOnClickListener(ignored -> action.run());
        }

        private void updateFavouriteKey(Catalog.Station station) {
            boolean saved = favourites.contains(station.id);
            if (favouriteIcon == null || favouriteSaved != saved) {
                if (favouriteIcon != null) favourite.removeView(favouriteIcon);
                favouriteIcon = new RadioGraphic(MainActivity.this, saved ? HEART_FILLED : HEART,
                        saved ? RadioFaceplate.ACCENT : Color.WHITE, 20);
                favourite.addView(favouriteIcon, new FrameLayout.LayoutParams(MATCH, MATCH));
                favouriteSaved = saved;
            }
            favourite.setContentDescription(favouriteDescription(station, saved));
        }

        private void updateDial(Catalog.Station station, boolean requested, String subtitle) {
            lastStation = station;
            dialView.update(station, requested, subtitle);
            Catalog.Station centred = dialView.centred();
            updateFavouriteKey(centred == null ? station : centred);
            updateLoadChip();
            updatePlayIcon(requested);
        }

        void update(Catalog.Station station, boolean requested, String subtitle) {
            if (dialView != null) {
                updateDial(station, requested, subtitle);
                return;
            }
            if (lastStation != station) {
                artwork.removeAllViews();
                artwork.setBackground(background(CHARCOAL, 9, GALLERY_EDGE));
                artwork.setClipToOutline(true);
                ImageView logo = Artwork.image(MainActivity.this, station.game.art("badge"));
                artwork.addView(logo, new FrameLayout.LayoutParams(dp(37), dp(37), Gravity.CENTER));
                name.setText(station.name);
                lastStation = station;
            }
            status.setText(subtitle);
            updatePlayIcon(requested);
        }

        private void updatePlayIcon(boolean requested) {
            String description = getString(requested ? R.string.pause : R.string.play);
            RadioGraphic.Icon icon = requested ? PAUSE : PLAY;
            if (playIcon == null || !description.contentEquals(play.getContentDescription())) {
                if (playIcon != null) play.removeView(playIcon);
                playIcon = new RadioGraphic(MainActivity.this, icon,
                        full ? 0xff17121c : WARM_TEXT, 24);
                if (full) {
                    play.addView(playIcon, new FrameLayout.LayoutParams(MATCH, MATCH));
                    play.setContentDescription(description);
                } else {
                    play.addView(playIcon, new FrameLayout.LayoutParams(dp(42), dp(39), Gravity.CENTER));
                    clickable(play, description, () -> togglePlayback(play), 0, 17, 0);
                }
            }
        }
    }

    private void selectGame(Catalog.Game selected) {
        rememberScroll();
        game = selected;
        browsingFavourites = false;
        browsingGames = false;
        preferences.edit().putString("game", selected.id).apply();
        renderTabs();
        renderContent(savedScroll());
        updatePlayback();
    }

    private ShuffleScope shuffleScope() {
        return ShuffleScope.selected(preferences);
    }

    private void updateShuffleIndicators() {
        if (mini != null) mini.shuffleButton.refresh();
        if (expanded != null) expanded.shuffleButton.refresh();
    }

    private AlertDialog showSettingsChoice(AlertDialog.Builder builder) {
        if (settingsChoiceDialog != null) return null;
        AlertDialog dialog = builder.create();
        settingsChoiceDialog = dialog;
        // A choice can open the next dialog before this one reports its end.
        dialog.setOnDismissListener(ignored -> {
            if (settingsChoiceDialog == dialog) settingsChoiceDialog = null;
        });
        dialog.show();
        return dialog;
    }

    private CheckBox reminderCheckbox(String preferenceKey) {
        CheckBox checkbox = new CheckBox(this);
        checkbox.setText(R.string.source_disable_hints);
        checkbox.setChecked(preferences.getBoolean(preferenceKey, false));
        checkbox.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean(preferenceKey, checked).apply());
        return checkbox;
    }

    private void dismissControlHint() {
        if (controlHint != null) controlHint.dismiss();
    }

    private void showSourceHint(View anchor) {
        if (!preferences.getBoolean(SOURCE_HINT_DISABLED, false)) {
            showControlHint(anchor, getString(R.string.source_hold_hint));
        }
    }

    private boolean showControlHint(View anchor, String message) {
        if (!anchor.isShown() || !anchor.isAttachedToWindow() || isFinishing()) return false;
        if (controlHint != null && hintAnchor == anchor && message.equals(hintMessage)) return true;
        dismissControlHint();

        Rect frame = new Rect();
        anchor.getWindowVisibleDisplayFrame(frame);
        int margin = dp(8);
        int maxWidth = Math.min(dp(246), frame.width() - margin * 2);
        if (maxWidth <= 0) return false;

        TextView label = text(message, 13, TEXT, true);
        label.setPadding(dp(13), dp(10), 0, dp(10));
        LinearLayout hintBody = horizontal();
        hintBody.setGravity(Gravity.TOP);
        hintBody.setBackground(background(RAISED, 10, 0));
        hintBody.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        hintBody.addView(iconButton(CLOSE, MUTED, getString(R.string.source_close_hint),
                this::dismissControlHint, 0, 10), new LinearLayout.LayoutParams(dp(48), dp(48)));
        hintBody.setOnLongClickListener(view -> {
            dismissControlHint();
            return true;
        });
        hintBody.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int width = hintBody.getMeasuredWidth();
        int tipWidth = dp(14);
        int tipHeight = dp(7);
        int gap = dp(4);
        int height = hintBody.getMeasuredHeight() + tipHeight;

        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int centre = location[0] + anchor.getWidth() / 2;
        int left = Math.max(frame.left + margin, Math.min(centre - width / 2, frame.right - margin - width));
        int spaceAbove = location[1] - frame.top;
        int spaceBelow = frame.bottom - location[1] - anchor.getHeight();
        boolean above = spaceAbove >= height + gap || spaceAbove > spaceBelow;

        View tip = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path shape = new Path();

            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(RAISED);
                shape.rewind();
                shape.moveTo(0, above ? 0 : getHeight());
                shape.lineTo(getWidth(), above ? 0 : getHeight());
                shape.lineTo(getWidth() / 2f, above ? getHeight() : 0);
                shape.close();
                canvas.drawPath(shape, paint);
            }
        };
        LinearLayout bubble = vertical();
        LinearLayout.LayoutParams tipPosition = new LinearLayout.LayoutParams(tipWidth, tipHeight);
        tipPosition.leftMargin = Math.max(dp(8), Math.min(centre - left - tipWidth / 2, width - tipWidth - dp(8)));
        if (!above) bubble.addView(tip, tipPosition);
        bubble.addView(hintBody, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (above) bubble.addView(tip, tipPosition);

        PopupWindow popup = new PopupWindow(bubble, width, height, false);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(dp(4));
        android.view.ViewTreeObserver observer = anchor.getViewTreeObserver();
        Rect visible = new Rect();
        int[] current = new int[2];
        android.view.ViewTreeObserver.OnPreDrawListener follow = () -> {
            if (!anchor.isAttachedToWindow() || !anchor.isShown()) {
                popup.dismiss();
                return true;
            }
            boolean onScreen = anchor.getLocalVisibleRect(visible)
                    && visible.contains(anchor.getWidth() / 2, anchor.getHeight() / 2);
            anchor.getLocationOnScreen(current);
            int y = above ? current[1] - height - gap : current[1] + anchor.getHeight() + gap;
            boolean flip = above ? y < frame.top : y + height > frame.bottom;
            if (onScreen && flip && (above ? current[1] + anchor.getHeight() + gap + height <= frame.bottom
                    : current[1] - gap - height >= frame.top)) {
                popup.dismiss();
                if (anchor.isAttachedToWindow()) showControlHint(anchor, message);
                return true;
            }
            popup.setTouchable(onScreen);
            bubble.setVisibility(onScreen ? View.VISIBLE : View.INVISIBLE);
            popup.update(left + current[0] - location[0], y, width, height);
            return true;
        };
        View.OnAttachStateChangeListener attachment = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { popup.dismiss(); }
        };
        popup.setOnDismissListener(() -> {
            anchor.removeOnAttachStateChangeListener(attachment);
            if (observer.isAlive()) observer.removeOnPreDrawListener(follow);
            if (controlHint == popup) {
                controlHint = null;
                hintAnchor = null;
                hintMessage = null;
            }
        });
        try {
            int y = above ? location[1] - height - gap : location[1] + anchor.getHeight() + gap;
            popup.showAtLocation(anchor, Gravity.TOP | Gravity.LEFT, left, y);
        } catch (WindowManager.BadTokenException ignored) {
            // The anchor can lose its window during a screen transition.
            return false;
        }
        if (!popup.isShowing()) return false;
        anchor.addOnAttachStateChangeListener(attachment);
        observer.addOnPreDrawListener(follow);
        controlHint = popup;
        hintAnchor = anchor;
        hintMessage = message;
        anchor.announceForAccessibility(message);
        return true;
    }

    private final class ShuffleButton extends FrameLayout {
        private final TextView marker = text("", 10, INK, true);
        private final RadioGraphic symbol;

        ShuffleButton(RadioGraphic face, int width, int fill, int radius, int stroke) {
            super(MainActivity.this);
            symbol = face;
            addView(face, new FrameLayout.LayoutParams(width, MATCH));
            marker.setGravity(Gravity.CENTER);
            marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            marker.setBackground(background(ICE, 8, 0));
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.TOP | Gravity.END);
            position.setMargins(0, dp(3), dp(3), 0);
            addView(marker, position);
            clickable(this, getString(R.string.order_label), () -> {
                ShuffleScope order = ShuffleScope.cycle(preferences);
                updateShuffleIndicators();
                showOrder(getString(order.label));
            }, fill, radius, stroke);
            refresh();
        }

        void refresh() {
            ShuffleScope scope = shuffleScope();
            symbol.setSequential(scope == ShuffleScope.SEQUENTIAL);
            marker.setVisibility(scope == ShuffleScope.GAME || scope == ShuffleScope.FAVOURITES ? View.VISIBLE : View.GONE);
            marker.setText(scope == ShuffleScope.GAME ? "1" : "♥");
            setContentDescription(getString(R.string.order_description, getString(scope.label)));
        }
    }

    private void showNowPlaying() {
        dismissControlHint();
        if (radioDialog != null || openDialog != null || isFinishing() || currentStation() == null) return;
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
        expanded = new Controls(true);
        dialog.setContentView(expanded.fullScreen());
        updateDiscoveryFooters();
        dialog.setOnDismissListener(ignored -> {
            if (radioDialog == dialog) {
                dismissControlHint();
                radioDialog = null;
                expanded = null;
                updateMotion();
            }
        });
        radioDialog = dialog;
        updateMotion();
        updatePlayback();
        showFullScreen(dialog);
    }

    /** Opens the mini-game in the colours of the current game. The radio keeps playing. */
    private void showSignalGame() {
        dismissControlHint();
        if (gameDialog != null || openDialog != null || isFinishing()) return;
        Catalog.Station station = currentStation();
        CarDialTheme theme = CarDialTheme.of((station == null ? game : station.game).id);
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
        FrameLayout screen = new FrameLayout(this);
        gameScene = new LivingBackdrop(0x73100a14);
        gameScene.show(theme);
        updatePictures();
        View backdrop = new View(this);
        backdrop.setBackground(gameScene);
        screen.addView(backdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
        SignalGameView field = new SignalGameView(this, preferences, theme);
        screen.addView(field, new FrameLayout.LayoutParams(MATCH, MATCH));
        FrameLayout close = iconButton(CLOSE, Color.WHITE, getString(R.string.game_close), dialog::dismiss, 0x59100c16, 24);
        FrameLayout.LayoutParams closeSize = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
        closeSize.setMargins(0, dp(10), dp(10), 0);
        screen.addView(close, closeSize);
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            int inset = Math.max(insets.getStableInsetTop(), Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null
                    ? insets.getDisplayCutout().getSafeInsetTop() : 0);
            field.setInsetTop(inset);
            close.setTranslationY(inset);
            return insets;
        });
        dialog.setContentView(screen);
        dialog.setOnDismissListener(ignored -> {
            gameDialog = null;
            gameScene = null;
            updateMotion();
        });
        gameDialog = dialog;
        updateMotion();
        showFullScreen(dialog);
    }

    private void showFullScreen(Dialog dialog) {
        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setLayout(MATCH, MATCH);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setNavigationBarContrastEnforced(false);
            WindowInsetsController bars = window.getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.statusBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
        window.getDecorView().requestApplyInsets();
    }

    private void showSheet(View page) {
        dismissControlHint();
        showSheet(page, null);
    }

    private void showSheet(View page, Runnable afterDismiss) {
        dismissControlHint();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout frame = vertical();
        frame.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable shape = background(SURFACE, 24, LINE);
        float corner = dp(24);
        shape.setCornerRadii(new float[]{corner, corner, corner, corner, 0, 0, 0, 0});
        frame.setBackground(shape);
        frame.addView(page, new LinearLayout.LayoutParams(MATCH, WRAP));
        dialog.setContentView(frame);
        dialog.setOnDismissListener(ignored -> {
            if (openDialog == dialog) openDialog = null;
            if (afterDismiss != null) root.post(() -> {
                if (openDialog == null && !isDestroyed() && !isFinishing() && !isChangingConfigurations()) {
                    afterDismiss.run();
                }
            });
        });
        openDialog = dialog;
        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int width = getResources().getConfiguration().screenWidthDp > 580 ? dp(580) : MATCH;
        window.setLayout(width, WRAP);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.63f);
    }

    private void offerRestore(Catalog.Station station) {
        if (catalog.gameExcluded(station.game)) { gameOptions(station.game); return; }
        dismissControlHint();
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.restore_title, station.name))
                .setMessage(R.string.restore_station_message)
                .setNegativeButton(R.string.keep_excluded, null)
                .setPositiveButton(R.string.restore, (dialog, which) -> StationExclusions.set(preferences, station.id, false))
                .show();
    }

    private void showRecordingPicker(Catalog.Station station, boolean fromFavourites) {
        dismissControlHint();
        if (catalog.excluded(station)) { offerRestore(station); return; }
        if (recordingDialog != null || !catalog.available(station)) return;

        LinearLayout panel = vertical();
        panel.setPadding(dp(20), dp(8), dp(20), 0);
        TextView status = text(getString(R.string.checking_recordings), 14, MUTED, false);
        status.setPadding(0, dp(6), 0, dp(10));
        panel.addView(status);
        LinearLayout choices = vertical();
        ScrollView list = new ScrollView(this);
        list.addView(choices);
        panel.addView(list, new LinearLayout.LayoutParams(MATCH, WRAP));
        panel.addView(settingsAction(getString(R.string.pictures_heading), () -> {
            if (recordingDialog != null) recordingDialog.dismiss();
            showPictures(station);
        }));
        panel.addView(settingsAction(getString(R.string.exclude_station), () -> {
            if (recordingDialog != null) recordingDialog.dismiss();
            StationExclusions.set(preferences, station.id, true);
            Toast.makeText(this, getString(R.string.station_excluded, station.name), Toast.LENGTH_SHORT).show();
        }));
        panel.addView(reminderCheckbox(SOURCE_HINT_DISABLED), new LinearLayout.LayoutParams(MATCH, WRAP));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(station.name)
                .setView(panel)
                .setNegativeButton(R.string.close, null)
                .create();
        recordingDialog = dialog;
        dialog.show();
        ListenableFuture<List<RadioDiscovery.Recording>> request =
                catalog.discovery.recordings(station.id, Collections.emptySet(), true);
        dialog.setOnDismissListener(ignored -> {
            request.cancel(false);
            if (recordingDialog == dialog) recordingDialog = null;
        });
        request.addListener(() -> {
            if (recordingDialog != dialog || !dialog.isShowing()) return;
            List<RadioDiscovery.Recording> recordings;
            try {
                recordings = request.get();
            } catch (Exception ignored) {
                recordings = Collections.emptyList();
            }
            status.setText(recordings.size() > 1 ? R.string.choose_recording : R.string.no_recordings);
            // Keep the reminder checkbox visible even when several titles wrap.
            if (recordings.size() > 2) list.getLayoutParams().height = dp(210);
            RadioDiscovery.Source preferred = catalog.discovery.source(station.id);
            for (RadioDiscovery.Recording recording : recordings) {
                boolean saved = preferred != null && preferred.videoId().equals(recording.videoId());
                long seconds = recording.durationMs() / 1000;
                String duration = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
                String summary = (saved ? getString(R.string.preferred) + " · " : "") + duration + " · " + recording.videoId();
                LinearLayout row = vertical();
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                TextView title = text(recording.title(), 14, TEXT, true);
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(title);
                row.addView(text(summary, 12, MUTED, false));
                LinearLayout.LayoutParams margin = new LinearLayout.LayoutParams(MATCH, WRAP);
                margin.bottomMargin = dp(5);
                choices.addView(row, margin);
                clickable(row, recording.title() + ", " + summary, () -> {
                    if (controller == null) {
                        Toast.makeText(this, R.string.player_unavailable_toast, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Bundle arguments = new Bundle();
                    arguments.putString(RadioService.STATION_ID, station.id);
                    arguments.putString(RadioService.VIDEO_ID, recording.videoId());
                    arguments.putBoolean(RadioService.FAVOURITES_PLAYBACK, fromFavourites);
                    controller.sendCustomCommand(RadioService.PLAY_RECORDING, arguments);
                    dialog.dismiss();
                }, SURFACE, 8, LINE);
            }
        }, this::runOnUiThread);
    }

    private void selectStation(Catalog.Station station, View anchor) {
        if (catalog.excluded(station)) { offerRestore(station); return; }
        boolean fromFavourites = browsingFavourites;
        if (station == currentStation() && controller != null
                && controller.getPlayWhenReady() && controller.getPlayerError() == null) {
            if (preferences.getBoolean(RadioService.FAVOURITES_PLAYBACK, false) != fromFavourites) {
                tune(station, fromFavourites);
            }
            showNowPlaying();
            if (expanded != null) {
                View playButton = expanded.play;
                playButton.post(() -> showSourceHint(playButton));
            }
        } else {
            tune(station, fromFavourites);
            showSourceHint(anchor);
        }
    }

    private void tune(Catalog.Station station) {
        tune(station, false);
    }

    private void tune(Catalog.Station station, boolean fromFavourites) {
        if (!catalog.available(station)) return;
        pendingDirection = 0;
        if (controller == null) {
            if (unavailable) {
                Toast.makeText(this, R.string.player_unavailable_toast, Toast.LENGTH_SHORT).show();
            } else {
                pendingTune = station;
                pendingFavouriteTune = fromFavourites;
                updatePlayback();
            }
            return;
        }
        Bundle arguments = new Bundle();
        arguments.putString(RadioService.STATION_ID, station.id);
        arguments.putBoolean(RadioService.FAVOURITES_PLAYBACK, fromFavourites);
        controller.sendCustomCommand(new SessionCommand(RadioService.TUNE, Bundle.EMPTY), arguments);
    }

    private void togglePlayback(View anchor) {
        if (controller == null) {
            Catalog.Station station = currentStation();
            tune(station, preferences.getBoolean(RadioService.FAVOURITES_PLAYBACK, false));
            if (station != null) showSourceHint(anchor);
        } else if (tuneStatus() == RadioService.TUNE_SEARCHING || tuneStatus() == RadioService.TUNE_CHANGING_SOURCE
                || (controller.getPlayWhenReady() && controller.getPlayerError() == null)) {
            controller.pause();
        } else {
            controller.play();
            showSourceHint(anchor);
        }
    }

    private void step(boolean forward) {
        int direction = forward ? 1 : -1;
        if (controller != null) {
            Bundle arguments = new Bundle();
            arguments.putInt(RadioService.STEP_DIRECTION, direction);
            ShuffleScope order = shuffleScope();
            var result = controller.sendCustomCommand(RadioService.STEP_STATION, arguments);
            result.addListener(() -> {
                if (isFinishing() || isDestroyed() || order != shuffleScope()) return;
                try {
                    if (result.get().resultCode == SessionResult.RESULT_SUCCESS) return;
                    int message = !forward && order != ShuffleScope.SEQUENTIAL ? R.string.no_history
                            : order == ShuffleScope.FAVOURITES ? R.string.no_playable_favourites : R.string.no_playable;
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {
                    // The controller may disconnect while the command is in flight.
                }
            }, this::runOnUiThread);
            pendingDirection = 0;
        } else if (unavailable) {
            Toast.makeText(this, R.string.player_unavailable_toast, Toast.LENGTH_SHORT).show();
        } else {
            pendingTune = null;
            pendingDirection = direction;
            updatePlayback();
        }
    }

    private Catalog.Station currentStation() {
        if (catalog.available(pendingTune)) return pendingTune;
        MediaItem item = controller == null ? null : controller.getCurrentMediaItem();
        String stationId = item == null
                ? preferences.getString(RadioService.STATION_ID, Catalog.DEFAULT_STATION) : item.mediaId;
        Catalog.Station station = catalog.station(stationId);
        return station != null && !catalog.excluded(station) && controller != null && controller.isPlaying() ? station
                : catalog.preferredStation(stationId);
    }

    private int tuneStatus() {
        return controller == null ? 0 : controller.getSessionExtras().getInt(RadioService.TUNE_STATUS);
    }

    private void updatePlayback() {
        Catalog.Station station = currentStation();
        mini.container.setVisibility(station == null ? View.GONE : View.VISIBLE);
        if (station == null) {
            if (radioDialog != null) radioDialog.dismiss();
            for (GameCard card : visibleGameCards) card.update(null, false);
            for (Tile tile : visibleTiles) tile.update(null, false);
            return;
        }
        boolean playing = controller != null && controller.isPlaying();
        int tuneStatus = tuneStatus();
        boolean searching = tuneStatus == RadioService.TUNE_SEARCHING;
        boolean requested = searching || tuneStatus == RadioService.TUNE_CHANGING_SOURCE
                || (controller != null && controller.getPlayWhenReady() && controller.getPlayerError() == null);
        String subtitle = station.game.name;
        if (unavailable) {
            subtitle = getString(R.string.player_unavailable);
        } else if (pendingTune != null || pendingDirection != 0) {
            subtitle = getString(R.string.connecting);
        } else if (controller != null) {
            if (tuneStatus == RadioService.TUNE_EXHAUSTED) {
                subtitle = getString(R.string.tune_exhausted);
            } else if (searching && !playing) {
                subtitle = getString(R.string.tuning_in);
            } else if (tuneStatus == RadioService.TUNE_CHANGING_SOURCE) {
                subtitle = getString(R.string.trying_source);
            } else if (controller.getPlayerError() != null) {
                subtitle = getString(R.string.stream_unavailable);
            } else if (requested && controller.getPlaybackState() == Player.STATE_BUFFERING) {
                subtitle = tuneStatus == RadioService.TUNE_REBUFFERING ? getString(R.string.buffering) : getString(R.string.tuning_in);
            } else if (controller.getCurrentMediaItem() != null
                    && station.id.equals(controller.getCurrentMediaItem().mediaId)
                    && controller.getMediaMetadata().artist != null) {
                subtitle = controller.getMediaMetadata().artist.toString();
            }
        }
        mini.update(station, requested, subtitle);
        miniOpenDescription(station, subtitle);
        if (expanded != null) expanded.update(station, requested, subtitle);
        for (Tile tile : visibleTiles) tile.update(station, playing);
        for (GameCard card : visibleGameCards) card.update(station, playing);
        updateGamesBackdrop();
        updatePictures();
    }

    private void miniOpenDescription(Catalog.Station station, String subtitle) {
        LinearLayout row = (LinearLayout) mini.container.getChildAt(0);
        row.getChildAt(0).setContentDescription(getString(R.string.open_player_station, station.name, subtitle));
    }

    private void improveLogoContrast(ImageView logo, Catalog.Station station, int padding) {
        if (!station.darkLogo) return;
        int inset = dp(padding);
        logo.setPadding(inset, inset, inset, inset);
        logo.setBackground(background(0xffc5cddb, 8, 0));
    }

    private int accent(Catalog.Game game) {
        return Catalog.DEFAULT_GAME.equals(game.id) ? CORAL : game.color;
    }

    /** Extra height in dp that text of this height needs when the system font is enlarged. */
    private int growth(int textHeight) {
        return Math.max(0, Math.round(textHeight * (getResources().getConfiguration().fontScale - 1)));
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private LinearLayout vertical() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout horizontal() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private void singleLine(TextView text) {
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
    }

    private GradientDrawable background(int fill, int radius, int stroke) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(fill);
        result.setCornerRadius(dp(radius));
        if (stroke != 0) result.setStroke(dp(1), stroke);
        return result;
    }

    private GradientDrawable glassSurface(int radius, int light, int dark, int edge) {
        GradientDrawable result = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{light, dark});
        result.setCornerRadius(dp(radius));
        result.setStroke(dp(1), edge);
        return result;
    }

    private RippleDrawable withRipple(GradientDrawable surface, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x2affffff),
                surface, background(Color.WHITE, radius, 0));
    }

    private FrameLayout iconButton(RadioGraphic.Icon icon, int color, String description,
                                   Runnable action, int fill, int radius) {
        FrameLayout button = new FrameLayout(this);
        button.addView(new RadioGraphic(this, icon, color, 22), new FrameLayout.LayoutParams(MATCH, MATCH));
        clickable(button, description, action, fill, radius, 0);
        return button;
    }

    private void clickable(View view, String description, Runnable action, int fill, int radius, int stroke) {
        view.setBackground(withRipple(background(fill, radius, stroke), radius));
        view.setContentDescription(description);
        view.setFocusable(true);
        view.setOnClickListener(ignored -> action.run());
    }
}
