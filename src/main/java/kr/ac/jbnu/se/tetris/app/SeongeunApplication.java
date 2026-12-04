package kr.ac.jbnu.se.tetris.app;

import kr.ac.jbnu.se.tetris.item.ItemSpec;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.GraphicsEnvironment;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import kr.ac.jbnu.se.tetris.ai.DifficultyProfileCatalog;
import kr.ac.jbnu.se.tetris.character.CharacterCatalog;
import kr.ac.jbnu.se.tetris.character.CharacterSpec;
import kr.ac.jbnu.se.tetris.app.session.CommandOutcome;
import kr.ac.jbnu.se.tetris.app.session.MatchSession;
import kr.ac.jbnu.se.tetris.app.session.OnlineMatchSession;
import kr.ac.jbnu.se.tetris.app.session.SessionPhase;
import kr.ac.jbnu.se.tetris.app.session.SessionSnapshot;
import kr.ac.jbnu.se.tetris.app.session.SessionUpdate;
import kr.ac.jbnu.se.tetris.app.session.Subscription;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.core.GameAction;
import kr.ac.jbnu.se.tetris.core.GameState;
import kr.ac.jbnu.se.tetris.core.PlayerIntent;
import kr.ac.jbnu.se.tetris.network.ConnectionOptions;
import kr.ac.jbnu.se.tetris.network.NetworkUpdate;
import kr.ac.jbnu.se.tetris.network.RequestOutcome;
import kr.ac.jbnu.se.tetris.network.RoomState;
import kr.ac.jbnu.se.tetris.network.NetworkClient;
import kr.ac.jbnu.se.tetris.network.protocol.WebSocketNetworkClient;
import kr.ac.jbnu.se.tetris.ranking.RankedOnlineConfig;
import kr.ac.jbnu.se.tetris.auth.AuthSession;
import kr.ac.jbnu.se.tetris.auth.AuthService;
import kr.ac.jbnu.se.tetris.audio.AudioService;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.GameArt;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LeaderboardPanel;
import kr.ac.jbnu.se.tetris.story.CampaignProgress;
import kr.ac.jbnu.se.tetris.story.EncounterRun;
import kr.ac.jbnu.se.tetris.story.MonsterSpec;
import kr.ac.jbnu.se.tetris.story.StageCatalog;
import kr.ac.jbnu.se.tetris.ui.ScreenRouter;
import kr.ac.jbnu.se.tetris.ui.SessionUiBinding;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.UniversityPixelTheme;
import kr.ac.jbnu.se.tetris.ui.seongeun.model.PlayerData;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.BattlePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.CharacterShopPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LocalGamePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LocalModePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.LoginPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.MainLobbyPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.ResultPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.SettingsPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.RoomListPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.SignUpPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.StoryStageSelectPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.WaitingRoomPanel;
import kr.ac.jbnu.se.tetris.character.BackgroundSkin;

/** 성은 원본 화면과 이동 버튼에 현재 게임 세션을 붙이는 실행 조립부. */
public final class SeongeunApplication implements AutoCloseable {
    private static final String PLAYER_LABEL = "Player";
    private static final String WAITING_ROOM_BUTTON = "대기방으로";
    private static final String LOCAL_PLAY_STATUS = "로컬 플레이";
    private static final String NAVIGATE_BACK = "navigate-back";
    private static final String LOGIN_SCREEN = "LOGIN";
    private static final String SIGN_UP = "SIGN_UP";
    private static final String LOBBY_SCREEN = "LOBBY";
    private static final String STORY_STAGE = "STORY_STAGE";
    private static final String ROOM_LIST = "ROOM_LIST";
    private static final String WAITING_ROOM = "WAITING_ROOM";
    private static final String BATTLE_SCREEN = "BATTLE";
    private static final String RESULT_SCREEN = "RESULT";
    private static final String LOCAL_MODE = "LOCAL_MODE";
    private static final String LOCAL_GAME = "LOCAL_GAME";
    private static final String CHARACTER_SHOP = "CHARACTER_SHOP";
    private static final String LEADERBOARD_SCREEN = "LEADERBOARD";
    private static final String SETTINGS_SCREEN = "SETTINGS";

    static {
        // 대화상자·툴팁도 게임 화면과 같은 색으로 보이도록 화면 생성 전에 기본값을 바꾼다.
        UniversityPixelTheme.installDefaults();
    }

    private final CardLayout cards = new CardLayout();
    private final JPanel screens = new JPanel(cards);
    private final JMenuBar menu = new JMenuBar();
    private JMenuItem characterMenuItem;
    private final Random seeds;
    private final StageCatalog stages = StageCatalog.loadDefault();
    private final StoryFlow story;
    private final CharacterCatalog characters = CharacterCatalog.loadDefault();
    private final Map<String, Integer> characterPrices = new LinkedHashMap<String, Integer>();
    private final LoginPanel login = new LoginPanel();
    private final SignUpPanel signUp = new SignUpPanel();
    private final MainLobbyPanel lobby = new MainLobbyPanel();
    private final StoryStageSelectPanel storySelect = new StoryStageSelectPanel();
    private final RoomListPanel roomList = new RoomListPanel();
    private final WaitingRoomPanel waitingRoom = new WaitingRoomPanel();
    private final BattlePanel battle = new BattlePanel();
    private final ResultPanel result = new ResultPanel();
    private final LocalModePanel localMode = new LocalModePanel();
    private final LocalGamePanel localPanel = new LocalGamePanel();
    private final CharacterShopPanel characterShop = new CharacterShopPanel();
    private final LeaderboardPanel leaderboard = new LeaderboardPanel();
    private final SettingsPanel settings = new SettingsPanel();
    private final AudioService audio = new AudioService();
    private final kr.ac.jbnu.se.tetris.ui.seongeun.components.ScreenTransition transition =
            new kr.ac.jbnu.se.tetris.ui.seongeun.components.ScreenTransition();
    private final TutorialPreferenceStore tutorialPreferences;
    private final DisplayPreferenceStore displayPreferences;
    private boolean skipTutorial;
    private boolean transitionsOff;
    private String tutorialReturnScreen = LOBBY_SCREEN;
    private String loginReturnScreen = LOBBY_SCREEN;
    private enum PostLoginDestination { NONE, ONLINE_BATTLE, LEADERBOARD }
    private PostLoginDestination postLoginDestination = PostLoginDestination.NONE;
    private String accountStatus = LOCAL_PLAY_STATUS;
    private RankedOnlineConfig rankedConfig;
    private final AccountFlow accounts;
    private final LeaderboardFlow leaderboardFlow;
    private final OnlineRoomFlow online;
    private long refreshRequestId = -1;
    private String rankedSaveStatus;
    private String resultPresentedMatchId;
    private Timer resultDelay;
    private final PlayerSaveStore saveStore;
    private PlayerSaveStore.Data saveData;
    private boolean saveWritable = true;
    private boolean saveDirty;
    private final Timer localGravity;
    private JFrame frame;
    private int lastViewWidth;
    private int lastViewHeight;
    private boolean correctingWindowSize;
    private String currentScreen;
    private String lastMessage;
    private LocalGameSession localGame;
    private TutorialSession tutorial;
    private MatchSession match;
    private Subscription matchSubscription;
    private boolean storyBattle;
    private String displayedBattleMatchId;
    private boolean closed;
    private final Set<Long> itemRequests = new HashSet<Long>();

    public SeongeunApplication() { this(new Random(), PlayerSaveStore.defaultStore()); }

