#!/usr/bin/env python3
"""Logical module inventory and enforceable dependency boundaries."""
from pathlib import Path
import re
java=Path(__file__).resolve().parents[1]/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge'
files={p.stem:p.read_text() for p in java.rglob('*.java')}
groups={
 'shell':'BiliApplication MainActivity AppEvents BrowsePanel BrowseHeader NativeMotion UiStyle ThresholdRefreshLayout TextActions UiAppearance AppearanceProfile IconArtwork',
 'player_ui':'PlayerOverlay PlayerContentTabs PlayerSheetHost PlayerTitle UiDialogs PlayerIconButton SubtitleBadge PlayerUiConfig PlayerUiRenderer PlayerUiState PictureControls LoadingVideoFrame GesturePolicy SeekFeedback VideoLayout TranscriptPinyin SubtitleApiDialog SeekDrag FloatingMiniPolicy AppearanceTextButton AppearancePreview',
 'playback':'PlaybackService PlaybackSession PlayerMediaView PlayerSessionPort PlayerSessionAccess ServicePlayerSessionAccess PlaybackController PlaybackTiming PlaybackStatePublisher PlaybackDiagnostics MpvCacheBudget SessionPlayer NativeMedia VideoSurfaceState VideoOutputHealth BackgroundPolicy StreamQuality StartupDeadline MediaOpenCoordinator MediaOpenAccess AndroidMediaOpenAccess VideoOpenPolicy VideoOpenRequest ResumePolicy VideoId',
 'catalog':'CatalogMode CatalogPort PlatformCatalog MediaSourceResolver VideoLink PlatformSnapshot PlatformVideoPanel PlatformVideoRows ExplorePanel AuthorHeader AuthorPanel CommunityPanel SocialControls SocialProvider SocialRepository SeriesInfo SeriesTitles VideoRows VideoListItem StreamList LibraryPanel RecentShelf ThumbnailStatus BiliAccountActivity BiliAccountStore BiliCommunity BiliCookie BiliFeed BiliLibrary BiliLogin BiliPlaySession BiliSource BiliWbi LoginQr XAccountOptions XActions XGraphql XLoginActivity XMetadata XSession XSessionStore XSocialRefresh XSource XTimeline XTransactionId WebSnapshot WebSource WebCatalogAccess WebSourcePanel WebStreamDialog WebStreamResolver WebVideoMetadata WebPlaybackContext WebMediaResolverV2',
 'history_storage':'HistoryCheckpoint HistoryMedia HistoryScopePolicy HistoryAccess StoreHistoryAccess HistoryOptions HistoryPanel HistoryRecorder HistoryRepository HistorySync HistoryViewModel WatchEntry BiliHistoryApi AudioCacheMigration DiskCache FeedCache FeedCovers CoverLoader CoverPath LegacyVideoCache StorageInventory StorageAccess StreamCache TitleRef TitleRepository CacheOptions',
 'subtitle_asr':'SubtitlePipeline BiliSubtitle TrackInfo SubtitleCache SubtitleFeedChecks SubtitlePrefetch SubtitleStatus AsrAudio AsrConfig AsrHttpDataSource AsrJob AsrModels AsrModelOptions AsrRangeReader AsrRecognizer TinyAsrRuntime AsrRuntime AsrSegmentCache AsrCoverage AsrCacheFiles AsrVad AsrWindow VadWindow',
 'narration':'CueTranslation NarrationRenderer SpeechSynthesis Playback AdaptiveDubScheduler SpeechSync AudioOutput AndroidTtsFiles CueContext MusicCue SpeechTextRules TextRuleConfig SpeechRuleSettings SpeechTextOptions Softsub ApiModels ApiSecret Settings TranslationOptions TranslationTest TtsChoices TtsPreview ViSpeech NghiLexicon NghiTransliterator VoiceCommit CueMergePolicy',
 'runtime':'DongLaoRuntime DongLaoVoiceData DongLaoVoicePack SpeechRuntimePack HuggingFacePolicy HuggingFaceModels HachimiText TranslationModels TranslationRuntime SharedOrtPack RuntimeAccess RuntimeManagerActivity RuntimeModule ModelEntry ModelManager ModelCard ModelMemory ResidentModel MpvRuntime MpvRuntimeDownload MpvRuntimePack PiperCatalog PiperConfig PiperLexicons PiperModelDocuments PiperModels PiperModelOptions PiperNativeDownload PiperNativePack PiperOnnx PiperPhones PiperRetention PiperRuntime SherpaLoader SherpaPiperFiles VietTinyModels VietTinyText VietTinyRuntimePack',
 'settings':'PreferenceStore AndroidPreferenceStore SettingsUi',
 'shared':'MediaClock',
 'infrastructure':'BridgeLog CrashLog SessionTrace SingleFlight NetworkCleanup StvDns HomePanel PersonalPanel',
}
owners={}
for group,names in groups.items():
    for name in names.split():
        if name in owners:raise SystemExit('Duplicate: '+name)
        owners[name]=group
