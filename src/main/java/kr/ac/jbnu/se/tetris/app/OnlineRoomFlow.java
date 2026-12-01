package kr.ac.jbnu.se.tetris.app;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import javax.swing.SwingUtilities;
import kr.ac.jbnu.se.tetris.app.session.CommandOutcome;
import kr.ac.jbnu.se.tetris.app.session.MatchSession;
import kr.ac.jbnu.se.tetris.app.session.OnlineMatchSession;
import kr.ac.jbnu.se.tetris.app.session.SessionPhase;
import kr.ac.jbnu.se.tetris.app.session.SessionSnapshot;
import kr.ac.jbnu.se.tetris.network.ConnectionOptions;
import kr.ac.jbnu.se.tetris.network.NetworkClient;
import kr.ac.jbnu.se.tetris.network.NetworkSubscription;
import kr.ac.jbnu.se.tetris.network.NetworkUpdate;
import kr.ac.jbnu.se.tetris.network.RequestOutcome;
import kr.ac.jbnu.se.tetris.network.RoomCommand;
import kr.ac.jbnu.se.tetris.network.RoomState;
import kr.ac.jbnu.se.tetris.network.protocol.WebSocketNetworkClient;
import kr.ac.jbnu.se.tetris.ui.ScreenRouter;
import kr.ac.jbnu.se.tetris.ui.seongeun.model.PlayerData;
import kr.ac.jbnu.se.tetris.ui.seongeun.model.RoomData;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.RoomListPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.WaitingRoomPanel;

/** Owns the online connection and the approved room lifecycle shown by the UI. */
final class OnlineRoomFlow {
    enum Screen { ROOM_LIST, WAITING_ROOM, BATTLE, OTHER }

    interface Host {
        boolean isClosed();
        MatchSession currentMatch();
        void closeSession();
        void installOnlineMatch(NetworkClient client);
        Screen currentScreen();
        void showScreen(Screen screen);
        void onApprovedMatch();
        void onRankedSaveStatus(NetworkUpdate update);
        void onRequestOutcome(RequestOutcome outcome);
        void onAuthInvalid();
        void battleFeedback(String text);
        void message(String text);
    }

    private static final long LEAVE_AWAITING_ROOM_STATE = -1L;
    private final RoomListPanel roomList;
    private final WaitingRoomPanel waitingRoom;
    private final Host host;
    private NetworkClient network;
    private NetworkSubscription subscription;
    private RoomState roomState;
    private String acceptedMatchId;
    private long pendingLeaveRequestId;
    private String requestedRoomName;
    private boolean connected;
    private boolean resultReturned;

    OnlineRoomFlow(RoomListPanel roomList, WaitingRoomPanel waitingRoom, Host host) {
        this.roomList = roomList;
        this.waitingRoom = waitingRoom;
        this.host = host;
    }

    RoomState roomState() { return roomState; }
    boolean connected() { return connected; }
    boolean resultReturned() { return resultReturned; }
    boolean isWebSocket() { return network instanceof WebSocketNetworkClient; }

    void prepareOpen() {
        roomList.setRooms(Collections.<RoomData>emptyList(), room -> joinRoom(room.getRoomName()));
        roomList.setConnected(false);
    }

    void connect(ConnectionOptions options, NetworkClient client) {
        ScreenRouter.requireEdt();
        if (host.isClosed()) return;
        if (host.currentMatch() != null || network != null) host.closeSession();
        network = client;
        connected = false;
        resultReturned = false;
        roomState = null;
        acceptedMatchId = null;
        pendingLeaveRequestId = 0;
        host.installOnlineMatch(client);
        subscription = client.subscribe(update -> SwingUtilities.invokeLater(() -> {
            if (host.isClosed() || network != client) return;
            onNetworkUpdate(update);
        }));
        client.connect(options);
    }

    private void onNetworkUpdate(NetworkUpdate update) {
        switch (update.getType()) {
            case CONNECTED:
                MatchSession match = host.currentMatch();
                if (match instanceof OnlineMatchSession
                        && match.getSnapshot().getPhase() == SessionPhase.FAILED) break;
                connected = true;
                roomList.setConnected(true);
                break;
            case RANKED_SAVE_STATUS:
                host.onRankedSaveStatus(update);
                break;
            case CONNECTION_FAILED:
            case ERROR:
            case CLOSED:
                onConnectionEnded(update.getReasonCode());
                break;
            case REQUEST_OUTCOME:
                MatchSession current = host.currentMatch();
                if (current instanceof OnlineMatchSession
                        && current.getSnapshot().getPhase() == SessionPhase.FAILED) break;
                host.onRequestOutcome(update.getRequestOutcome());
                break;
            default: break;
        }
    }

    /** Only a snapshot accepted by the current match may change the displayed room. */
    void applyApprovedSnapshot(SessionSnapshot snapshot) {
        String approvedMatchId = snapshot.getMatchId();
        if (!Objects.equals(acceptedMatchId, approvedMatchId)) {
            acceptedMatchId = approvedMatchId;
            if (approvedMatchId != null) {
                resultReturned = false;
                host.onApprovedMatch();
            }
        }
        RoomState approvedRoom = snapshot.getRoomState();
        if (approvedRoom == roomState || approvedRoom == null) return;
        if (approvedRoom.getPhase() == RoomState.Phase.CLOSED && roomState == null) return;
        if (approvedRoom.getPhase() == RoomState.Phase.CLOSED) {
            pendingLeaveRequestId = 0;
            requestedRoomName = null;
        } else if (roomState != null && !roomState.getRoomId().equals(approvedRoom.getRoomId())) {
            pendingLeaveRequestId = 0;
        }
        onRoomState(approvedRoom);
    }

