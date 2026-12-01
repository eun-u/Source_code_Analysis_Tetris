package kr.ac.jbnu.se.tetris.app;

import java.util.Collections;
import java.util.List;
import kr.ac.jbnu.se.tetris.app.session.LocalMatchSession;
import kr.ac.jbnu.se.tetris.app.session.SessionSnapshot;
import kr.ac.jbnu.se.tetris.battle.BattleEvent;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.core.GameEvent;
import kr.ac.jbnu.se.tetris.story.CampaignProgress;
import kr.ac.jbnu.se.tetris.story.EncounterRun;
import kr.ac.jbnu.se.tetris.story.MonsterSpec;
import kr.ac.jbnu.se.tetris.story.MonsterTier;
import kr.ac.jbnu.se.tetris.story.Stage;
import kr.ac.jbnu.se.tetris.story.StageCatalog;
import kr.ac.jbnu.se.tetris.story.StoryDialogueCue;
import kr.ac.jbnu.se.tetris.story.StoryDialogueService;
import kr.ac.jbnu.se.tetris.story.StoryProgressService;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.BattlePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.MainLobbyPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.StoryStageSelectPanel;

/** Owns campaign progression, rewards and event-driven story dialogue. */
final class StoryFlow {
    interface SaveHost {
        PlayerSaveStore.Data currentSave();
        boolean commitSave(PlayerSaveStore.Data next);
    }

    private final StageCatalog stages;
    private final StoryProgressService progress;
    private final StoryDialogueService dialogues;
    private final MainLobbyPanel lobby;
    private final StoryStageSelectPanel stageSelect;
    private final BattlePanel battle;
    private final SaveHost saves;
    private int earnedReward;
    private List<StoryDialogueCue> resultDialogue = Collections.emptyList();

    StoryFlow(StageCatalog stages, MainLobbyPanel lobby, StoryStageSelectPanel stageSelect,
            BattlePanel battle, SaveHost saves) {
        this.stages = stages;
        this.progress = new StoryProgressService(stages);
        this.dialogues = new StoryDialogueService(stages);
        this.lobby = lobby;
        this.stageSelect = stageSelect;
        this.battle = battle;
        this.saves = saves;
    }

    void restoreCompletedEncounterIds(java.util.Set<String> cleared) {
        progress.restoreCompletedEncounterIds(cleared);
    }

    CampaignProgress campaignProgress() { return progress.getCampaignProgress(); }
    EncounterRun activeRun() { return progress.getActiveRun(); }
    int earnedReward() { return earnedReward; }
    List<StoryDialogueCue> resultDialogue() { return resultDialogue; }

    boolean isUnlocked(String stageId, String encounterId) {
        return progress.getCampaignProgress().isEncounterUnlocked(stageId, encounterId);
    }

    EncounterRun startEncounter(String stageId, String encounterId, String runId) {
        earnedReward = 0;
        resultDialogue = Collections.emptyList();
        return progress.startEncounter(stageId, encounterId, runId, "local", "monster");
    }

    void showEncounterCue(EncounterRun run) {
        StoryDialogueCue cue = dialogues.onEncounterStart(run);
        if (cue != null) battle.showStoryDialogue(cue.getSpeaker(), cue.getText());
    }

    void updateStageSelection() { stageSelect.updateProgress(progress.getCampaignProgress(), stages); }

    void updateLobby() {
        int cleared = 0;
        int total = 0;
        CampaignProgress campaign = progress.getCampaignProgress();
        MonsterSpec next = null;
        MonsterSpec last = null;
        int nextLevel = 0;
        int chapterIndex = 0;
        int nextChapter = 0;
        for (Stage stage : stages.getStages()) {
            for (MonsterSpec monster : stage.getEncounters()) {
                total++;
                last = monster;
                if (campaign.isEncounterCleared(monster.getId())) cleared++;
                else if (next == null && campaign.isEncounterUnlocked(stage.getId(), monster.getId())) {
                    next = monster; nextLevel = total; nextChapter = chapterIndex;
                }
            }
            chapterIndex++;
        }
        boolean allCleared = next == null;
        if (allCleared) { next = last; nextLevel = total; nextChapter = Math.max(0, chapterIndex - 1); }
        lobby.setStoryProgress(cleared, total);
        if (next != null) {
            String[] chapters = { "대학교 과정", "졸업 과정", "취업 과정" };
            lobby.setNextBattle(nextLevel, next.getName(), tierName(next.getTier()),
                    chapters[Math.min(chapters.length - 1, nextChapter)], next.getTier() == MonsterTier.BOSS, allCleared);
        }
        lobby.setCoins(saves.currentSave().getCoins());
    }