    SeongeunApplication(Random seeds) { this(seeds, null); }

    SeongeunApplication(Random seeds, PlayerSaveStore saveStore) {
        ScreenRouter.requireEdt();
        if (seeds == null) throw new IllegalArgumentException("Seed generator is required");
        this.seeds = seeds;
        this.saveStore = saveStore;
        this.story = new StoryFlow(stages, lobby, storySelect, battle, new StoryFlow.SaveHost() {
            @Override public PlayerSaveStore.Data currentSave() { return saveData; }
            @Override public boolean commitSave(PlayerSaveStore.Data next) { return SeongeunApplication.this.commitSave(next); }
        });
        this.tutorialPreferences = saveStore == null ? null : TutorialPreferenceStore.defaultStore();
        this.displayPreferences = saveStore == null ? null : DisplayPreferenceStore.defaultStore();
        if (tutorialPreferences != null) {
            try { skipTutorial = tutorialPreferences.loadSkip(); }
            catch (IOException ignored) { skipTutorial = false; }
        }
        if (displayPreferences != null) {
            try { transitionsOff = displayPreferences.loadTransitionsOff(); }
            catch (IOException ignored) { transitionsOff = false; }
        }
        AuthService authService = null;
        try {
            rankedConfig = RankedOnlineConfig.load();
            if (rankedConfig != null) authService = rankedConfig.createAuthService();
        } catch (IOException invalid) { lastMessage = "온라인 설정을 읽지 못했습니다. 로컬 플레이는 가능합니다."; }
        login.setOnlineAvailable(authService != null);
        accounts = new AccountFlow(authService, login, signUp, createAccountHost());
        leaderboardFlow = new LeaderboardFlow(accounts, rankedConfig, leaderboard, new LeaderboardFlow.Host() {
            @Override public boolean isClosed() { return closed; }
            @Override public boolean isShowingLeaderboard() { return LEADERBOARD_SCREEN.equals(currentScreen); }
        });
        online = new OnlineRoomFlow(roomList, waitingRoom, createOnlineHost());
        battle.setAudio(audio);
        characterPrices.put("student", 0);
        characterPrices.put("attacker", 100);
        characterPrices.put("defender", 100);
        characterPrices.put("utility", 120);
        try {
            saveData = saveStore == null ? PlayerSaveStore.Data.initial() : saveStore.load();
            story.restoreCompletedEncounterIds(saveData.getCleared());
        } catch (IOException | IllegalArgumentException invalid) {
            saveData = PlayerSaveStore.Data.initial();
            saveWritable = false;
            lastMessage = "로컬 저장 데이터를 읽지 못해 임시 진행으로 시작합니다: " + invalid.getMessage();
        }
        localGravity = new Timer(400, event -> advanceGravity());
        localGravity.setCoalesce(true);
        addScreens();
        applyBackgroundSkin();
        bindActions();
        setAccountStatus(accountStatus);
        buildMenu();
        UniversityPixelTheme.apply(screens);
        screens.getInputMap(javax.swing.JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), NAVIGATE_BACK);
        screens.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), NAVIGATE_BACK);
        screens.getActionMap().put(NAVIGATE_BACK, new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { navigateBack(); }
        });
        show(LOBBY_SCREEN);
    }

    private AccountFlow.Host createAccountHost() {
        return new AccountFlow.Host() {
            @Override public boolean isClosed() { return closed; }
            @Override public String currentScreen() { return currentScreen; }
            @Override public void closeOnlineSession() {
                if (online.isWebSocket()) closeSession();
            }
            @Override public void clearLeaderboard() { leaderboardFlow.clearForIdentityChange(); }
            @Override public void accountStatus(String status) { setAccountStatus(status); }
            @Override public void updateAccountStatusUi() {
                settings.setAccountStatus(accountStatus, accounts.session() != null,
                        accounts.available(), accounts.busy());
            }
            @Override public void afterLogin() { resumeAfterLogin(); }
            @Override public void showLogin() { show(LOGIN_SCREEN); }
            @Override public void afterSignOut() {
                String destination = SETTINGS_SCREEN.equals(currentScreen) ? SETTINGS_SCREEN : LOBBY_SCREEN;
                showDestination(destination);
            }
            @Override public void message(String text) { SeongeunApplication.this.message(text); }
            @Override public void afterRefresh(AuthSession session) { onAccountRefreshed(session); }
            @Override public void refreshFailed(boolean expired) { reportRefreshFailure(expired); }
        };
    }

    private OnlineRoomFlow.Host createOnlineHost() {
        return new OnlineRoomFlow.Host() {
            @Override public boolean isClosed() { return closed; }
            @Override public MatchSession currentMatch() { return match; }
            @Override public void closeSession() { SeongeunApplication.this.closeSession(); }
            @Override public void installOnlineMatch(NetworkClient client) {
                installMatch(new OnlineMatchSession(newRunId(), client));
            }
            @Override public OnlineRoomFlow.Screen currentScreen() {
                if (ROOM_LIST.equals(currentScreen)) return OnlineRoomFlow.Screen.ROOM_LIST;
                if (WAITING_ROOM.equals(currentScreen)) return OnlineRoomFlow.Screen.WAITING_ROOM;
                if (BATTLE_SCREEN.equals(currentScreen)) return OnlineRoomFlow.Screen.BATTLE;
                return OnlineRoomFlow.Screen.OTHER;
            }
            @Override public void showScreen(OnlineRoomFlow.Screen screen) {
                if (screen == OnlineRoomFlow.Screen.ROOM_LIST) show(ROOM_LIST);
                else if (screen == OnlineRoomFlow.Screen.WAITING_ROOM) show(WAITING_ROOM);
                else throw new IllegalArgumentException("Only online room screens can be shown");
            }
            @Override public void onApprovedMatch() {
                rankedSaveStatus = "SAVE_PENDING";
                result.setRankedStatus(online.isWebSocket() ? rankStatusText(rankedSaveStatus) : "");
            }
            @Override public void onRankedSaveStatus(NetworkUpdate update) {
                SeongeunApplication.this.onRankedSaveStatus(update);
            }
            @Override public void onRequestOutcome(RequestOutcome outcome) {
                SeongeunApplication.this.onRequestOutcome(outcome);
            }
            @Override public void onAuthInvalid() { accounts.expireNetworkSession(); }
            @Override public void battleFeedback(String text) { battle.setFeedback(text); }
            @Override public void message(String text) { SeongeunApplication.this.message(text); }
        };
    }

    private void addScreens() {
        screens.add(login, LOGIN_SCREEN);
        screens.add(signUp, SIGN_UP);
        screens.add(lobby, LOBBY_SCREEN);
        screens.add(storySelect, STORY_STAGE);
        screens.add(roomList, ROOM_LIST);
        screens.add(waitingRoom, WAITING_ROOM);
        JScrollPane battleScroll = new JScrollPane(battle);
        battleScroll.setBorder(null);
        battleScroll.getVerticalScrollBar().setUnitIncrement(16);
        screens.add(battleScroll, BATTLE_SCREEN);
        screens.add(result, RESULT_SCREEN);
        screens.add(localMode, LOCAL_MODE);
        screens.add(localPanel, LOCAL_GAME);
        screens.add(characterShop, CHARACTER_SHOP);
        screens.add(leaderboard, LEADERBOARD_SCREEN);
        screens.add(settings, SETTINGS_SCREEN);
    }

    private void bindActions() {
        // 원본의 로그인 버튼은 계정 확인 기능이 아니라 로컬 로비 진입이었다.
        login.setLoginAction(event -> enterLocalLobby());
        login.setBackAction(event -> cancelLogin());
        login.setOnlineLoginAction(event -> accounts.login());
        login.setSignUpAction(event -> show(SIGN_UP));
        signUp.setBackAction(event -> cancelSignUp());
        signUp.setRegisterAction(event -> accounts.register());
        lobby.setStoryAction(event -> showStories());
        lobby.setOnlineBattleAction(event -> openOnline());
        lobby.setLocalModeAction(event -> show(LOCAL_MODE));
        lobby.setCharacterAction(event -> showCharacters());
        lobby.setTutorialAction(event -> startTutorial(LOBBY_SCREEN));
        lobby.setServerAction(event -> showLeaderboard());
        lobby.setSettingsAction(event -> showSettings());
        settings.setAccountAction(event -> toggleAccount());
        settings.setBackAction(event -> show(LOBBY_SCREEN));
        settings.setTutorialAction(event -> startTutorial(SETTINGS_SCREEN));
        settings.setBgmMuteAction(audio::setBgmMuted);
        settings.setSfxMuteAction(audio::setMuted);
        settings.setBgmVolumeAction(audio::setBgmVolume);
        settings.setSfxVolumeAction(audio::setVolume);
        settings.setSkipTutorialAction(this::saveSkipTutorial);
        settings.setReduceTransitionsAction(this::saveTransitionsOff);
        leaderboard.setBackAction(event -> show(LOBBY_SCREEN));
        leaderboard.setReloadAction(event -> leaderboardFlow.load());
        characterShop.setBackAction(event -> show(LOBBY_SCREEN));
        characterShop.setSelectionAction(this::selectCharacter);
        characterShop.setSkinSelectionAction(this::selectBackgroundSkin);
        storySelect.setBackAction(event -> show(LOBBY_SCREEN));
        bindStageActions();
        roomList.setBackAction(event -> leaveOnlineLobby());
        online.prepareOpen();
        roomList.setCreateRoomAction(event -> createRoom());
        roomList.setJoinByIdAction(event -> promptJoin());
        roomList.setRetryAction(event -> retryOnlineConnection());
        waitingRoom.setBackAction(event -> online.leaveRoom());
        waitingRoom.setReadyAction(event -> online.toggleReady());
        battle.setResultAction(event -> showBattleResult());
        result.setReturnAction(event -> returnFromResult());
        result.setLobbyAction(event -> { closeSession(); show(LOBBY_SCREEN); });
        result.setNextAction(event -> startNextStory());
        result.setRetryAction(event -> retryStory());
        localMode.setBackAction(event -> show(LOBBY_SCREEN));
        localMode.setInfiniteAction(event -> startLocal(LocalGameSession.Mode.INFINITE));
        localMode.setSprintAction(event -> startLocal(LocalGameSession.Mode.SPRINT));
        localMode.setTutorialAction(event -> startTutorial(LOCAL_MODE));
        localPanel.setBackAction(event -> backFromGame());
        localPanel.getPlayerBoard().setInputHandlers(this::submit, this::togglePause);
        battle.getPlayerBoard().setInputHandlers(this::submit, this::togglePause);
        battle.getPlayerBoard().setItemHandler(this::useItem);
        battle.setItemAction(this::useItem);
        battle.setBackAction(event -> backFromGame());
    }

    // 원본의 로그인 버튼은 계정 확인 기능이 아니라 로컬 로비 진입이었다.
    private void enterLocalLobby() {
        clearSecrets(login);
        postLoginDestination = PostLoginDestination.NONE;
        loginReturnScreen = LOBBY_SCREEN;
        show(LOBBY_SCREEN);
        if (LOBBY_SCREEN.equals(currentScreen) && !skipTutorial && frame != null && frame.isShowing())
            SwingUtilities.invokeLater(() -> {
                if (!closed && LOBBY_SCREEN.equals(currentScreen) && !skipTutorial)
                    startTutorial(LOBBY_SCREEN);
            });
    }

    private void toggleAccount() {
        if (accounts.session() == null) openLogin(SETTINGS_SCREEN, PostLoginDestination.NONE);
        else signOutOnline();
    }

    private void bindStageActions() {
        for (int index = 0; index < stages.getStages().size(); index++) {
            final int stageIndex = index;
            for (MonsterSpec monster : stages.getStages().get(index).getEncounters()) {
                final String selected = monster.getId();
                storySelect.setStageAction(selected, event -> startStory(stageIndex, selected));
            }
        }
    }

    private void showBattleResult() {
        if (match != null && match.getSnapshot().getPhase() == SessionPhase.FINISHED) renderMatch();
        else message("전투가 끝나면 실제 결과가 자동으로 표시됩니다.");
    }

    private void buildMenu() {
        // 원본 화면에 없던 기능은 패널 좌표와 기존 버튼을 바꾸지 않고 메뉴로 연다.
        JMenu functions = new JMenu("기능");
        addMenuItem(functions, "튜토리얼", this::startTutorial);
        addMenuItem(functions, "HOLD", () -> submit(GameAction.Type.HOLD));
        addMenuItem(functions, "현재 게임 안내", this::showGameInformation);
        addMenuItem(functions, "일시정지 / 계속", this::togglePause);
        addMenuItem(functions, "대전 포기", this::forfeit);
        characterMenuItem = new JMenuItem("캐릭터 / 상점");
        characterMenuItem.addActionListener(event -> showCharacters());
        characterMenuItem.setEnabled(false);
        functions.add(characterMenuItem);
        menu.add(functions);
        JMenu onlineMenu = new JMenu("온라인");
        addMenuItem(onlineMenu, "방 번호로 입장...", this::promptJoin);
        addMenuItem(onlineMenu, "방 번호 보기", this.online::showRoomId);
        addMenuItem(onlineMenu, "온라인 PvP 랭킹", this::showLeaderboard);
        menu.add(onlineMenu);
        JMenu sound = new JMenu("소리");
        javax.swing.JCheckBoxMenuItem mute = new javax.swing.JCheckBoxMenuItem("효과음 끄기", audio.isMuted());
        mute.addActionListener(event -> audio.setMuted(mute.isSelected())); sound.add(mute);
        addMenuItem(sound, "효과음 음량...", () -> {
            javax.swing.JSlider volume = new javax.swing.JSlider(0, 100, Math.round(audio.getVolume() * 100));
            volume.setMajorTickSpacing(25); volume.setPaintTicks(true); volume.setPaintLabels(true);
            volume.addChangeListener(event -> audio.setVolume(volume.getValue() / 100f));
            withLocalGamePaused(() -> JOptionPane.showMessageDialog(frame, volume, "효과음 음량", JOptionPane.PLAIN_MESSAGE));
        });
        menu.add(sound);
    }

    private void addMenuItem(JMenu parent, String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(event -> action.run());
        parent.add(item);
    }

    private void show(String id) {
        ScreenRouter.requireEdt();
        if (closed) return;
        if (!id.equals(currentScreen)) audio.play(AudioService.Event.BUTTON);
        if (LOBBY_SCREEN.equals(id)) story.updateLobby();
        if (!transitionsOff && !id.equals(currentScreen) && frame != null && frame.isShowing())
            transition.play(transitionColor(id));
        cards.show(screens, id);
        currentScreen = id;
        characterMenuItem.setEnabled(LOBBY_SCREEN.equals(id) || CHARACTER_SHOP.equals(id));
        if (LOCAL_GAME.equals(id)) SwingUtilities.invokeLater(() -> localPanel.getPlayerBoard().requestFocusInWindow());
        if (BATTLE_SCREEN.equals(id)) SwingUtilities.invokeLater(() -> battle.getPlayerBoard().requestFocusInWindow());
    }

    private static Color transitionColor(String screen) {
        if (BATTLE_SCREEN.equals(screen)) return UniversityPixelTheme.CORAL;
        if (LOBBY_SCREEN.equals(screen) || STORY_STAGE.equals(screen)) return UniversityPixelTheme.GOLD;
        return UniversityPixelTheme.MINT;
    }

    private void showStories() {
        story.updateStageSelection();
        show(STORY_STAGE);
    }

    private void showSettings() {
        settings.update(audio.isBgmMuted(), audio.getBgmVolume(), audio.isMuted(),
                audio.getVolume(), skipTutorial, transitionsOff);
        settings.setAccountStatus(accountStatus, accounts.session() != null, accounts.available(), accounts.busy());
        show(SETTINGS_SCREEN);
    }

    private void showDestination(String destination) {
        if (SETTINGS_SCREEN.equals(destination)) showSettings();
        else show(destination);
    }

    /** 로그인을 요구한 기능을 기억해 인증 후 메뉴를 다시 찾지 않게 한다. */
    private void openLogin(String returnScreen, PostLoginDestination destination) {
        loginReturnScreen = returnScreen;
        postLoginDestination = destination;
        login.setOnlineOnly(true);
        login.setBackLabel(SETTINGS_SCREEN.equals(returnScreen) ? "설정으로" : "취소");
        login.clearPassword();
        login.setStatus("");
        show(LOGIN_SCREEN);
        SwingUtilities.invokeLater(login::focusUsername);
    }

    private void cancelLogin() {
        accounts.cancelPending();
        clearSecrets(login);
        postLoginDestination = PostLoginDestination.NONE;
        String destination = loginReturnScreen;
        loginReturnScreen = LOBBY_SCREEN;
        showDestination(destination);
    }

    private void cancelSignUp() {
        accounts.cancelPending();
        clearSecrets(signUp);
        show(LOGIN_SCREEN);
        SwingUtilities.invokeLater(login::focusUsername);
    }

    private void resumeAfterLogin() {
        PostLoginDestination destination = postLoginDestination;
        postLoginDestination = PostLoginDestination.NONE;
        String fallback = loginReturnScreen;
        loginReturnScreen = LOBBY_SCREEN;
        if (!LOGIN_SCREEN.equals(currentScreen) && !SIGN_UP.equals(currentScreen)) return;
        if (destination == PostLoginDestination.ONLINE_BATTLE) openOnline();
        else if (destination == PostLoginDestination.LEADERBOARD) showLeaderboard();
        else if (SETTINGS_SCREEN.equals(fallback)) showSettings();
        else show(LOBBY_SCREEN);
    }

    private void setAccountStatus(String status) {
        accountStatus = status;
        lobby.setAccountStatus(status);
        settings.setAccountStatus(status, accounts.session() != null, accounts.available(), accounts.busy());
    }

    private void saveSkipTutorial(boolean skip) {
        skipTutorial = skip;
        if (tutorialPreferences == null) return;
        try { tutorialPreferences.saveSkip(skip); }
        catch (IOException failed) { lastMessage = "튜토리얼 설정을 저장하지 못했습니다."; }
    }

    private void saveTransitionsOff(boolean off) {
        transitionsOff = off;
        if (off) transition.stop();
        if (displayPreferences == null) return;
        try { displayPreferences.saveTransitionsOff(off); }
        catch (IOException failed) { lastMessage = "화면 설정을 저장하지 못했습니다."; }
    }

    private void showCharacters() {
        if (!LOBBY_SCREEN.equals(currentScreen) && !CHARACTER_SHOP.equals(currentScreen)) return;
        characterShop.setData(saveData.getCoins(), saveData.getOwned(),
                saveData.getSelected(), characterPrices);
        characterShop.setSkinData(saveData.getCoins(), saveData.getOwnedBackgroundSkins(),
                saveData.getEquippedBackgroundSkin());
        show(CHARACTER_SHOP);
    }

    private void selectCharacter(String id) {
        try {
            PlayerSaveStore.Data next = saveData.getOwned().contains(id)
                    ? saveData.withSelected(id)
                    : saveData.withCharacter(id, characterPrices.get(id));
            if (commitSave(next)) {
                showCharacters();
                message("선택한 캐릭터: " + selectedCharacter().getName());
            }
        } catch (IllegalArgumentException invalid) { message("캐릭터 구매 조건을 확인하세요."); }
    }

    private void applyBackgroundSkin() {
        BackgroundSkin selected = BackgroundSkin.fromId(saveData.getEquippedBackgroundSkin());
        lobby.setBackgroundSkin(selected);
        battle.setBackgroundSkin(selected);
        storySelect.setBackgroundSkin(selected);
    }

    private void selectBackgroundSkin(BackgroundSkin skin) {
        if (skin == null) return;
        try {
            if (skin == BackgroundSkin.WINTER &&
                    !kr.ac.jbnu.se.tetris.ui.seongeun.components.BackgroundSkinAssets.isWinterPackReady()) {
                message("겨울 배경 이미지 4개가 모두 설치되어 있는지 확인하세요.");
                return;
            }
            PlayerSaveStore.Data next = saveData.getOwnedBackgroundSkins().contains(skin.getId())
                    ? saveData.withEquippedBackgroundSkin(skin.getId())
                    : saveData.withPurchasedBackgroundSkin(skin.getId());
            if (commitSave(next)) {
                applyBackgroundSkin();
                showCharacters();
                message(skin.getDisplayName() + " 장착 완료");
            }
        } catch (IllegalArgumentException invalid) {
            message("배경 스킨 구매 조건을 확인하세요.");
        }
    }

    private CharacterSpec selectedCharacter() {
        for (CharacterSpec character : characters.all())
            if (character.getId().equals(saveData.getSelected())) return character;
        return characters.basic();
    }

    boolean commitSave(PlayerSaveStore.Data next) {
        saveData = next;
        if (saveStore != null && !saveWritable) {
            saveDirty = true;
            return true;
        }
        try {
            if (saveStore != null) saveStore.save(next);
            saveDirty = false;
            return true;
        } catch (IOException failed) {
            saveDirty = true;
            message("진행은 현재 실행 중에 보관 중입니다. 저장 실패: " + failed.getMessage()
                    + "\n다음 변경 때 모든 진행을 다시 저장합니다.");
            return true;
        }
    }

    private void startStory(int stageIndex, String encounterId) {
        ScreenRouter.requireEdt();
        if (closed || stageIndex >= stages.getStages().size()) return;
        String stageId = stages.getStages().get(stageIndex).getId();
        if (!story.isUnlocked(stageId, encounterId)) {
            message("아직 잠긴 전투입니다.");
            return;
        }
        closeSession();
        EncounterRun run = story.startEncounter(stageId, encounterId, newRunId());
        MonsterSpec spec = run.getMonster();
        kr.ac.jbnu.se.tetris.ai.DifficultyProfile difficulty = DifficultyProfileCatalog.forEncounter(spec);
        MonsterSession engine = new MonsterSession(seeds.nextLong(), spec.getName(),
                difficulty, selectedCharacter(),
                run.getRunId(), run.getLocalParticipantId(), run.getMonsterParticipantId());
        storyBattle = true;
        battle.setEncounter(stageId, difficulty.getLevel(), spec.getTier(), GameArt.keyForLevel(difficulty.getLevel()));
        installMatch(new LocalMatchSession(engine));
        result.setReturnButtonText("Story로");
        show(BATTLE_SCREEN);
        ((LocalMatchSession) match).startClock();
        renderMatch();
        story.showEncounterCue(run);
    }

    private void startLocal(LocalGameSession.Mode mode) {
        ScreenRouter.requireEdt();
        closeSession();
        localGame = new LocalGameSession(mode, seeds.nextLong());
        localPanel.startMode(mode == LocalGameSession.Mode.INFINITE ? "Infinite" : "Sprint");
        show(LOCAL_GAME);
        renderLocal();
    }

    private void startTutorial() { startTutorial(SETTINGS_SCREEN); }

    private void startTutorial(String returnScreen) {
        ScreenRouter.requireEdt();
        closeSession();
        tutorialReturnScreen = returnScreen;
        tutorial = new TutorialSession(seeds.nextLong());
        localPanel.startMode("Tutorial");
        show(LOCAL_GAME);
        renderLocal();
    }

    void submit(GameAction.Type action) {
        ScreenRouter.requireEdt();
        if (closed || (!LOCAL_GAME.equals(currentScreen) && !BATTLE_SCREEN.equals(currentScreen))) return;
        PlaySession local = localGame != null && !localGame.isFinished() ? localGame : tutorial;
        if (local != null) {
            GameState before = local.getPlayerState(); local.submit(action);
            localInputEffects(action, before, local.getPlayerState()); renderLocal();
        } else if (match != null && match.getSnapshot().getCapabilities().canSubmit()) {
            match.submit(new PlayerIntent(action));
        }
    }

    private void localInputEffects(GameAction.Type action, GameState before, GameState after) {
        if (before == null || after.getVersion() <= before.getVersion()) return;
        if (action == GameAction.Type.HARD_DROP && before.getActivePiece() != null) {
            localPanel.getPlayerBoard().showPlacement(before.getActivePiece(), before.getPieceX(), before.getGhostY());
            audio.play(AudioService.Event.DROP);
        } else if (action == GameAction.Type.ROTATE_LEFT || action == GameAction.Type.ROTATE_RIGHT)
            audio.play(AudioService.Event.ROTATE);
        else if (action == GameAction.Type.MOVE_LEFT || action == GameAction.Type.MOVE_RIGHT) audio.play(AudioService.Event.MOVE);
    }

    private void advanceGravity() {
        ScreenRouter.requireEdt();
        if (closed || !LOCAL_GAME.equals(currentScreen)) return;
        PlaySession local = currentLocalSession();
        if (local != null && !local.isPaused()) { local.tick(); renderLocal(); }
    }

    private void renderLocal() {
        GameState state = currentLocalState();
        if (state == null) return;
        GameState previous = localPanel.getPlayerBoard().getGameState();
        localPanel.setState(state);
        if (tutorial != null)
            localPanel.setTutorialInstruction(tutorial.getStep(), tutorial.getInstruction());
        if (previous != null && state.getLinesCleared() > previous.getLinesCleared()) audio.play(AudioService.Event.LINE_CLEAR);
        boolean finished = localGame != null ? localGame.isFinished() : tutorial.isFinished();
        if (finished) {
            localGravity.stop();
            if (localGame != null) {
                if (localGame.isCompleted()) localPanel.setCompleted(true);
                return;
            }
            showTutorialResult(state);
        } else if (state.getStatus() == GameState.Status.PAUSED) localGravity.stop();
        else localGravity.start();
    }

    private GameState currentLocalState() {
        PlaySession local = currentLocalSession();
        return local == null ? null : local.getPlayerState();
    }

    private PlaySession currentLocalSession() {
        return localGame != null ? localGame : tutorial;
    }

    /** 튜토리얼을 마치면 다음부터 자동 안내를 건너뛰고 결과 화면을 보여 준다. */
    private void showTutorialResult(GameState state) {
        if (tutorial.isCompleted()) saveSkipTutorial(true);
        result.setResultDetails(tutorial.isCompleted() ? "COMPLETE" : "GAME OVER", PLAYER_LABEL,
                Integer.toString(state.getLinesCleared()), "—", "—", "—");
        result.setReturnButtonText(tutorialReturnScreen.equals(SETTINGS_SCREEN) ? "설정으로" : "로비로");
        result.setRankedStatus(""); result.setStoryActions(false, false, "");
        result.setStoryDialogue(Collections.emptyList());
        show(RESULT_SCREEN);
    }

    private void installMatch(MatchSession session) {
        match = session;
        matchSubscription = SessionUiBinding.bind(session, update -> onMatchUpdate(session, update));
    }

    private void onMatchUpdate(MatchSession session, SessionUpdate update) {
        if (closed || session != match) return;
        if (session instanceof OnlineMatchSession) online.applyApprovedSnapshot(update.getSnapshot());
        if (storyBattle && session instanceof LocalMatchSession) {
            story.recordResult((LocalMatchSession) session, update.getSnapshot().getMatchId());
        }
        CommandOutcome outcome = update.getOutcome();
        online.onMatchOutcome(outcome, update.getSnapshot().getPhase());
        if (outcome != null && itemRequests.remove(outcome.getRequestId()) && !outcome.isAccepted())
            battle.setFeedback("아이템 사용 불가 · " + outcome.getReasonCode());
        renderMatch();
        battle.applyEvents(update.getEvents(), update.getSnapshot().getLocalParticipantId());
        if (storyBattle) {
            story.showStoryDialogues(update.getSnapshot(), update.getEvents());
            story.showHpDialogue(update.getSnapshot());
        }
    }

    private void renderMatch() {
        if (match == null) return;
        SessionSnapshot snapshot = match.getSnapshot();
        if (snapshot.getPhase() == SessionPhase.FAILED) {
            renderFailedMatch();
            return;
        }
        BattleState state = snapshot.getBattleState();
        if (state == null) return;
        battle.setMode(match instanceof OnlineMatchSession);
        if (!snapshot.getMatchId().equals(displayedBattleMatchId)) introducePlayers(snapshot, state);
        battle.setState(state, snapshot.getLocalParticipantId());
        if (snapshot.getPhase() == SessionPhase.FINISHED) renderFinishedMatch(snapshot, state);
        else if (match instanceof OnlineMatchSession) show(BATTLE_SCREEN);
    }

    private void renderFailedMatch() {
        if (match instanceof OnlineMatchSession && displayedBattleMatchId == null) {
            show(ROOM_LIST);
            return;
        }
        result.setResultDetails("CONNECTION LOST", PLAYER_LABEL, "—", "—", "—", "—");
        result.setReturnButtonText(WAITING_ROOM_BUTTON);
        result.setStoryDialogue(Collections.emptyList());
        show(RESULT_SCREEN);
    }

    /** 새 경기를 처음 그릴 때만 양쪽 이름을 전투 화면에 넣는다. */
    private void introducePlayers(SessionSnapshot snapshot, BattleState state) {
        String localId = snapshot.getLocalParticipantId();
        String opponentId = opponentOf(state, localId);
        if (opponentId != null) {
            battle.setPlayers(new PlayerData(state.getParticipant(localId).getName(), 0, "—", false),
                    new PlayerData(state.getParticipant(opponentId).getName(), 0, "—", false));
        }
        displayedBattleMatchId = snapshot.getMatchId();
    }

    /** 참가자 중 주어진 ID가 아닌 첫 번째 참가자. 혼자 남은 전투면 null이다. */
    private static String opponentOf(BattleState state, String participantId) {
        for (String id : state.getParticipants().keySet()) {
            if (!id.equals(participantId)) return id;
        }
        return null;
    }

    private void renderFinishedMatch(SessionSnapshot snapshot, BattleState state) {
        if (match instanceof OnlineMatchSession && online.resultReturned()) {
            show(WAITING_ROOM);
            return;
        }
        boolean won = snapshot.getLocalParticipantId().equals(state.getWinnerId());
        fillMatchResult(snapshot, state, won);
        if (!snapshot.getMatchId().equals(resultPresentedMatchId)) presentResult(snapshot, state, won);
    }

    private void fillMatchResult(SessionSnapshot snapshot, BattleState state, boolean won) {
        kr.ac.jbnu.se.tetris.battle.ParticipantState local =
                state.getParticipant(snapshot.getLocalParticipantId());
        int lines = local.getGameState().getLinesCleared();
        String outcome = matchOutcome(state.getWinnerId(), won);
        String reward = storyBattle && won ? Integer.toString(story.earnedReward()) : "0";
        result.setResultDetails(outcome, local.getName(), Integer.toString(lines),
                Integer.toString(local.getMaxCombo()), Integer.toString(local.getTotalDamage()), reward);
        result.setReturnButtonText(storyBattle ? "Story로" : WAITING_ROOM_BUTTON);
        result.setRankedStatus(match instanceof OnlineMatchSession && online.isWebSocket()
                ? rankStatusText(rankedSaveStatus) : "");
        EncounterRun active = storyBattle ? story.activeRun() : null;
        int storyLevel = active == null ? 0 : DifficultyProfileCatalog.forEncounter(active.getMonster()).getLevel();
        result.setStoryActions(storyBattle, won && storyLevel < 9, won ? storyBadge(storyLevel) : "");
        result.setStoryDialogue(storyBattle ? story.resultDialogue() : Collections.emptyList());
    }

    private static String matchOutcome(String winnerId, boolean won) {
        if (winnerId == null) return "DRAW";
        return won ? "VICTORY" : "DEFEAT";
    }

    /** 각 단계의 마지막 전투(3·6·9단계)를 이겼을 때 받는 증서 문구 */
    private static String storyBadge(int storyLevel) {
        switch (storyLevel) {
            case 3: return "교양 이수증 획득!";
            case 6: return "캡스톤 통과 · 졸업장 획득!";
            case 9: return "취업 성공 · 사원증 획득!";
            default: return "";
        }
    }

    /** 결과 연출은 경기마다 한 번만 하고, 기권이 아니면 종료 연출 뒤 결과 화면으로 넘긴다. */
    private void presentResult(SessionSnapshot snapshot, BattleState state, boolean won) {
        resultPresentedMatchId = snapshot.getMatchId();
        audio.play(won ? AudioService.Event.VICTORY : AudioService.Event.DEFEAT);
        battle.finish(won);
        if ("FORFEIT".equals(state.getReason())) {
            show(RESULT_SCREEN);
            return;
        }
        final String finishedMatch = snapshot.getMatchId();
        resultDelay = new Timer(850, event -> {
            if (match != null && finishedMatch.equals(match.getSnapshot().getMatchId())
                    && BATTLE_SCREEN.equals(currentScreen)) show(RESULT_SCREEN);
        });
        resultDelay.setRepeats(false); resultDelay.start();
    }

    private void togglePause() {
        ScreenRouter.requireEdt();
        PlaySession local = currentLocalSession();
        if (local != null && LOCAL_GAME.equals(currentScreen)) {
            if (local.isPaused()) local.resume(); else local.pause();
            renderLocal();
        } else if (match != null && BATTLE_SCREEN.equals(currentScreen)
                && match.getSnapshot().getCapabilities().canPause()) {
            match.requestPause(match.getSnapshot().getPhase() != SessionPhase.PAUSED);
        } else if (match != null && BATTLE_SCREEN.equals(currentScreen)) {
            battle.setFeedback("온라인 대전은 일시정지를 지원하지 않습니다.");
        }
    }

    private void useItem(int slot) {
        ScreenRouter.requireEdt();
        if (match == null || !BATTLE_SCREEN.equals(currentScreen)
                || !match.getSnapshot().getCapabilities().canUseItems()) return;
        SessionSnapshot snapshot = match.getSnapshot();
        BattleState state = snapshot.getBattleState();
        if (state == null) return;
        kr.ac.jbnu.se.tetris.battle.ParticipantState participant =
                state.getParticipant(snapshot.getLocalParticipantId());
        if (participant == null || slot < 0 || slot >= participant.getItems().size()) return;
        String item = participant.getItems().get(slot);
        if (item == null) return;
        if (participant.getItems().indexOf(item) != slot) {
            battle.setFeedback("같은 아이템은 앞 슬롯부터 사용합니다.");
            return;
        }
        // 자동 사용 아이템 여부는 공통 아이템 규칙에서 판단한다.
        if (ItemSpec.isAutomatic(item)) {
            battle.setFeedback("이 아이템은 조건이 맞으면 자동으로 사용됩니다.");
            return;
        }
        String target = participant.getId();
        // 아이템의 사용 대상은 공통 아이템 규칙에서 결정한다.
        if (ItemSpec.targetOf(item) == ItemSpec.Target.OPPONENT) {
            String opponent = opponentOf(state, target);
            if (opponent != null) {
                target = opponent;
            }
        }
        long requestId = match.submit(new PlayerIntent(GameAction.Type.USE_ITEM,
                new GameAction.ItemUse(item, target)));
        itemRequests.add(requestId);
    }

    private void forfeit() {
        ScreenRouter.requireEdt();
        if (match != null && BATTLE_SCREEN.equals(currentScreen) && match.getSnapshot().getCapabilities().canLeave()) {
            match.leave();
        }
    }

    private void navigateBack() {
        if (LOGIN_SCREEN.equals(currentScreen)) cancelLogin();
        else if (SIGN_UP.equals(currentScreen)) cancelSignUp();
        else if (BATTLE_SCREEN.equals(currentScreen) || LOCAL_GAME.equals(currentScreen)) backFromGame();
        else if (RESULT_SCREEN.equals(currentScreen)) returnFromResult();
        else if (WAITING_ROOM.equals(currentScreen)) online.leaveRoom();
        else if (ROOM_LIST.equals(currentScreen)) leaveOnlineLobby();
        else if (SETTINGS_SCREEN.equals(currentScreen) || LEADERBOARD_SCREEN.equals(currentScreen)
                || STORY_STAGE.equals(currentScreen) || LOCAL_MODE.equals(currentScreen)
                || CHARACTER_SHOP.equals(currentScreen)) show(LOBBY_SCREEN);
    }

    private void leaveOnlineLobby() {
        closeSession();
        show(LOBBY_SCREEN);
    }

    private void backFromGame() {
        ScreenRouter.requireEdt();
        if (closed) return;
        if (LOCAL_GAME.equals(currentScreen)) {
            String destination = tutorial != null ? tutorialReturnScreen : LOCAL_MODE;
            closeSession();
            showDestination(destination);
        } else if (BATTLE_SCREEN.equals(currentScreen)) {
            boolean returnToStory = storyBattle;
            if (match != null && match.getSnapshot().getCapabilities().canLeave()) match.leave();
            closeSession();
            if (returnToStory) showStories(); else show(LOBBY_SCREEN);
        }
    }

    private void showGameInformation() {
        if (tutorial != null) message(tutorial.getInstruction());
        else if (localGame != null) message(localGame.getInstruction());
        else if (match != null && match.getSnapshot().getBattleState() != null) {
            BattleState state = match.getSnapshot().getBattleState();
            String localId = match.getSnapshot().getLocalParticipantId();
            GameState local = state.getParticipant(localId).getGameState();
            message("지운 줄: " + local.getLinesCleared() + " · HOLD: " + local.getHoldPiece()
                    + " · 다음: " + local.getNextPieces());
        } else message("진행 중인 게임이 없습니다.");
    }

    private void returnFromResult() {
        if (storyBattle) {
            closeSession();
            showStories();
        } else if (tutorial != null) {
            String destination = tutorialReturnScreen;
            closeSession();
            showDestination(destination);
        } else if (match instanceof OnlineMatchSession) {
            if (match.getSnapshot().getPhase() == SessionPhase.FAILED) {
                closeSession();
                show(ROOM_LIST);
                return;
            }
            online.returnFromResult();
        } else {
            closeSession();
            show(LOCAL_MODE);
        }
    }

    private void retryStory() {
        EncounterRun run = story.activeRun();
        if (!storyBattle || run == null) return;
        int stageIndex = stages.getStages().indexOf(stages.getStage(run.getStageId()));
        if (stageIndex >= 0) startStory(stageIndex, run.getEncounterId());
    }

    private void startNextStory() {
        if (!storyBattle || story.activeRun() == null) return;
        String encounter = story.activeRun().getEncounterId();
        boolean found = false;
        for (int i = 0; i < stages.getStages().size(); i++)
            for (MonsterSpec monster : stages.getStages().get(i).getEncounters()) {
                if (found) { startStory(i, monster.getId()); return; }
                if (monster.getId().equals(encounter)) found = true;
            }
        closeSession(); showStories();
    }

    private void openOnline() {
        if (!accounts.available() || rankedConfig == null) {
            message("온라인 설정이 없습니다. 공개 설정을 포함한 게임 패키지로 실행하세요."); return;
        }
        if (accounts.session() == null) {
            openLogin(LOBBY_SCREEN, PostLoginDestination.ONLINE_BATTLE);
            return;
        }
        openOnline(new ConnectionOptions(rankedConfig.getServerUri(), accounts.session().getAccessToken()));
    }

    private void signOutOnline() {
        if (!accounts.available() || accounts.busy()) return;
        if (BATTLE_SCREEN.equals(currentScreen) || LOCAL_GAME.equals(currentScreen)) {
            message("현재 게임을 마친 뒤 로그아웃하세요."); return;
        }
        accounts.signOut();
    }

    private void onAccountRefreshed(AuthSession session) {
        if (online.isWebSocket() && online.connected()) {
            try { refreshRequestId = online.refreshAuthentication(session.getAccessToken()); }
            catch (IllegalStateException disconnected) {
                online.markDisconnected();
                battle.setFeedback("로그인 유지 · 대전 서버에 다시 연결하세요.");
            }
        }
        leaderboardFlow.afterAccountRefresh();
    }

    private void reportRefreshFailure(boolean expired) {
        leaderboardFlow.refreshFailed(expired);
        setAccountStatus("온라인 인증 갱신에 실패했습니다. 다시 로그인하세요.");
        if (LEADERBOARD_SCREEN.equals(currentScreen))
            leaderboard.setError("인증 갱신에 실패했습니다. 다시 로그인하거나 새로고침하세요.");
        if (online.isWebSocket() && BATTLE_SCREEN.equals(currentScreen))
            battle.setFeedback("온라인 인증 갱신 실패 · 서버 연결을 확인하세요.");
    }

    private void showLeaderboard() {
        if (BATTLE_SCREEN.equals(currentScreen) || LOCAL_GAME.equals(currentScreen)) {
            message("게임을 마친 뒤 랭킹을 확인하세요."); return;
        }
        if (!accounts.available() || rankedConfig == null) {
            message("온라인 설정이 없습니다. 공개 설정을 포함한 게임 패키지로 실행하세요."); return;
        }
        if (accounts.session() == null) {
            openLogin(LOBBY_SCREEN, PostLoginDestination.LEADERBOARD);
            return;
        }
        show(LEADERBOARD_SCREEN); leaderboardFlow.load();
    }

    private static String rankStatusText(String status) {
        if ("SAVED".equals(status)) return "공식 PvP 전적이 저장되었습니다. 랭킹에서 확인하세요.";
        if ("SAVE_FAILED".equals(status)) return "전적 저장 실패 · 서버의 재처리 결과를 기다려 주세요.";
        if ("VOIDED".equals(status)) return "서버에서 무효 처리되어 랭킹에 반영되지 않습니다.";
        return "공식 PvP 전적을 서버에서 저장 중입니다.";
    }

    void openOnline(ConnectionOptions options) {
        openOnline(options, new WebSocketNetworkClient(rankedConfig != null && rankedConfig.isFirebase()));
    }

    void openOnline(ConnectionOptions options, NetworkClient client) {
        closeSession();
        online.prepareOpen();
        show(ROOM_LIST);
        connectOnline(options, client);
    }

    private void retryOnlineConnection() {
        if (accounts.session() == null) {
            openLogin(LOBBY_SCREEN, PostLoginDestination.ONLINE_BATTLE);
            return;
        }
        if (rankedConfig != null)
            openOnline(new ConnectionOptions(rankedConfig.getServerUri(), accounts.session().getAccessToken()));
        else roomList.setConnectionFailed("온라인 설정이 없습니다");
    }

    void connectOnline(ConnectionOptions options) {
        connectOnline(options, new WebSocketNetworkClient(rankedConfig != null && rankedConfig.isFirebase()));
    }

    private void connectOnline(ConnectionOptions options, NetworkClient client) {
        online.connect(options, client);
    }

    private void onRankedSaveStatus(NetworkUpdate update) {
        if (match == null || !update.getMatchId().equals(match.getSnapshot().getMatchId())) return;
        rankedSaveStatus = update.getReasonCode();
        result.setRankedStatus(rankStatusText(rankedSaveStatus));
        if ("SAVED".equals(rankedSaveStatus) && LEADERBOARD_SCREEN.equals(currentScreen)) leaderboardFlow.load();
    }

    private void onRequestOutcome(RequestOutcome outcome) {
        if (outcome.getRequestId() == refreshRequestId) {
            refreshRequestId = -1;
            if (!outcome.isAccepted()) {
                accounts.rejectRefreshRequest();
            }
        }
        if (outcome.isAccepted()) return;
        if (BATTLE_SCREEN.equals(currentScreen)) battle.setFeedback("요청 거절 · " + outcome.getReasonCode());
        else message("요청 거절: " + outcome.getReasonCode());
    }

    private void createRoom() {
        String name = JOptionPane.showInputDialog(frame, "방 이름을 입력하세요.",
                "방 만들기", JOptionPane.PLAIN_MESSAGE);
        if (name == null) return;
        createRoomWithName(name);
    }

    void createRoomWithName(String name) {
        online.createRoomWithName(name);
    }

    private void promptJoin() {
        if (BATTLE_SCREEN.equals(currentScreen) || LOCAL_GAME.equals(currentScreen)) {
            message("진행 중인 게임을 끝낸 뒤 방에 입장하세요.");
            return;
        }
        String roomId = JOptionPane.showInputDialog(frame, "입장할 방 번호를 입력하세요.");
        if (roomId != null) online.joinRoom(roomId);
    }

    void joinRoom(String roomId) {
        online.joinRoom(roomId);
    }

    private void message(String text) {
        lastMessage = text;
        if (BATTLE_SCREEN.equals(currentScreen) && match instanceof OnlineMatchSession) {
            battle.setFeedback(text);
            return;
        }
        if (frame != null) withLocalGamePaused(() -> JOptionPane.showMessageDialog(frame, text));
    }

    /** 모달의 중첩 EDT 루프에서도 로컬 게임 시간이 흐르지 않도록 보호한다. */
    void withLocalGamePaused(Runnable dialog) {
        ScreenRouter.requireEdt();
        PlaySession pausedLocal = currentLocalSession();
        if (pausedLocal != null && (pausedLocal.isFinished() || pausedLocal.isPaused())) pausedLocal = null;
        MatchSession pausedMatch = match instanceof LocalMatchSession
                && match.getSnapshot().getPhase() == SessionPhase.RUNNING ? match : null;
        if (pausedLocal != null) { pausedLocal.pause(); localGravity.stop(); }
        if (pausedMatch != null) pausedMatch.requestPause(true);
        try {
            dialog.run();
        } finally {
            if (!closed) resumeAfterDialog(pausedLocal, pausedMatch);
        }
    }

    /** 대화 상자 동안 세션이 바뀌거나 끝나지 않았을 때만 멈춘 게임을 다시 이어 간다. */
    private void resumeAfterDialog(PlaySession pausedLocal, MatchSession pausedMatch) {
        if (pausedLocal != null && pausedLocal == currentLocalSession() && !pausedLocal.isFinished()) {
            pausedLocal.resume();
            renderLocal();
        }
        if (pausedMatch != null && pausedMatch == match
                && pausedMatch.getSnapshot().getPhase() == SessionPhase.PAUSED)
            pausedMatch.requestPause(false);
    }

    private static void clearSecrets(Container root) {
        for (Component component : root.getComponents()) {
            if (component instanceof JPasswordField) ((JPasswordField) component).setText("");
            else if (component instanceof Container) clearSecrets((Container) component);
        }
    }

    private String newRunId() { return UUID.randomUUID().toString(); }

    private void closeSession() {
        if (resultDelay != null) { resultDelay.stop(); resultDelay = null; }
        localGravity.stop();
        if (matchSubscription != null) { matchSubscription.close(); matchSubscription = null; }
        online.closeSubscription();
        if (match != null) { match.close(); match = null; }
        online.closeNetworkAndReset();
        if (localGame != null) { localGame.close(); localGame = null; }
        if (tutorial != null) { tutorial.close(); tutorial = null; }
        storyBattle = false;
        displayedBattleMatchId = null;
        resultPresentedMatchId = null;
        rankedSaveStatus = null;
        refreshRequestId = -1;
        battle.resetFeedback();
        itemRequests.clear();
    }

    // 실제 GUI를 표시하기 전에도 테스트 가능한 시작 화면 준비 단계.
    void prepareFirstWindowScreen() {
        ScreenRouter.requireEdt();
        startTutorial(LOBBY_SCREEN);
    }

    public void openWindow() {
        ScreenRouter.requireEdt();
        if (frame != null) throw new IllegalStateException("Window is already open");
        frame = new JFrame("Tetris Monster");
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setMinimumSize(new Dimension(Math.min(820, usable.width), Math.min(650, usable.height)));
        frame.setSize(Math.min(1200, usable.width), Math.min(900, usable.height));
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.add(screens);
        frame.setGlassPane(transition);
        // 첫 화면이 실제로 나타나기 전에 튜토리얼 세션과 화면을 준비한다.
        // 기존에는 로비를 먼저 보여 준 뒤 invokeLater로 전환하여 로비가 잠깐 보였다.
        // 실행 시 항상 튜토리얼부터 시작하도록 하며, ESC는 기존처럼 로비로 이동한다.
        prepareFirstWindowScreen();
        frame.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) { keepWindowAspect(); }
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { close(); }
        });
        frame.setVisible(true);
        keepWindowAspect();
        audio.startBgm();
        if (lastMessage != null && !lastMessage.isEmpty()) message(lastMessage);
    }

    /** 화면 내용의 4:3 비율을 유지하면서 너비·높이 어느 쪽으로든 창을 조절한다. */
    private void keepWindowAspect() {
        if (frame == null || !frame.isShowing() || correctingWindowSize) return;
        int viewWidth = frame.getContentPane().getWidth();
        int viewHeight = frame.getContentPane().getHeight();
        if (viewWidth < 1 || viewHeight < 1) return;
        int oldWidth = lastViewWidth;
        int oldHeight = lastViewHeight;
        lastViewWidth = viewWidth; lastViewHeight = viewHeight;
        if (Math.abs(viewWidth * 3 - viewHeight * 4) <= 8) return;
        int targetWidth;
        int targetHeight;
        if (oldWidth == 0 || Math.abs(viewWidth - oldWidth) >= Math.abs(viewHeight - oldHeight)) {
            targetWidth = viewWidth; targetHeight = Math.round(targetWidth * 0.75f);
        } else {
            targetHeight = viewHeight; targetWidth = Math.round(targetHeight * 4f / 3f);
        }
        Insets border = frame.getInsets();
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int maxWidth = Math.max(1, usable.width - border.left - border.right);
        int maxHeight = Math.max(1, usable.height - border.top - border.bottom);
        double scale = Math.min(1d, Math.min((double) maxWidth / targetWidth,
                (double) maxHeight / targetHeight));
        targetWidth = Math.max(1, (int) Math.floor(targetWidth * scale));
        targetHeight = Math.max(1, Math.round(targetWidth * 0.75f));
        if (Math.abs(viewWidth - targetWidth) < 2 && Math.abs(viewHeight - targetHeight) < 2) return;
        correctingWindowSize = true;
        try { frame.setSize(targetWidth + border.left + border.right,
                targetHeight + border.top + border.bottom); }
        finally { correctingWindowSize = false; }
        lastViewWidth = targetWidth; lastViewHeight = targetHeight;
    }

    @Override public void close() {
        ScreenRouter.requireEdt();
        if (closed) return;
        closeSession();
        accounts.close();
        audio.close();
        clearSecrets(login);
        clearSecrets(signUp);
        closed = true;
        if (frame != null && frame.isDisplayable()) frame.dispose();
    }

    String getCurrentScreen() { return currentScreen; }
    String getLastMessage() { return lastMessage; }
    GameState getLocalState() { return currentLocalState(); }
    SessionSnapshot getMatchSnapshot() { return match == null ? null : match.getSnapshot(); }
    RoomState getRoomState() { return online.roomState(); }
    boolean isOnlineConnected() { return online.connected(); }
    boolean isSignedIn() { return accounts.session() != null; }
    int getCompletedAuthRequests() { return accounts.completedRequests(); }
    boolean isLocalGravityRunning() { return localGravity.isRunning(); }
    boolean isStoryClockRunning() { return match instanceof LocalMatchSession
            && ((LocalMatchSession) match).isGravityRunning(); }
    CampaignProgress getCampaignProgress() { return story.campaignProgress(); }
    JPanel getScreens() { return screens; }
    JMenuBar getMenu() { return menu; }
    PlayerSaveStore.Data getSaveData() { return saveData; }
    boolean isSaveDirty() { return saveDirty; }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new SeongeunApplication().openWindow());
    }
}