    void onMatchOutcome(CommandOutcome outcome, SessionPhase phase) {
        if (outcome == null || outcome.getRequestId() != pendingLeaveRequestId) return;
        pendingLeaveRequestId = outcome.isAccepted() ? LEAVE_AWAITING_ROOM_STATE : 0;
        if (!outcome.isAccepted() && phase != SessionPhase.FAILED
                && roomState != null && host.currentScreen() == Screen.ROOM_LIST)
            host.showScreen(Screen.WAITING_ROOM);
    }

    private void onRoomState(RoomState state) {
        roomState = state;
        if (roomState.getPhase() == RoomState.Phase.CLOSED) {
            roomState = null;
            requestedRoomName = null;
            host.showScreen(Screen.ROOM_LIST);
            return;
        }
        renderRoom();
        if (roomState.getPhase() == RoomState.Phase.WAITING
                && (host.currentScreen() == Screen.WAITING_ROOM
                        || (host.currentScreen() == Screen.ROOM_LIST && pendingLeaveRequestId == 0))) {
            host.showScreen(Screen.WAITING_ROOM);
        }
    }

    private void onConnectionEnded(String reason) {
        connected = false;
        if ("SERVICE_UNAVAILABLE".equals(reason)) {
            roomList.setConnectionFailed("대전 접수가 닫혀 있습니다");
        } else if ("HANDSHAKE_FAILED".equals(reason)) {
            roomList.setConnectionFailed("게임 서버 주소를 확인하세요");
        } else if ("AUTH_INVALID".equals(reason)) {
            host.onAuthInvalid();
            roomList.setConnectionFailed("로그인이 만료되었습니다");
            roomList.setRetryLabel("다시 로그인");
        } else {
            roomList.setConnectionFailed(reason);
        }
        if (host.currentScreen() == Screen.WAITING_ROOM) host.showScreen(Screen.ROOM_LIST);
        if (host.currentScreen() == Screen.BATTLE) host.battleFeedback("서버 연결이 끊겼습니다 · 결과를 확인하세요.");
    }

    private void renderRoom() {
        if (roomState == null) return;
        Map<String, Boolean> ready = roomState.getReadyByParticipantId();
        String localId = roomState.getLocalParticipantId();
        PlayerData local = new PlayerData(localId, 1, "기본형 캐릭터", ready.get(localId));
        PlayerData opponent = null;
        for (Map.Entry<String, Boolean> entry : ready.entrySet()) {
            if (!entry.getKey().equals(localId)) {
                opponent = new PlayerData(entry.getKey(), 1, "기본형 캐릭터", entry.getValue());
                break;
            }
        }
        waitingRoom.setRoom(new RoomData(requestedRoomName == null ? roomState.getRoomId() : requestedRoomName,
                ready.size(), 2,
                roomState.getPhase() == RoomState.Phase.WAITING ? "Waiting" : "Playing"));
        waitingRoom.setRoomId(roomState.getRoomId());
        waitingRoom.setPlayers(local, opponent);
    }

    void createRoomWithName(String name) {
        ScreenRouter.requireEdt();
        if (name == null) return;
        name = name.trim();
        if (name.isEmpty()) { host.message("방 이름을 입력해주세요."); return; }
        if (!connected || network == null) { host.message("서버에 먼저 연결하세요."); return; }
        // The server does not persist room names; this one is only for the local title.
        requestedRoomName = name;
        sendRoomCommand(RoomCommand.createRoom(2));
    }

    void joinRoom(String roomId) {
        if (!connected || network == null) { host.message("서버에 먼저 연결하세요."); return; }
        if (roomId.trim().isEmpty()) { host.message("방 번호를 입력하세요."); return; }
        requestedRoomName = null;
        sendRoomCommand(RoomCommand.joinRoom(roomId.trim()));
    }

    void showRoomId() {
        host.message(roomState == null ? "아직 참가한 방이 없습니다." : "방 번호: " + roomState.getRoomId());
    }

    void toggleReady() {
        MatchSession match = host.currentMatch();
        if (roomState == null || network == null) return;
        if (roomState.getPhase() != RoomState.Phase.WAITING
                && (match == null || match.getSnapshot().getPhase() != SessionPhase.FINISHED)) return;
        boolean ready = roomState.getReadyByParticipantId().get(roomState.getLocalParticipantId());
        sendRoomCommand(RoomCommand.setReady(!ready));
    }

    void leaveRoom() {
        MatchSession match = host.currentMatch();
        if (roomState != null && match instanceof OnlineMatchSession)
            pendingLeaveRequestId = match.leave();
        requestedRoomName = null;
        host.showScreen(Screen.ROOM_LIST);
    }

    void returnFromResult() {
        resultReturned = true;
        host.showScreen(roomState != null ? Screen.WAITING_ROOM : Screen.ROOM_LIST);
        sendRoomCommand(RoomCommand.getRoomState());
    }

    long refreshAuthentication(String token) { return network.refreshAuthentication(token); }

    void markDisconnected() {
        connected = false;
        roomList.setConnected(false);
    }

    private void sendRoomCommand(RoomCommand command) {
        if (network == null) return;
        try { network.send(command); }
        catch (IllegalStateException error) { host.message("서버 접속 상태를 확인하세요."); }
    }

    void closeSubscription() {
        if (subscription != null) { subscription.close(); subscription = null; }
    }

    void closeNetworkAndReset() {
        if (network != null) { network.close(); network = null; }
        roomState = null;
        acceptedMatchId = null;
        pendingLeaveRequestId = 0;
        requestedRoomName = null;
        connected = false;
        resultReturned = false;
    }
}