    /** Applies a result only once and grants a first-clear or replay reward. */
    void recordResult(LocalMatchSession local, String matchId) {
        CampaignProgress before = progress.getCampaignProgress();
        StoryProgressService.ResultDisposition disposition =
                progress.recordBattleResult(matchId, local.getLastBattleResult());
        List<StoryDialogueCue> cues = dialogues.onResult(progress.getActiveRun(),
                disposition, before, progress.getCampaignProgress());
        if (!cues.isEmpty()) resultDialogue = cues;
        if (disposition != StoryProgressService.ResultDisposition.APPLIED_WIN) return;
        EncounterRun won = progress.getActiveRun();
        PlayerSaveStore.Data current = saves.currentSave();
        boolean firstClear = !current.getCleared().contains(won.getEncounterId());
        int fullReward = storyReward(won.getMonster().getTier());
        int reward = firstClear ? fullReward : fullReward / 5;
        PlayerSaveStore.Data next = firstClear
                ? current.withFirstClear(won.getEncounterId(), reward)
                : current.withReplayReward(won.getEncounterId(), reward);
        if (saves.commitSave(next)) earnedReward = reward;
    }

    /** Queued story dialogue remains driven by battle events and elapsed time. */
    void showStoryDialogues(SessionSnapshot snapshot, List<BattleEvent> events) {
        if (snapshot == null || snapshot.getBattleState() == null) return;
        EncounterRun run = progress.getActiveRun();
        if (run == null || run.isFinished()) return;
        showLineClearDialogues(run, snapshot.getLocalParticipantId(), events);
        for (StoryDialogueCue cue : dialogues.onElapsed(run, snapshot.getBattleState().getElapsedMillis()))
            battle.showStoryDialogue(cue.getSpeaker(), cue.getText());
    }

    private void showLineClearDialogues(EncounterRun run, String localParticipantId, List<BattleEvent> events) {
        if (events == null) return;
        for (BattleEvent event : events) {
            if (event == null || event.getType() != BattleEvent.Type.CORE_EVENT
                    || !localParticipantId.equals(event.getActorId())) continue;
            GameEvent core = event.getCoreEvent();
            if (core == null || core.getType() != GameEvent.Type.LINE_CLEAR) continue;
            StoryDialogueCue cue = dialogues.onPlayerLineClear(run, core.getLineCount());
            if (cue != null) battle.showStoryDialogue(cue.getSpeaker(), cue.getText());
        }
    }

    void showHpDialogue(SessionSnapshot snapshot) {
        EncounterRun run = progress.getActiveRun();
        BattleState state = snapshot.getBattleState();
        if (run == null || state == null || state.getParticipant(run.getMonsterParticipantId()) == null) return;
        kr.ac.jbnu.se.tetris.battle.ParticipantState monster = state.getParticipant(run.getMonsterParticipantId());
        StoryDialogueCue cue = dialogues.onMonsterHp(run, monster.getHp(), monster.getMaxHp());
        if (cue != null) battle.showStoryDialogue(cue.getSpeaker(), cue.getText());
        StoryDialogueCue crisis = dialogues.onMonsterCrisis(run, monster.getHp(), monster.getMaxHp());
        if (crisis != null) battle.showStoryDialogue(crisis.getSpeaker(), crisis.getText());
    }

    private static String tierName(MonsterTier tier) {
        switch (tier) {
            case NORMAL: return "일반";
            case ELITE: return "엘리트";
            default: return "보스";
        }
    }

    private static int storyReward(MonsterTier tier) {
        switch (tier) {
            case NORMAL: return 30;
            case ELITE: return 50;
            default: return 80;
        }
    }
}
