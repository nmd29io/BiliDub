#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${RUNNER_TEMP:?Set RUNNER_TEMP to a scratch directory}"
mkdir -p "$RUNNER_TEMP/bilidub-tests"
src=android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge
javac -d "$RUNNER_TEMP/bilidub-tests" "$src/playback/StartupDeadline.java" tests/StartupDeadlineTest.java \
  "$src/playback/PlaybackController.java" tests/PlaybackControllerTest.java \
  "$src/narration/SpeechTextRules.java" "$src/narration/TextRuleConfig.java" tests/SpeechTextRulesTest.java tests/TextRuleConfigTest.java \
  "$src/infrastructure/SessionTrace.java" tests/SessionTraceTest.java \
  "$src/runtime/PiperRetention.java" "$src/runtime/ResidentModel.java" "$src/runtime/ModelEntry.java" tests/{PiperRetentionTest,ResidentModelTest,ModelEntryTest}.java \
  "$src/history_storage/AudioCacheMigration.java" tests/AudioCacheMigrationTest.java \
  "$src/player_ui/GesturePolicy.java" "$src/player_ui/SeekDrag.java" "$src/player_ui/FloatingMiniPolicy.java" tests/GesturePolicyTest.java \
  "$src/playback/PlaybackTiming.java" tests/PlaybackTimingTest.java "$src/playback/MpvCacheBudget.java" tests/MpvCacheBudgetTest.java \
  "$src/playback/VideoSurfaceState.java" tests/VideoSurfaceStateTest.java \
  "$src/playback/VideoOutputHealth.java" tests/VideoOutputHealthTest.java \
  "$src/playback/BackgroundPolicy.java" tests/BackgroundPolicyTest.java \
  "$src/history_storage/HistoryCheckpoint.java" tests/HistoryCheckpointTest.java \
  "$src/history_storage/CoverPath.java" tests/CoverPathTest.java \
  "$src/player_ui/VideoLayout.java" tests/VideoLayoutTest.java \
  "$src/catalog/SocialRepository.java" tests/SocialRepositoryTest.java \
  "$src/subtitle_asr/AsrCacheFiles.java" tests/AsrCacheFilesTest.java "$src/subtitle_asr/AsrCoverage.java" tests/AsrCoverageTest.java
javac -cp "$RUNNER_TEMP/bilidub-tests" -d "$RUNNER_TEMP/bilidub-tests" "$src/player_ui/PlayerUiState.java" "$src/playback/PlayerSessionPort.java" "$src/catalog/CatalogMode.java" "$src/catalog/CatalogPort.java" "$src/catalog/VideoListItem.java" "$src/history_storage/TitleRef.java" tests/ModularBoundaryTest.java tests/TranscriptOffsetTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.catalog.ModularBoundaryTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.player_ui.TranscriptOffsetTest
javac -cp "$RUNNER_TEMP/bilidub-tests" -d "$RUNNER_TEMP/bilidub-tests" "$src/settings/PreferenceStore.java" "$src/narration/SpeechRuleSettings.java" tests/PreferenceStoreTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.settings.PreferenceStoreTest
javac -cp "$RUNNER_TEMP/bilidub-tests" -d "$RUNNER_TEMP/bilidub-tests" "$src/playback/VideoOpenPolicy.java" "$src/playback/MediaOpenAccess.java" "$src/runtime/RuntimeAccess.java" tests/VideoOpenPolicyTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.VideoOpenPolicyTest
javac -cp "$RUNNER_TEMP/bilidub-tests" -d "$RUNNER_TEMP/bilidub-tests" "$src/history_storage/HistoryScopePolicy.java" "$src/shared/MediaClock.java" tests/HistoryScopePolicyTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.history_storage.HistoryScopePolicyTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.StartupDeadlineTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.PlaybackControllerTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.narration.SpeechTextRulesTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.narration.TextRuleConfigTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.infrastructure.SessionTraceTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.PiperRetentionTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.ResidentModelTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.ModelEntryTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.history_storage.AudioCacheMigrationTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.player_ui.GesturePolicyTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.PlaybackTimingTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.MpvCacheBudgetTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.VideoSurfaceStateTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.VideoOutputHealthTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.playback.BackgroundPolicyTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.history_storage.HistoryCheckpointTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.history_storage.CoverPathTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.player_ui.VideoLayoutTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.catalog.SocialRepositoryTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.subtitle_asr.AsrCacheFilesTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.subtitle_asr.AsrCoverageTest
python3 tests/history-restore-test.py
javac -d "$RUNNER_TEMP/bilidub-tests" "$src/subtitle_asr/VadWindow.java" "$src/subtitle_asr/AsrWindow.java" tests/VadWindowTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.subtitle_asr.VadWindowTest
javac -d "$RUNNER_TEMP/bilidub-tests" "$src/narration/NghiLexicon.java" "$src/narration/NghiTransliterator.java" "$src/narration/ViSpeech.java" "$src/runtime/VietTinyText.java" tests/ViSpeechTest.java tests/VietTinyTextTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.narration.ViSpeechTest
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.VietTinyTextTest

# Public Hub input/path/hash rules, no Android or network dependency.
javac -d "$RUNNER_TEMP/bilidub-tests" "$src/runtime/HuggingFacePolicy.java" tests/HuggingFacePolicyTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.HuggingFacePolicyTest

# DongLao voice data: original prompt format, clipping, catalogue and archive safety.
javac -cp "$RUNNER_TEMP/bilidub-tests" -d "$RUNNER_TEMP/bilidub-tests" "$src/runtime/DongLaoVoiceData.java" tests/DongLaoVoiceDataTest.java
java -cp "$RUNNER_TEMP/bilidub-tests" io.nmd29.wvttsbridge.runtime.DongLaoVoiceDataTest