if files.keys()!=owners.keys():raise SystemExit('Unassigned: '+str(sorted(files.keys()-owners.keys()))+'; missing: '+str(sorted(owners.keys()-files.keys())))
def strip(s):
    return re.sub(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', ' ',s,flags=re.S)
refs={n:(set(re.findall(r'\b[A-Z][A-Za-z0-9_]*\b',strip(s)))&files.keys())-{n} for n,s in files.items()}
print(f'{len(files)} Java files, {sum(map(len,refs.values()))} estimated source reference pairs')
for group,names in groups.items():print(group,len(names.split()))
if refs['PlayerUiRenderer']-{'PlayerUiConfig','PlayerUiState','UiStyle'}:raise SystemExit('Renderer dependency leak: '+str(refs['PlayerUiRenderer']))
for n in ('PlayerUiState','PlayerUiConfig','AdaptiveDubScheduler','SocialRepository'):
    if re.search(r'\bandroid(?:x)?\.',strip(files[n])):raise SystemExit('Android leak: '+n)
print('PASS module inventory and Dynamic UI renderer boundary')

if refs["PlayerOverlay"]&{"PlaybackSession","PlaybackService","Playback","StreamQuality"}:raise SystemExit("Player implementation leak")
print("PASS player session boundary")

for n in ('PlatformVideoPanel','ExplorePanel','AuthorPanel','LibraryPanel','CommunityPanel','BrowsePanel','PlatformVideoRows'):
    if refs[n]&{'BiliLibrary','BiliFeed','XTimeline','BiliCommunity','WebVideoMetadata'}:raise SystemExit('Catalogue DTO leak: '+n)
for n in ('PlayerOverlay','MainActivity','PlayerTitle','SubtitleApiDialog','PlatformVideoPanel','CommunityPanel','PlayerSessionAccess'):
    if 'NativeMedia' in refs[n]:raise SystemExit('Metadata leak: '+n)
for n in ('HistoryPanel','RecentShelf'):
    if refs[n]&{'HistoryRepository','HistorySync','HistoryRecorder','XSessionStore','BiliAccountStore'}:raise SystemExit('History leak: '+n)
print('PASS catalogue, metadata and history boundaries')

for n in ('HomePanel','PlayerOverlay','PlaybackSession','PlaybackService','SpeechSynthesis','SpeechTextOptions'):
    if 'SharedPreferences' in strip(files[n]):raise SystemExit('Preference implementation leak: '+n)
if refs['PlaybackService']&{'SpeechTextOptions','TtsChoices'}:raise SystemExit('Speech settings UI dependency')
if refs['CacheOptions']&{'DiskCache','FeedCache','AsrSegmentCache','SubtitleCache','BridgeLog'}:raise SystemExit('Cache UI implementation leak')
for n in ('PreferenceStore','SpeechRuleSettings'):
    if re.search(r'\bandroid(?:x)?\.',strip(files[n])):raise SystemExit('Android settings leak: '+n)
print('PASS preferences and storage boundaries')

# P6: presentation consumes request policy and the opening job port, not resolvers or service.
for n in ('MainActivity','PlayerOverlay','BrowsePanel','WebSourcePanel'):
    if refs[n]&{'MediaOpenCoordinator','MediaSourceResolver','PlaybackService','BiliSource','XSource'}:raise SystemExit('Media open implementation leak: '+n)
for n in ('MediaOpenAccess','VideoOpenPolicy'):
    if re.search(r'\bandroid(?:x)?\.',strip(files[n])):raise SystemExit('Android open policy leak: '+n)
if refs['MediaOpenCoordinator']&{'MainActivity','PlayerOverlay','RuntimeManagerActivity','BiliSource','XSource','BiliAccountStore','XSessionStore','StreamCache'}:raise SystemExit('Open orchestration dependency leak')
if refs['MediaSourceResolver']&{'MainActivity','PlayerOverlay','PlaybackService','PlaybackSession','HistoryRepository','RuntimeAccess'}:raise SystemExit('Source resolver dependency leak')
print('PASS video opening policy, source resolution and session handoff boundaries')

for n in ('HistoryRepository','HistoryRecorder','HistorySync','HistoryMedia'):
    if refs[n]&{'NativeMedia','PlaybackService','PlaybackSession','PlayerOverlay','MainActivity'}:raise SystemExit('History implementation leak: '+n)
if refs['PlayerOverlay']&{'BiliFeed','FeedCache','FeedCovers','WebStreamResolver','WebVideoMetadata'}:raise SystemExit('Player source/cache leak')
for n in ('PlaybackService','PlaybackSession'):
    if 'PictureControls' in refs[n]:raise SystemExit('Playback references PiP UI: '+n)
if refs['HistoryViewModel']&{'HistoryRepository','BiliFeed'}:raise SystemExit('History view model storage leak')
print('PASS history, media clock, cover and PiP dependency boundaries')

# Typed keys cannot be sent to legacy SharedPreferences editor methods.
for n in ('TtsChoices',):
    if re.search(r'\bprefs\([^)]*\)\.edit\(\)\.(?:remove|putBoolean|putInt|putString)\(PreferenceStore\.', files[n]):
        raise SystemExit('Typed key passed to raw preferences: '+n)
print('PASS typed preference writer compatibility')

# Physical ownership: root classes are pinned ABI entry points, not a shared dumping ground.
abi_entries={'PiperPhones','SherpaLoader'}
for p in java.rglob('*.java'):
    group=owners[p.stem]
    expected=java/(p.name if p.stem in abi_entries else group+'/'+p.name)
    package='io.nmd29.wvttsbridge'+('' if p.stem in abi_entries else '.'+group)
    if p!=expected or not re.search(r'^package '+re.escape(package)+r';',p.read_text(),re.M):
        raise SystemExit('Incorrect module package: '+str(p))
print('PASS physical package ownership')



# Match the Gradle project's exact fully-qualified dependency allowlist before CI reaches javac.
allowed={line for line in (java.parents[5]/"module-dependencies.txt").read_text().splitlines() if line and not line.startswith("#")}
violations=set()
for path in java.rglob("*.java"):
    code=strip(path.read_text())
    relative=path.relative_to(java).as_posix()
    for ref in re.findall(r"\bio\.nmd29\.wvttsbridge\.(?:[a-z_]+\.)?[A-Z][A-Za-z0-9_]*",code):
        edge=relative+" -> "+ref
        if ref!="io.nmd29.wvttsbridge.R" and edge not in allowed:violations.add(edge)
if violations:raise SystemExit("New Gradle module dependencies:\n"+"\n".join(sorted(violations)))
print("PASS exact Gradle dependency allowlist")
